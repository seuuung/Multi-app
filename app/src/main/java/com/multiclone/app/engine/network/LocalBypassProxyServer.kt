package com.multiclone.app.engine.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * 127.0.0.1 루프백 전용 경량 HTTP CONNECT / HTTP 프록시 서버입니다.
 * - DOH_SPLIT 모드: DoH로 IP를 해석하고 TCP_NODELAY + ClientHello SNI 분할 후 무파싱 스트리밍합니다.
 * - REMOTE_PROXY 모드: 사용자 지정 HTTP CONNECT / SOCKS5(ATYP=0x03 도메인 원격 해석) 서버로 체이닝합니다.
 * - stop() 시 ServerSocket과 모든 활성 터널 소켓을 일괄 정리해 누수를 방지합니다.
 */
class LocalBypassProxyServer(
    private val dohResolver: DohResolver,
    private val configProvider: () -> NetworkPrivacyConfig,
    private val remotePasswordProvider: () -> String?,
    private val onDebugLog: (NetworkDebugEntry) -> Unit = {}
) {
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val lock = Any()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var scope: CoroutineScope? = null

    @Volatile
    private var acceptJob: Job? = null

    val localPort: Int
        get() = serverSocket?.localPort ?: 0

    val isRunning: Boolean
        get() = serverSocket?.let { !it.isClosed } == true

    fun start(): Int {
        synchronized(lock) {
            val existing = serverSocket
            if (existing != null && !existing.isClosed) {
                return existing.localPort
            }

            val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
            val bound = ServerSocket(0, 64, loopback)
            val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            serverSocket = bound
            scope = newScope

            acceptJob = newScope.launch {
                while (isActive && !bound.isClosed) {
                    val client = try {
                        bound.accept()
                    } catch (_: IOException) {
                        break
                    }
                    // 보안 경계: 루프백(127.0.0.1) 외 접속은 즉시 거부
                    if (!client.inetAddress.isLoopbackAddress) {
                        runCatching { client.close() }
                        continue
                    }
                    activeSockets.add(client)
                    newScope.launch {
                        try {
                            handleClient(client)
                        } finally {
                            closeQuietly(client)
                        }
                    }
                }
            }
            return bound.localPort
        }
    }

    fun stop() {
        synchronized(lock) {
            acceptJob?.cancel()
            acceptJob = null
            runCatching { serverSocket?.close() }
            serverSocket = null
            activeSockets.forEach { runCatching { it.close() } }
            activeSockets.clear()
            scope?.cancel()
            scope = null
        }
    }

    private suspend fun handleClient(client: Socket) {
        client.tcpNoDelay = true
        client.soTimeout = HANDSHAKE_TIMEOUT_MS
        val clientIn = BufferedInputStream(client.getInputStream(), 16 * 1024)
        val clientOut = client.getOutputStream()

        val headerBlock = readHttpHeaderBlock(clientIn) ?: return
        val lines = headerBlock.split("\r\n")
        val requestLine = lines.firstOrNull()?.trim().orEmpty()
        val parts = requestLine.split(' ')
        if (parts.size < 3) {
            writeHttpError(clientOut, 400, "Bad Request")
            return
        }

        val method = parts[0].uppercase()
        val target = parts[1]
        val httpVersion = parts[2]
        val config = configProvider()

        if (method == "CONNECT") {
            val (host, port) = parseHostPort(target, defaultPort = 443) ?: run {
                writeHttpError(clientOut, 400, "Bad Request")
                return
            }
            handleConnectTunnel(client, clientIn, clientOut, host, port, config)
        } else {
            handlePlainHttpForward(client, clientIn, clientOut, method, target, httpVersion, lines, config)
        }
    }

    private suspend fun handleConnectTunnel(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        targetHost: String,
        targetPort: Int,
        config: NetworkPrivacyConfig
    ) {
        val upstreamResult = try {
            openUpstreamSocket(targetHost, targetPort, config)
        } catch (e: IOException) {
            emitLog(config, config.mode.name, targetHost, "연결 실패: ${e.message}", isError = true)
            writeHttpError(clientOut, 502, "Bad Gateway")
            return
        }

        val upstream = upstreamResult.socket
        activeSockets.add(upstream)
        try {
            clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(Charsets.US_ASCII))
            clientOut.flush()

            // 핸드셰이크 완료 후 스트리밍 모드로 전환 (타임아웃 해제)
            client.soTimeout = 0
            upstream.soTimeout = 0
            val upstreamOut = upstream.getOutputStream()

            if (upstreamResult.applyTlsSplit) {
                val firstBuffer = ByteArray(16 * 1024)
                val firstRead = clientIn.read(firstBuffer)
                if (firstRead <= 0) return
                val firstPacket = firstBuffer.copyOf(firstRead)

                when (val splitResult = TlsClientHelloSplitter.split(firstPacket, config.splitStrategy)) {
                    is TlsSplitResult.EchPassthrough -> {
                        upstreamOut.write(splitResult.data)
                        upstreamOut.flush()
                        emitLog(
                            config,
                            "ECH_PASSTHROUGH",
                            targetHost,
                            "resolved=${upstreamResult.resolvedTarget}, ECH 확장 감지(무분할 통과)"
                        )
                    }

                    is TlsSplitResult.Fragmented -> {
                        splitResult.chunks.forEachIndexed { index, chunk ->
                            upstreamOut.write(chunk)
                            upstreamOut.flush()
                            if (index == 0 && splitResult.chunks.size > 1) {
                                // 커널 TCP 병합(Nagle/coalescing)을 피하기 위한 짧은 양보
                                runCatching { Thread.sleep(2L) }
                            }
                        }
                        val modeLabel = if (splitResult.strategy == TlsSplitStrategy.TLS_RECORD) {
                            "DOH_RECORD_SPLIT"
                        } else {
                            "DOH_TCP_SPLIT"
                        }
                        val echNote = if (upstreamResult.echRecordDetected) ", Type65 ECH 존재" else ""
                        emitLog(
                            config,
                            modeLabel,
                            targetHost,
                            "ip=${upstreamResult.resolvedTarget}, sni=${splitResult.sniHost ?: "-"}, splitAt=${splitResult.splitOffset}B$echNote"
                        )
                    }

                    is TlsSplitResult.Passthrough -> {
                        upstreamOut.write(splitResult.data)
                        upstreamOut.flush()
                        emitLog(
                            config,
                            "DOH_DIRECT",
                            targetHost,
                            "ip=${upstreamResult.resolvedTarget}, ${splitResult.reason}"
                        )
                    }
                }
            } else {
                emitLog(config, upstreamResult.modeLabel, targetHost, upstreamResult.detail)
            }

            // 핸드셰이크 이후 암호화 데이터 스트림은 추가 파싱 없이 양방향 그대로 통과
            relayBidirectional(client, upstream, clientIn, clientOut, upstream.getInputStream(), upstreamOut)
        } catch (_: IOException) {
            // 정상 종료 또는 피어 리셋
        } finally {
            closeQuietly(upstream)
        }
    }

    private suspend fun handlePlainHttpForward(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        method: String,
        rawTarget: String,
        httpVersion: String,
        headerLines: List<String>,
        config: NetworkPrivacyConfig
    ) {
        val parsedUrl = runCatching { java.net.URL(rawTarget) }.getOrNull()
        val hostHeader = headerLines.drop(1)
            .firstOrNull { it.startsWith("Host:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
        val (host, port) = when {
            parsedUrl != null && !parsedUrl.host.isNullOrBlank() -> {
                parsedUrl.host to (if (parsedUrl.port > 0) parsedUrl.port else 80)
            }
            !hostHeader.isNullOrBlank() -> parseHostPort(hostHeader, 80) ?: return
            else -> {
                writeHttpError(clientOut, 400, "Bad Request")
                return
            }
        }

        val upstreamResult = try {
            openUpstreamSocket(host, port, config)
        } catch (e: IOException) {
            emitLog(config, config.mode.name, host, "HTTP 연결 실패: ${e.message}", isError = true)
            writeHttpError(clientOut, 502, "Bad Gateway")
            return
        }

        val upstream = upstreamResult.socket
        activeSockets.add(upstream)
        try {
            val originPath = if (parsedUrl != null) {
                buildString {
                    append(parsedUrl.path.ifBlank { "/" })
                    if (!parsedUrl.query.isNullOrBlank()) append("?${parsedUrl.query}")
                }
            } else {
                rawTarget
            }
            val rewritten = StringBuilder()
            rewritten.append("$method $originPath $httpVersion\r\n")
            headerLines.drop(1).forEach { line ->
                if (line.isNotBlank() && !line.startsWith("Proxy-Connection:", ignoreCase = true)) {
                    rewritten.append(line).append("\r\n")
                }
            }
            rewritten.append("Connection: close\r\n\r\n")

            val upstreamOut = upstream.getOutputStream()
            upstreamOut.write(rewritten.toString().toByteArray(Charsets.ISO_8859_1))
            upstreamOut.flush()

            client.soTimeout = 0
            upstream.soTimeout = 0
            relayBidirectional(client, upstream, clientIn, clientOut, upstream.getInputStream(), upstreamOut)
        } catch (_: IOException) {
            // 연결 종료
        } finally {
            closeQuietly(upstream)
        }
    }

    private data class UpstreamConnection(
        val socket: Socket,
        val applyTlsSplit: Boolean,
        val resolvedTarget: String,
        val modeLabel: String,
        val detail: String,
        val echRecordDetected: Boolean = false
    )

    private fun openUpstreamSocket(
        targetHost: String,
        targetPort: Int,
        config: NetworkPrivacyConfig
    ): UpstreamConnection {
        return when (config.effectiveMode) {
            NetworkPrivacyMode.REMOTE_PROXY -> {
                try {
                    connectViaRemoteProxy(targetHost, targetPort, config)
                } catch (e: IOException) {
                    if (config.fallbackToDirectOnError) {
                        val direct = connectDirect(targetHost, targetPort)
                        UpstreamConnection(
                            socket = direct,
                            applyTlsSplit = false,
                            resolvedTarget = targetHost,
                            modeLabel = "DIRECT_FALLBACK",
                            detail = "원격 프록시 실패로 직접 연결 폴백 (${e.message})"
                        )
                    } else {
                        throw e
                    }
                }
            }

            NetworkPrivacyMode.DOH_SPLIT -> {
                try {
                    val doh = dohResolver.resolve(targetHost, config.dohServerUrl, queryHttpsEch = true)
                    val socket = connectFirstReachable(doh.addresses, targetPort)
                    UpstreamConnection(
                        socket = socket.first,
                        applyTlsSplit = true,
                        resolvedTarget = socket.second,
                        modeLabel = "DOH_SPLIT",
                        detail = "DoH=${socket.second}",
                        echRecordDetected = doh.hasEchConfig
                    )
                } catch (e: IOException) {
                    if (config.fallbackToDirectOnError) {
                        val direct = connectDirect(targetHost, targetPort)
                        UpstreamConnection(
                            socket = direct,
                            applyTlsSplit = true,
                            resolvedTarget = targetHost,
                            modeLabel = "DIRECT_FALLBACK",
                            detail = "DoH 실패로 직접 연결 폴백 (${e.message})"
                        )
                    } else {
                        throw e
                    }
                }
            }

            NetworkPrivacyMode.OFF -> {
                val direct = connectDirect(targetHost, targetPort)
                UpstreamConnection(
                    socket = direct,
                    applyTlsSplit = false,
                    resolvedTarget = targetHost,
                    modeLabel = "DIRECT",
                    detail = "직접 연결"
                )
            }
        }
    }

    private fun connectViaRemoteProxy(
        targetHost: String,
        targetPort: Int,
        config: NetworkPrivacyConfig
    ): UpstreamConnection {
        val proxyHost = config.remoteProxyHost.trim()
        val proxyPort = config.remoteProxyPort
        if (proxyHost.isEmpty() || proxyPort !in 1..65535) {
            throw IOException("원격 프록시 주소 또는 포트가 설정되지 않았습니다.")
        }

        // 원격 프록시 자체의 호스트명도 DoH로 해석해 로컬 평문 DNS 유출 방지
        val proxySocket = if (DohResolver.isIpLiteral(proxyHost)) {
            connectToAddress(proxyHost, proxyPort)
        } else {
            val resolvedProxy = runCatching {
                dohResolver.resolve(proxyHost, config.dohServerUrl, queryHttpsEch = false)
            }.getOrNull()
            if (resolvedProxy != null && resolvedProxy.addresses.isNotEmpty()) {
                connectFirstReachable(resolvedProxy.addresses, proxyPort).first
            } else {
                connectDirect(proxyHost, proxyPort)
            }
        }

        val username = config.remoteProxyUsername.trim()
        val password = remotePasswordProvider().orEmpty()

        try {
            when (config.remoteProxyType) {
                RemoteProxyType.HTTP_CONNECT -> {
                    performRemoteHttpConnect(proxySocket, targetHost, targetPort, username, password)
                    return UpstreamConnection(
                        socket = proxySocket,
                        applyTlsSplit = false,
                        resolvedTarget = "$proxyHost:$proxyPort",
                        modeLabel = "REMOTE_HTTP",
                        detail = "proxy=$proxyHost:$proxyPort (원격 호스트 해석)"
                    )
                }

                RemoteProxyType.SOCKS5 -> {
                    performSocks5Connect(proxySocket, targetHost, targetPort, username, password)
                    return UpstreamConnection(
                        socket = proxySocket,
                        applyTlsSplit = false,
                        resolvedTarget = "$proxyHost:$proxyPort",
                        modeLabel = "REMOTE_SOCKS5",
                        detail = "socks5=$proxyHost:$proxyPort (ATYP=0x03 원격 DNS)"
                    )
                }
            }
        } catch (e: IOException) {
            runCatching { proxySocket.close() }
            throw e
        }
    }

    private fun performRemoteHttpConnect(
        proxySocket: Socket,
        targetHost: String,
        targetPort: Int,
        username: String,
        password: String
    ) {
        val out = proxySocket.getOutputStream()
        val sb = StringBuilder()
        sb.append("CONNECT $targetHost:$targetPort HTTP/1.1\r\n")
        sb.append("Host: $targetHost:$targetPort\r\n")
        if (username.isNotEmpty()) {
            val cred = Base64.getEncoder()
                .encodeToString("$username:$password".toByteArray(Charsets.UTF_8))
            sb.append("Proxy-Authorization: Basic $cred\r\n")
        }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        out.flush()

        val responseHeader = readHttpHeaderBlock(proxySocket.getInputStream())
            ?: throw IOException("원격 HTTP 프록시 응답이 비어 있습니다.")
        val statusLine = responseHeader.substringBefore("\r\n")
        val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
        if (statusCode !in 200..299) {
            throw IOException("원격 HTTP 프록시 CONNECT 거부 (HTTP $statusCode)")
        }
    }

    private fun performSocks5Connect(
        proxySocket: Socket,
        targetHost: String,
        targetPort: Int,
        username: String,
        password: String
    ) {
        val input = proxySocket.getInputStream()
        val out = proxySocket.getOutputStream()
        val hasAuth = username.isNotEmpty()

        // 1) Greeting
        if (hasAuth) {
            out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
        } else {
            out.write(byteArrayOf(0x05, 0x01, 0x00))
        }
        out.flush()

        val greetingResp = readExactBytes(input, 2)
        if (greetingResp[0] != 0x05.toByte()) {
            throw IOException("SOCKS5 프로토콜 버전 오류")
        }
        when (greetingResp[1].toInt() and 0xFF) {
            0x00 -> Unit
            0x02 -> {
                if (!hasAuth) throw IOException("SOCKS5 서버가 사용자 인증을 요구합니다.")
                val userBytes = username.toByteArray(Charsets.UTF_8)
                val passBytes = password.toByteArray(Charsets.UTF_8)
                if (userBytes.size > 255 || passBytes.size > 255) {
                    throw IOException("SOCKS5 인증 문자열 길이가 허용 범위를 초과했습니다.")
                }
                val authReq = ByteArrayOutputStream().apply {
                    write(0x01)
                    write(userBytes.size)
                    write(userBytes)
                    write(passBytes.size)
                    write(passBytes)
                }.toByteArray()
                out.write(authReq)
                out.flush()
                val authResp = readExactBytes(input, 2)
                if (authResp[1] != 0x00.toByte()) {
                    throw IOException("SOCKS5 사용자 인증에 실패했습니다.")
                }
            }
            else -> throw IOException("SOCKS5 서버와 지원하는 인증 방식이 일치하지 않습니다.")
        }

        // 2) CONNECT with ATYP=0x03 (도메인명 직접 전달 → 원격 DNS 해석, DNS Leak 차단)
        val hostBytes = targetHost.toByteArray(Charsets.US_ASCII)
        if (hostBytes.isEmpty() || hostBytes.size > 255) {
            throw IOException("유효하지 않은 대상 도메인 길이입니다.")
        }
        val connectReq = ByteArrayOutputStream().apply {
            write(0x05) // VER
            write(0x01) // CMD=CONNECT
            write(0x00) // RSV
            write(0x03) // ATYP=DOMAINNAME
            write(hostBytes.size)
            write(hostBytes)
            write((targetPort ushr 8) and 0xFF)
            write(targetPort and 0xFF)
        }.toByteArray()
        out.write(connectReq)
        out.flush()

        val header = readExactBytes(input, 4)
        if (header[0] != 0x05.toByte() || header[1] != 0x00.toByte()) {
            val rep = header[1].toInt() and 0xFF
            throw IOException("SOCKS5 CONNECT 실패 (REP=0x${rep.toString(16)})")
        }
        // BND.ADDR + BND.PORT 소비
        when (header[3].toInt() and 0xFF) {
            0x01 -> readExactBytes(input, 4 + 2)
            0x04 -> readExactBytes(input, 16 + 2)
            0x03 -> {
                val len = readExactBytes(input, 1)[0].toInt() and 0xFF
                readExactBytes(input, len + 2)
            }
            else -> throw IOException("알 수 없는 SOCKS5 응답 주소 형식입니다.")
        }
    }

    private fun connectFirstReachable(addresses: List<String>, port: Int): Pair<Socket, String> {
        var lastError: IOException? = null
        for (addr in addresses) {
            try {
                return connectToAddress(addr, port) to addr
            } catch (e: IOException) {
                lastError = e
            }
        }
        throw lastError ?: IOException("연결 가능한 IP 주소가 없습니다.")
    }

    private fun connectToAddress(ipAddress: String, port: Int): Socket {
        val socket = Socket()
        socket.tcpNoDelay = true
        socket.soTimeout = HANDSHAKE_TIMEOUT_MS
        socket.connect(InetSocketAddress(InetAddress.getByName(ipAddress), port), CONNECT_TIMEOUT_MS)
        return socket
    }

    private fun connectDirect(host: String, port: Int): Socket {
        val socket = Socket()
        socket.tcpNoDelay = true
        socket.soTimeout = HANDSHAKE_TIMEOUT_MS
        socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        return socket
    }

    private suspend fun relayBidirectional(
        clientSocket: Socket,
        upstreamSocket: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        upstreamIn: InputStream,
        upstreamOut: OutputStream
    ) {
        val currentScope = scope ?: return
        val downstreamJob = currentScope.launch {
            try {
                copyStream(upstreamIn, clientOut)
            } finally {
                runCatching { clientSocket.shutdownOutput() }
            }
        }
        try {
            copyStream(clientIn, upstreamOut)
        } finally {
            runCatching { upstreamSocket.shutdownOutput() }
        }
        downstreamJob.join()
    }

    private fun copyStream(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(32 * 1024)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                output.flush()
            }
        } catch (_: IOException) {
            // 한쪽 종료 시 스트림 정리
        }
    }

    private fun readHttpHeaderBlock(input: InputStream): String? {
        val out = ByteArrayOutputStream(512)
        var prev1 = -1
        var prev2 = -1
        var prev3 = -1
        while (out.size() < MAX_HTTP_HEADER_BYTES) {
            val b = input.read()
            if (b < 0) break
            out.write(b)
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                return out.toString(Charsets.ISO_8859_1.name())
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }
        return null
    }

    private fun readExactBytes(input: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read < 0) throw IOException("스트림이 예기치 않게 종료되었습니다.")
            offset += read
        }
        return buf
    }

    private fun parseHostPort(raw: String, defaultPort: Int): Pair<String, Int>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("[")) {
            val closeBracket = trimmed.indexOf(']')
            if (closeBracket <= 1) return null
            val host = trimmed.substring(1, closeBracket)
            val portPart = trimmed.substring(closeBracket + 1).removePrefix(":")
            val port = portPart.toIntOrNull() ?: defaultPort
            return host to port
        }
        val colon = trimmed.lastIndexOf(':')
        return if (colon > 0) {
            val host = trimmed.substring(0, colon)
            val port = trimmed.substring(colon + 1).toIntOrNull() ?: return null
            host to port
        } else {
            trimmed to defaultPort
        }
    }

    private fun writeHttpError(out: OutputStream, code: Int, reason: String) {
        runCatching {
            out.write("HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            out.flush()
        }
    }

    private fun emitLog(
        config: NetworkPrivacyConfig,
        modeLabel: String,
        targetHost: String,
        detail: String,
        isError: Boolean = false
    ) {
        if (!config.debugLoggingEnabled && !isError) return
        onDebugLog(
            NetworkDebugEntry(
                timestampMillis = System.currentTimeMillis(),
                modeLabel = modeLabel,
                targetHost = targetHost,
                detail = detail,
                isError = isError
            )
        )
    }

    private fun closeQuietly(socket: Socket) {
        activeSockets.remove(socket)
        runCatching { socket.close() }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val HANDSHAKE_TIMEOUT_MS = 15_000
        private const val MAX_HTTP_HEADER_BYTES = 16 * 1024
    }
}
