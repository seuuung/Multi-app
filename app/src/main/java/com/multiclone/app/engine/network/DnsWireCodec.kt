package com.multiclone.app.engine.network

import java.io.ByteArrayOutputStream
import java.net.InetAddress

data class DnsAnswerRecord(
    val type: Int,
    val ttlSeconds: Int,
    val address: String? = null,
    val echConfigList: ByteArray? = null
)

data class DnsParsedResponse(
    val rcode: Int,
    val ipv4Addresses: List<String>,
    val ipv6Addresses: List<String>,
    val echConfigList: ByteArray?,
    val minTtlSeconds: Int
) {
    val allAddresses: List<String>
        get() = ipv4Addresses + ipv6Addresses

    val hasEchConfig: Boolean
        get() = echConfigList != null && echConfigList.isNotEmpty()
}

/**
 * RFC 1035 / RFC 8484 / RFC 9460(HTTPS/SVCB) 표준 바이너리 DNS 질의 인코더 및 응답 디코더입니다.
 */
object DnsWireCodec {

    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    const val TYPE_HTTPS = 65
    private const val CLASS_IN = 1
    private const val SVC_PARAM_KEY_ECH = 5

    fun encodeQuery(hostName: String, queryType: Int, queryId: Int = 0): ByteArray {
        val cleaned = hostName.trim().trimEnd('.').lowercase()
        require(cleaned.isNotEmpty()) { "도메인 이름이 비어 있습니다." }

        val out = ByteArrayOutputStream(64)
        // 12바이트 DNS 헤더 (ID, RD=1(0x0100), QDCOUNT=1, AN/NS/AR=0)
        writeUInt16(out, queryId and 0xFFFF)
        writeUInt16(out, 0x0100)
        writeUInt16(out, 1)
        writeUInt16(out, 0)
        writeUInt16(out, 0)
        writeUInt16(out, 0)

        // QNAME
        for (label in cleaned.split('.')) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            require(bytes.isNotEmpty() && bytes.size <= 63) { "유효하지 않은 도메인 라벨입니다: $label" }
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0)

        // QTYPE, QCLASS
        writeUInt16(out, queryType)
        writeUInt16(out, CLASS_IN)
        return out.toByteArray()
    }

    fun decodeResponse(packet: ByteArray): DnsParsedResponse {
        require(packet.size >= 12) { "DNS 응답 패킷 크기가 너무 작습니다." }

        val rcode = packet[3].toInt() and 0x0F
        val qdCount = readUInt16(packet, 4)
        val anCount = readUInt16(packet, 6)

        var offset = 12
        repeat(qdCount) {
            offset = skipDnsName(packet, offset)
            if (offset + 4 > packet.size) {
                return DnsParsedResponse(rcode, emptyList(), emptyList(), null, DEFAULT_TTL_SECONDS)
            }
            offset += 4 // QTYPE + QCLASS
        }

        val ipv4 = LinkedHashSet<String>()
        val ipv6 = LinkedHashSet<String>()
        var echConfig: ByteArray? = null
        var minTtl = Int.MAX_VALUE

        repeat(anCount) {
            if (offset >= packet.size) return@repeat
            offset = skipDnsName(packet, offset)
            if (offset + 10 > packet.size) return@repeat

            val type = readUInt16(packet, offset)
            val rrClass = readUInt16(packet, offset + 2)
            val ttl = readUInt32(packet, offset + 4).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val rdLength = readUInt16(packet, offset + 8)
            offset += 10

            if (offset + rdLength > packet.size) return@repeat
            if (rrClass == CLASS_IN) {
                when (type) {
                    TYPE_A -> if (rdLength == 4) {
                        val addr = InetAddress.getByAddress(packet.copyOfRange(offset, offset + 4)).hostAddress
                        if (!addr.isNullOrBlank()) {
                            ipv4.add(addr)
                            minTtl = minOf(minTtl, ttl)
                        }
                    }

                    TYPE_AAAA -> if (rdLength == 16) {
                        val addr = InetAddress.getByAddress(packet.copyOfRange(offset, offset + 16)).hostAddress
                        if (!addr.isNullOrBlank()) {
                            ipv6.add(addr)
                            minTtl = minOf(minTtl, ttl)
                        }
                    }

                    TYPE_HTTPS -> {
                        val extractedEch = parseHttpsRecordEch(packet, offset, rdLength)
                        if (extractedEch != null && echConfig == null) {
                            echConfig = extractedEch
                            minTtl = minOf(minTtl, ttl)
                        }
                    }
                }
            }
            offset += rdLength
        }

        val resolvedTtl = if (minTtl == Int.MAX_VALUE) {
            DEFAULT_TTL_SECONDS
        } else {
            minTtl.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS)
        }

        return DnsParsedResponse(
            rcode = rcode,
            ipv4Addresses = ipv4.toList(),
            ipv6Addresses = ipv6.toList(),
            echConfigList = echConfig,
            minTtlSeconds = resolvedTtl
        )
    }

    private fun parseHttpsRecordEch(packet: ByteArray, start: Int, length: Int): ByteArray? {
        val end = start + length
        if (start + 3 > end) return null
        // SvcPriority (2B) + TargetName (uncompressed DNS wire name)
        var pos = skipDnsName(packet, start + 2)
        while (pos + 4 <= end) {
            val key = readUInt16(packet, pos)
            val valLen = readUInt16(packet, pos + 2)
            pos += 4
            if (pos + valLen > end) break
            if (key == SVC_PARAM_KEY_ECH && valLen > 0) {
                return packet.copyOfRange(pos, pos + valLen)
            }
            pos += valLen
        }
        return null
    }

    private fun skipDnsName(packet: ByteArray, startOffset: Int): Int {
        var offset = startOffset
        var guard = 0
        while (offset < packet.size && guard < 128) {
            guard++
            val len = packet[offset].toInt() and 0xFF
            if (len == 0) {
                return offset + 1
            }
            // RFC 1035 압축 포인터 (상위 2비트 11)
            if ((len and 0xC0) == 0xC0) {
                return (offset + 2).coerceAtMost(packet.size)
            }
            offset += 1 + len
        }
        return packet.size
    }

    private fun writeUInt16(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun readUInt16(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)
    }

    private fun readUInt32(buf: ByteArray, offset: Int): Long {
        return ((buf[offset].toLong() and 0xFFL) shl 24) or
            ((buf[offset + 1].toLong() and 0xFFL) shl 16) or
            ((buf[offset + 2].toLong() and 0xFFL) shl 8) or
            (buf[offset + 3].toLong() and 0xFFL)
    }

    private const val DEFAULT_TTL_SECONDS = 300
    private const val MIN_TTL_SECONDS = 30
    private const val MAX_TTL_SECONDS = 3600
}
