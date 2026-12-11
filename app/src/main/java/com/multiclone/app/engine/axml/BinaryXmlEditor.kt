package com.multiclone.app.engine.axml

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Android Binary XML(AXML) 문서를 청크 단위로 파싱·수정·직렬화합니다.
 */
class BinaryXmlDocument(
    val stringPool: BinaryXmlStringPool,
    val resourceMap: ResourceMapChunk?,
    val chunks: MutableList<AxmlChunk>
) {
    fun getString(index: Int): String? = stringPool.getOrNull(index)

    fun getResourceIdForStringIndex(index: Int): Int? {
        val ids = resourceMap?.resourceIds ?: return null
        return if (index in ids.indices) ids[index] else null
    }

    fun setStringAttribute(attr: AxmlAttribute, newValue: String) {
        val newIndex = stringPool.appendString(newValue)
        attr.rawValueIndex = newIndex
        attr.valueSize = 8
        attr.valueRes0 = 0
        attr.valueType = AxmlConstants.TYPE_STRING
        attr.valueData = newIndex
    }

    fun getStringAttributeValue(attr: AxmlAttribute): String? {
        if (attr.valueType == AxmlConstants.TYPE_STRING) {
            return stringPool.getOrNull(attr.valueData) ?: stringPool.getOrNull(attr.rawValueIndex)
        }
        return stringPool.getOrNull(attr.rawValueIndex)
    }

    fun serialize(): ByteArray {
        val body = ByteArrayOutputStream()
        for (chunk in chunks) {
            when (chunk) {
                is BinaryXmlStringPool -> body.write(chunk.serialize())
                is ResourceMapChunk -> body.write(serializeResourceMap(chunk))
                is StartElementChunk -> body.write(serializeStartElement(chunk))
                is RawChunk -> body.write(chunk.fullBytes)
            }
        }
        val bodyBytes = body.toByteArray()
        val totalSize = 8 + bodyBytes.size
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(AxmlConstants.RES_XML_TYPE)
        out.putShort(8)
        out.putInt(totalSize)
        out.put(bodyBytes)
        return out.array()
    }

    private fun serializeResourceMap(chunk: ResourceMapChunk): ByteArray {
        val size = 8 + chunk.resourceIds.size * 4
        val buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(AxmlConstants.RES_XML_RESOURCE_MAP_TYPE)
        buf.putShort(8)
        buf.putInt(size)
        for (id in chunk.resourceIds) {
            buf.putInt(id)
        }
        return buf.array()
    }

    private fun serializeStartElement(chunk: StartElementChunk): ByteArray {
        val headerSize = 16
        val attrExtSize = 20
        val attrSize = 20
        val totalSize = headerSize + attrExtSize + chunk.attributes.size * attrSize

        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(AxmlConstants.RES_XML_START_ELEMENT_TYPE)
        buf.putShort(headerSize.toShort())
        buf.putInt(totalSize)
        buf.putInt(chunk.lineNumber)
        buf.putInt(chunk.commentIndex)

        buf.putInt(chunk.namespaceIndex)
        buf.putInt(chunk.nameIndex)
        buf.putShort(attrExtSize.toShort())
        buf.putShort(attrSize.toShort())
        buf.putShort(chunk.attributes.size.toShort())
        buf.putShort(chunk.idIndex)
        buf.putShort(chunk.classIndex)
        buf.putShort(chunk.styleIndex)

        for (attr in chunk.attributes) {
            buf.putInt(attr.namespaceIndex)
            buf.putInt(attr.nameIndex)
            buf.putInt(attr.rawValueIndex)
            buf.putShort(attr.valueSize)
            buf.put(attr.valueRes0)
            buf.put(attr.valueType)
            buf.putInt(attr.valueData)
        }
        return buf.array()
    }

    companion object {
        fun parse(bytes: ByteArray): BinaryXmlDocument {
            require(bytes.size >= 8) { "AXML 바이트 크기가 너무 작습니다." }
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val rootType = buf.short
            require(rootType == AxmlConstants.RES_XML_TYPE) {
                "유효한 Binary XML 파일이 아닙니다. (header=0x${rootType.toInt().toString(16)})"
            }
            val rootHeaderSize = buf.short.toInt() and 0xFFFF
            val rootSize = buf.int
            val limit = minOf(bytes.size, rootSize)

            var pos = rootHeaderSize
            var stringPool: BinaryXmlStringPool? = null
            var resourceMap: ResourceMapChunk? = null
            val chunks = mutableListOf<AxmlChunk>()

            while (pos + 8 <= limit) {
                val chunkBuf = ByteBuffer.wrap(bytes, pos, limit - pos).order(ByteOrder.LITTLE_ENDIAN)
                val chunkType = chunkBuf.short
                val chunkHeaderSize = chunkBuf.short
                val chunkSize = chunkBuf.int

                require(chunkSize >= 8 && pos + chunkSize <= limit) {
                    "AXML 청크 크기가 유효 범위를 벗어났습니다. (pos=$pos, size=$chunkSize, limit=$limit)"
                }

                val chunkBytes = bytes.copyOfRange(pos, pos + chunkSize)
                val parsed: AxmlChunk = when (chunkType) {
                    AxmlConstants.RES_STRING_POOL_TYPE -> {
                        BinaryXmlStringPool.parse(chunkBytes).also { stringPool = it }
                    }
                    AxmlConstants.RES_XML_RESOURCE_MAP_TYPE -> {
                        parseResourceMap(chunkBytes).also { resourceMap = it }
                    }
                    AxmlConstants.RES_XML_START_ELEMENT_TYPE -> {
                        parseStartElement(chunkBytes)
                    }
                    else -> {
                        RawChunk(chunkType, chunkHeaderSize, chunkBytes)
                    }
                }
                chunks.add(parsed)
                pos += chunkSize
            }

            val resolvedPool = requireNotNull(stringPool) {
                "AXML 파일에 StringPool 청크가 없습니다."
            }
            return BinaryXmlDocument(resolvedPool, resourceMap, chunks)
        }

        private fun parseResourceMap(chunkBytes: ByteArray): ResourceMapChunk {
            val buf = ByteBuffer.wrap(chunkBytes).order(ByteOrder.LITTLE_ENDIAN)
            buf.short // type
            val headerSize = buf.short.toInt() and 0xFFFF
            val size = buf.int
            val count = (size - headerSize) / 4
            buf.position(headerSize)
            val ids = IntArray(count) { buf.int }
            return ResourceMapChunk(ids)
        }

        private fun parseStartElement(chunkBytes: ByteArray): StartElementChunk {
            val buf = ByteBuffer.wrap(chunkBytes).order(ByteOrder.LITTLE_ENDIAN)
            buf.short // type
            val headerSize = buf.short.toInt() and 0xFFFF
            buf.int // size
            val lineNumber = buf.int
            val commentIndex = buf.int

            buf.position(headerSize)
            val namespaceIndex = buf.int
            val nameIndex = buf.int
            val attributeStart = buf.short
            val attributeSize = buf.short
            val attributeCount = buf.short.toInt() and 0xFFFF
            val idIndex = buf.short
            val classIndex = buf.short
            val styleIndex = buf.short

            val attrsBase = headerSize + (attributeStart.toInt() and 0xFFFF)
            val attrStep = attributeSize.toInt() and 0xFFFF
            val attributes = ArrayList<AxmlAttribute>(attributeCount)

            for (i in 0 until attributeCount) {
                buf.position(attrsBase + i * attrStep)
                val attrNs = buf.int
                val attrName = buf.int
                val rawValue = buf.int
                val valueSize = buf.short
                val valueRes0 = buf.get()
                val valueType = buf.get()
                val valueData = buf.int
                attributes.add(
                    AxmlAttribute(
                        namespaceIndex = attrNs,
                        nameIndex = attrName,
                        rawValueIndex = rawValue,
                        valueSize = valueSize,
                        valueRes0 = valueRes0,
                        valueType = valueType,
                        valueData = valueData
                    )
                )
            }

            return StartElementChunk(
                lineNumber = lineNumber,
                commentIndex = commentIndex,
                namespaceIndex = namespaceIndex,
                nameIndex = nameIndex,
                attributeStart = attributeStart,
                attributeSize = attributeSize,
                idIndex = idIndex,
                classIndex = classIndex,
                styleIndex = styleIndex,
                attributes = attributes
            )
        }
    }
}
