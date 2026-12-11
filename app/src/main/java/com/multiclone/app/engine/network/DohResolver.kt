package com.multiclone.app.engine.network

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory

data class DohResolutionResult(
    val host: String,
    val addresses: List<String>,
    val hasEchConfig: Boolean,
    val fromCache: Boolean
)

/**
 * 테스트 주입 및 표준 RFC 8484 전송을 분리하기 위한 내부 DoH 전송 인터페이스입니다.
 */
fun interface DohWireTransport {
    fun exchange(dohServerUrl: String, dnsQueryWire: ByteArray): ByteArray
}

/**
 * 표준 RFC 8484(DNS-over-HTTPS) 리졸버입니다.
 * - A/AAAA 및 HTTPS(Type 65, ECH 공개키 설정) 레코드를 바이너리 DNS 메시지로 조회합니다.
 * - 응답 TTL 기반 메모리 캐시와 주요 DoH 서버 부트스트랩 IP를 지원해 평문 UDP 53 누출을 줄입니다.
 */
class DohResolver(
    private val transport: DohWireTransport = DefaultHttpsDohTransport(),
    private val clockMillis: () -> Long = System::currentTimeMillis
) {
    private data class CacheKey(val dohUrl: String, val host: String)
    private data class CacheEntry(
        val addresses: List<String>,
        val hasEchConfig: Boolean,
        val expiresAtMillis: Long
    )

    private val cache = ConcurrentHashMap<CacheKey, CacheEntry>()

    fun clearCache() {
        cache.clear()
    }

    fun resolve(
        host: String,
        dohServerUrl: String,
        queryHttpsEch: Boolean = true
    ): DohResolutionResult {
        val normalizedHost = host.trim().trimEnd('.').lowercase()
        if (isIpLiteral(normalizedHost)) {
            return DohResolutionResult(
                host = normalizedHost,
                addresses = listOf(normalizedHost),
                hasEchConfig = false,
                fromCache = true
            )
        }

        val normalizedUrl = dohServerUrl.trim().ifBlank { NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL }
        val key = CacheKey(normalizedUrl, normalizedHost)
        val now = clockMillis()
        val cached = cache[key]
        if (cached != null && now < cached.expiresAtMillis) {
            return DohResolutionResult(
                host = normalizedHost,
                addresses = cached.addresses,
                hasEchConfig = cached.hasEchConfig,
                fromCache = true
            )
        }

        val aResponse = queryRecord(normalizedUrl, normalizedHost, DnsWireCodec.TYPE_A)
        val addresses = ArrayList<String>(aResponse.ipv4Addresses)
        var minTtl = aResponse.minTtlSeconds

        if (addresses.isEmpty()) {
            val aaaaResponse = runCatching {
                queryRecord(normalizedUrl, normalizedHost, DnsWireCodec.TYPE_AAAA)
            }.getOrNull()
            if (aaaaResponse != null) {
                addresses.addAll(aaaaResponse.ipv6Addresses)
                minTtl = minOf(minTtl, aaaaResponse.minTtlSeconds)
            }
        }

        var hasEch = false
        if (queryHttpsEch) {
            val httpsResponse = runCatching {
                queryRecord(normalizedUrl, normalizedHost, DnsWireCodec.TYPE_HTTPS)
            }.getOrNull()
            if (httpsResponse != null && httpsResponse.hasEchConfig) {
                hasEch = true
                minTtl = minOf(minTtl, httpsResponse.minTtlSeconds)
            }
        }

        if (addresses.isEmpty()) {
            throw IOException("DoH 응답에 유효한 IP 주소가 없습니다: $normalizedHost")
        }

        cache[key] = CacheEntry(
            addresses = addresses,
            hasEchConfig = hasEch,
            expiresAtMillis = now + (minTtl.toLong() * 1000L)
        )

        return DohResolutionResult(
            host = normalizedHost,
            addresses = addresses,
            hasEchConfig = hasEch,
            fromCache = false
        )
    }

    private fun queryRecord(dohUrl: String, host: String, type: Int): DnsParsedResponse {
        val queryBytes = DnsWireCodec.encodeQuery(host, type)
        val responseBytes = transport.exchange(dohUrl, queryBytes)
        val parsed = DnsWireCodec.decodeResponse(responseBytes)
        if (parsed.rcode != 0) {
            throw IOException("DoH 질의 실패 (RCODE=${parsed.rcode}, host=$host, type=$type)")
        }
        return parsed
    }

    companion object {
        private val ipv4Regex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

        fun isIpLiteral(host: String): Boolean {
            if (host.contains(':')) return true // IPv6
            return ipv4Regex.matches(host)
        }
    }
}

