package com.multiclone.app.engine.network

sealed interface TlsSplitResult {
    data class Passthrough(val data: ByteArray, val reason: String) : TlsSplitResult
    data class EchPassthrough(val data: ByteArray, val sniHost: String?) : TlsSplitResult
    data class Fragmented(
        val chunks: List<ByteArray>,
        val strategy: TlsSplitStrategy,
        val sniHost: String?,
        val splitOffset: Int
    ) : TlsSplitResult
}

data class ClientHelloInspection(
    val isClientHello: Boolean,
    val tlsRecordLength: Int = 0,
    val hasEchExtension: Boolean = false,
    val sniHost: String? = null,
    val sniHostStartOffset: Int = -1,
    val sniHostLength: Int = 0
)

/**
 * 아웃바운드 TLS 핸드셰이크의 첫 ClientHello 패킷을 분석해
 * - ECH 확장(0xfe0d)이 이미 존재하면 그대로 통과시키고,
 * - 평문 SNI 확장(0x0000)이 있으면 SNI 문자열 중간 지점에서 TCP 세그먼트 또는 TLS 레코드 단위로 분할합니다.
 */
object TlsClientHelloSplitter {

    private const val TLS_CONTENT_TYPE_HANDSHAKE = 0x16
    private const val TLS_HANDSHAKE_CLIENT_HELLO = 0x01
    private const val EXT_SERVER_NAME = 0x0000
    private const val EXT_ENCRYPTED_CLIENT_HELLO = 0xFE0D

    fun inspectClientHello(packet: ByteArray): ClientHelloInspection {
        if (packet.size < 45) return ClientHelloInspection(isClientHello = false)
        if ((packet[0].toInt() and 0xFF) != TLS_CONTENT_TYPE_HANDSHAKE) {
            return ClientHelloInspection(isClientHello = false)
        }
        if ((packet[1].toInt() and 0xFF) != 0x03) {
            return ClientHelloInspection(isClientHello = false)
        }

        val recordLength = readUInt16(packet, 3)
        val recordEnd = (5 + recordLength).coerceAtMost(packet.size)
        if (recordLength < 40 || recordEnd < 45) {
            return ClientHelloInspection(isClientHello = false)
        }

        if ((packet[5].toInt() and 0xFF) != TLS_HANDSHAKE_CLIENT_HELLO) {
            return ClientHelloInspection(isClientHello = false)
        }

        // Handshake(4B: 5..8) + ClientVersion(2B: 9..10) + Random(32B: 11..42)
        var pos = 43
        if (pos + 1 > recordEnd) return ClientHelloInspection(isClientHello = true, tlsRecordLength = recordLength)

        // Session ID
        val sessionIdLen = packet[pos].toInt() and 0xFF
        pos += 1 + sessionIdLen
        if (pos + 2 > recordEnd) return ClientHelloInspection(isClientHello = true, tlsRecordLength = recordLength)

        // Cipher Suites
        val cipherSuitesLen = readUInt16(packet, pos)
        pos += 2 + cipherSuitesLen
        if (pos + 1 > recordEnd) return ClientHelloInspection(isClientHello = true, tlsRecordLength = recordLength)

        // Compression Methods
        val compressionLen = packet[pos].toInt() and 0xFF
        pos += 1 + compressionLen
        if (pos + 2 > recordEnd) return ClientHelloInspection(isClientHello = true, tlsRecordLength = recordLength)

        // Extensions
        val extensionsLen = readUInt16(packet, pos)
        pos += 2
        val extensionsEnd = (pos + extensionsLen).coerceAtMost(recordEnd)

        var hasEch = false
        var sniHost: String? = null
        var sniStart = -1
        var sniLength = 0

        while (pos + 4 <= extensionsEnd) {
            val extType = readUInt16(packet, pos)
            val extLen = readUInt16(packet, pos + 2)
            pos += 4
            if (pos + extLen > extensionsEnd) break

            when (extType) {
                EXT_ENCRYPTED_CLIENT_HELLO -> hasEch = true
                EXT_SERVER_NAME -> {
                    // ServerNameListLength(2B) + NameType(1B, 0x00=host_name) + HostNameLength(2B)
                    if (extLen >= 5) {
                        val nameType = packet[pos + 2].toInt() and 0xFF
                        val hostLen = readUInt16(packet, pos + 3)
                        if (nameType == 0x00 && hostLen > 0 && pos + 5 + hostLen <= pos + extLen) {
                            sniStart = pos + 5
                            sniLength = hostLen
                            sniHost = String(packet, sniStart, hostLen, Charsets.US_ASCII)
                        }
                    }
                }
            }
            pos += extLen
        }

        return ClientHelloInspection(
            isClientHello = true,
            tlsRecordLength = recordLength,
            hasEchExtension = hasEch,
            sniHost = sniHost,
            sniHostStartOffset = sniStart,
            sniHostLength = sniLength
        )
    }

