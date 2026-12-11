package com.multiclone.app.engine.axml

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Android Binary XML(AXML)의 StringPool 청크를 파싱하고,
 * 기존 인덱스를 보존한 채 문자열을 추가하여 다시 직렬화합니다.
 */
class BinaryXmlStringPool(
    val strings: MutableList<String>,
    val isUtf8: Boolean,
    val flags: Int,
    val styleOffsets: IntArray,
    val stylesRawData: ByteArray
) : AxmlChunk {

    override val type: Short = AxmlConstants.RES_STRING_POOL_TYPE

    fun getOrNull(index: Int): String? =
        if (index in strings.indices) strings[index] else null

    /**
     * 기존 StringPool 인덱스(및 ResourceMap/Style 매핑)를 깨뜨리지 않도록
     * 새 문자열은 항상 끝에 추가합니다.
     */
    fun appendString(value: String): Int {
        strings.add(value)
        return strings.lastIndex
    }

    fun serialize(): ByteArray {
        val stringCount = strings.size
        val styleCount = styleOffsets.size
        val headerSize = 28

        val stringOffsets = IntArray(stringCount)
        val stringDataOut = ByteArrayOutputStream()

        for (i in 0 until stringCount) {
            stringOffsets[i] = stringDataOut.size()
            val text = strings[i]
            if (isUtf8) {
                writeUtf8String(stringDataOut, text)
            } else {
                writeUtf16String(stringDataOut, text)
            }
        }

        // 문자열 데이터 블록은 4바이트 경계 정렬
        while (stringDataOut.size() % 4 != 0) {
            stringDataOut.write(0)
        }
        val stringBytes = stringDataOut.toByteArray()

        val stringsStart = headerSize + stringCount * 4 + styleCount * 4
        val stylesStart = if (styleCount > 0 && stylesRawData.isNotEmpty()) {
            stringsStart + stringBytes.size
        } else {
            0
        }

        val unalignedChunkSize = stringsStart + stringBytes.size + if (stylesStart > 0) stylesRawData.size else 0
        val padding = (4 - (unalignedChunkSize % 4)) % 4
        val totalChunkSize = unalignedChunkSize + padding

        // 문자열 추가 시 정렬 보장이 깨지므로 SORTED_FLAG 제거
        val outFlags = flags and AxmlConstants.STRING_POOL_SORTED_FLAG.inv()

        val buf = ByteBuffer.allocate(totalChunkSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(AxmlConstants.RES_STRING_POOL_TYPE)
        buf.putShort(headerSize.toShort())
        buf.putInt(totalChunkSize)
        buf.putInt(stringCount)
        buf.putInt(styleCount)
        buf.putInt(outFlags)
        buf.putInt(stringsStart)
        buf.putInt(stylesStart)

        for (offset in stringOffsets) {
            buf.putInt(offset)
        }
        for (offset in styleOffsets) {
            buf.putInt(offset)
        }
        buf.put(stringBytes)
        if (stylesStart > 0) {
            buf.put(stylesRawData)
        }
        repeat(padding) { buf.put(0) }
        return buf.array()
    }

    companion object {
        fun parse(chunkBytes: ByteArray): BinaryXmlStringPool {
            val buf = ByteBuffer.wrap(chunkBytes).order(ByteOrder.LITTLE_ENDIAN)
            val type = buf.short
            require(type == AxmlConstants.RES_STRING_POOL_TYPE) {
                "StringPool 청크 타입 불일치: $type"
            }
            val headerSize = buf.short.toInt() and 0xFFFF
            val chunkSize = buf.int
            val stringCount = buf.int
            val styleCount = buf.int
            val flags = buf.int
            val stringsStart = buf.int
            val stylesStart = buf.int

            val isUtf8 = (flags and AxmlConstants.STRING_POOL_UTF8_FLAG) != 0

            // headerSize가 28보다 크다면 오프셋 테이블 시작 위치로 이동
            buf.position(headerSize)
            val stringOffsets = IntArray(stringCount) { buf.int }
            val styleOffsets = IntArray(styleCount) { buf.int }

            val strings = ArrayList<String>(stringCount)
            for (i in 0 until stringCount) {
                val offset = stringsStart + stringOffsets[i]
                val decoded = if (isUtf8) {
                    readUtf8String(chunkBytes, offset)
                } else {
                    readUtf16String(chunkBytes, offset)
                }
                strings.add(decoded)
            }

            val stylesRawData = if (styleCount > 0 && stylesStart > 0 && stylesStart < chunkSize) {
                chunkBytes.copyOfRange(stylesStart, chunkSize)
            } else {
                ByteArray(0)
            }

            return BinaryXmlStringPool(
                strings = strings,
                isUtf8 = isUtf8,
                flags = flags,
                styleOffsets = styleOffsets,
                stylesRawData = stylesRawData
            )
        }

        private fun readUtf8String(data: ByteArray, startOffset: Int): String {
            var pos = startOffset
            // UTF-16 코드 유닛 길이 건너뛰기
            val charLenFirst = data[pos++].toInt() and 0xFF
            if ((charLenFirst and 0x80) != 0) {
                pos++
            }
            // UTF-8 바이트 길이 읽기
            var byteLen = data[pos++].toInt() and 0xFF
            if ((byteLen and 0x80) != 0) {
                byteLen = ((byteLen and 0x7F) shl 8) or (data[pos++].toInt() and 0xFF)
            }
            return String(data, pos, byteLen, StandardCharsets.UTF_8)
        }

        private fun writeUtf8String(out: ByteArrayOutputStream, text: String) {
            val utf8 = text.toByteArray(StandardCharsets.UTF_8)
            writeUtf8Length(out, text.length)
            writeUtf8Length(out, utf8.size)
            out.write(utf8)
            out.write(0)
        }

        private fun writeUtf8Length(out: ByteArrayOutputStream, length: Int) {
            if (length > 0x7F) {
                out.write(((length shr 8) and 0x7F) or 0x80)
                out.write(length and 0xFF)
            } else {
                out.write(length and 0x7F)
            }
        }

        private fun readUtf16String(data: ByteArray, startOffset: Int): String {
            var pos = startOffset
            var charLen = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
            pos += 2
            if ((charLen and 0x8000) != 0) {
                val low = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
                pos += 2
                charLen = ((charLen and 0x7FFF) shl 16) or low
            }
            return String(data, pos, charLen * 2, StandardCharsets.UTF_16LE)
        }

        private fun writeUtf16String(out: ByteArrayOutputStream, text: String) {
            val charLen = text.length
            if (charLen > 0x7FFF) {
                val high = ((charLen shr 16) and 0x7FFF) or 0x8000
                val low = charLen and 0xFFFF
                writeShortLe(out, high)
                writeShortLe(out, low)
            } else {
                writeShortLe(out, charLen)
            }
            out.write(text.toByteArray(StandardCharsets.UTF_16LE))
            out.write(0)
            out.write(0)
        }

        private fun writeShortLe(out: ByteArrayOutputStream, value: Int) {
            out.write(value and 0xFF)
            out.write((value shr 8) and 0xFF)
        }
    }
}