private class DefaultHttpsDohTransport(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 8_000
) : DohWireTransport {

    override fun exchange(dohServerUrl: String, dnsQueryWire: ByteArray): ByteArray {
        require(dohServerUrl.startsWith("https://", ignoreCase = true)) {
            "DoH 서버 주소는 https:// 형식이어야 합니다."
        }
        val url = URL(dohServerUrl)
        val bootstrapIps = BOOTSTRAP_IPS[url.host.lowercase()].orEmpty()

        val conn = (url.openConnection() as HttpsURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            useCaches = false
            setRequestProperty("Content-Type", "application/dns-message")
            setRequestProperty("Accept", "application/dns-message")
            setRequestProperty("User-Agent", "MultiClone-DoH/1.0")
            if (bootstrapIps.isNotEmpty()) {
                sslSocketFactory = BootstrapSslSocketFactory(
                    delegate = HttpsURLConnection.getDefaultSSLSocketFactory(),
                    targetHost = url.host,
                    bootstrapIps = bootstrapIps,
                    connectTimeoutMs = connectTimeoutMs
                )
            }
        }

        try {
            conn.outputStream.use { out ->
                out.write(dnsQueryWire)
                out.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("DoH 서버 응답 오류 (HTTP $code)")
            }
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val BOOTSTRAP_IPS: Map<String, List<String>> = mapOf(
            "cloudflare-dns.com" to listOf("1.1.1.1", "1.0.0.1"),
            "one.one.one.one" to listOf("1.1.1.1", "1.0.0.1"),
            "dns.google" to listOf("8.8.8.8", "8.8.4.4"),
            "dns.adguard-dns.com" to listOf("94.140.14.14", "94.140.15.15"),
            "dns.quad9.net" to listOf("9.9.9.9", "149.112.112.112")
        )
    }
}

/**
 * DoH 서버 호스트명 해석 시 평문 OS DNS(UDP 53)를 거치지 않도록
 * TCP 소켓은 부트스트랩 IP로 연결하고, TLS 레이어는 원래 호스트명(SNI 및 인증서 검증 유지)으로 올립니다.
 */
private class BootstrapSslSocketFactory(
    private val delegate: SSLSocketFactory,
    private val targetHost: String,
    private val bootstrapIps: List<String>,
    private val connectTimeoutMs: Int
) : SSLSocketFactory() {

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket {
        return delegate.createSocket(s, host, port, autoClose)
    }

    override fun createSocket(host: String?, port: Int): Socket = createBootstrapSocket(host, port)

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket {
        return createBootstrapSocket(host, port)
    }

    override fun createSocket(host: InetAddress?, port: Int): Socket {
        return delegate.createSocket(host, port)
    }

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket {
        return delegate.createSocket(address, port, localAddress, localPort)
    }

    override fun createSocket(): Socket = delegate.createSocket()

    private fun createBootstrapSocket(host: String?, port: Int): Socket {
        val effectiveHost = host ?: targetHost
        if (!effectiveHost.equals(targetHost, ignoreCase = true)) {
            return delegate.createSocket(effectiveHost, port)
        }
        var lastError: IOException? = null
        for (ip in bootstrapIps) {
            val raw = Socket()
            try {
                raw.tcpNoDelay = true
                raw.connect(InetSocketAddress(InetAddress.getByName(ip), port), connectTimeoutMs)
                return delegate.createSocket(raw, targetHost, port, true)
            } catch (e: IOException) {
                runCatching { raw.close() }
                lastError = e
            }
        }
        throw lastError ?: IOException("DoH 부트스트랩 IP 연결에 실패했습니다.")
    }
}