    fun split(packet: ByteArray, strategy: TlsSplitStrategy): TlsSplitResult {
        val inspection = inspectClientHello(packet)
        if (!inspection.isClientHello) {
            return TlsSplitResult.Passthrough(packet, "Non-ClientHello")
        }
        if (inspection.hasEchExtension) {
            return TlsSplitResult.EchPassthrough(packet, inspection.sniHost)
        }

        val splitOffset = computeSplitOffset(packet, inspection)
        if (splitOffset <= 5 || splitOffset >= packet.size) {
            return TlsSplitResult.Passthrough(packet, "Too short to split")
        }

        val chunks = when (strategy) {
            TlsSplitStrategy.TCP_SEGMENT -> listOf(
                packet.copyOfRange(0, splitOffset),
                packet.copyOfRange(splitOffset, packet.size)
            )

            TlsSplitStrategy.TLS_RECORD -> splitIntoTwoTlsRecords(
                packet = packet,
                recordLength = inspection.tlsRecordLength,
                absoluteSplitOffset = splitOffset
            ) ?: listOf(
                packet.copyOfRange(0, splitOffset),
                packet.copyOfRange(splitOffset, packet.size)
            )
        }

        return TlsSplitResult.Fragmented(
            chunks = chunks,
            strategy = strategy,
            sniHost = inspection.sniHost,
            splitOffset = splitOffset
        )
    }

    private fun computeSplitOffset(packet: ByteArray, inspection: ClientHelloInspection): Int {
        if (inspection.sniHostStartOffset > 5 && inspection.sniHostLength >= 2) {
            val mid = inspection.sniHostStartOffset + (inspection.sniHostLength / 2)
            if (mid in 6 until packet.size) return mid
        }
        // SNI 확장을 찾지 못한 경우 TLS 레코드 페이로드 중간 지점(최소 6바이트)에서 분할
        return (5 + (inspection.tlsRecordLength / 2)).coerceIn(6, packet.size - 1)
    }

    private fun splitIntoTwoTlsRecords(
        packet: ByteArray,
        recordLength: Int,
        absoluteSplitOffset: Int
    ): List<ByteArray>? {
        val recordEnd = 5 + recordLength
        if (recordEnd > packet.size) return null
        val firstPayloadLen = absoluteSplitOffset - 5
        val secondPayloadLen = recordLength - firstPayloadLen
        if (firstPayloadLen <= 0 || secondPayloadLen <= 0) return null

        val major = packet[1]
        val minor = packet[2]

        val record1 = ByteArray(5 + firstPayloadLen)
        record1[0] = TLS_CONTENT_TYPE_HANDSHAKE.toByte()
        record1[1] = major
        record1[2] = minor
        record1[3] = ((firstPayloadLen ushr 8) and 0xFF).toByte()
        record1[4] = (firstPayloadLen and 0xFF).toByte()
        System.arraycopy(packet, 5, record1, 5, firstPayloadLen)

        val trailingLen = packet.size - recordEnd
        val record2 = ByteArray(5 + secondPayloadLen + trailingLen)
        record2[0] = TLS_CONTENT_TYPE_HANDSHAKE.toByte()
        record2[1] = major
        record2[2] = minor
        record2[3] = ((secondPayloadLen ushr 8) and 0xFF).toByte()
        record2[4] = (secondPayloadLen and 0xFF).toByte()
        System.arraycopy(packet, absoluteSplitOffset, record2, 5, secondPayloadLen)
        if (trailingLen > 0) {
            System.arraycopy(packet, recordEnd, record2, 5 + secondPayloadLen, trailingLen)
        }

        return listOf(record1, record2)
    }

    private fun readUInt16(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)
    }
}
