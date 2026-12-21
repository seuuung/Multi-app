package com.multiclone.app.engine.axml

object AxmlConstants {
    const val RES_STRING_POOL_TYPE: Short = 0x0001
    const val RES_XML_TYPE: Short = 0x0003
    const val RES_XML_START_NAMESPACE_TYPE: Short = 0x0100
    const val RES_XML_END_NAMESPACE_TYPE: Short = 0x0101
    const val RES_XML_START_ELEMENT_TYPE: Short = 0x0102
    const val RES_XML_END_ELEMENT_TYPE: Short = 0x0103
    const val RES_XML_CDATA_TYPE: Short = 0x0104
    const val RES_XML_RESOURCE_MAP_TYPE: Short = 0x0180

    const val STRING_POOL_SORTED_FLAG: Int = 1 shl 0
    const val STRING_POOL_UTF8_FLAG: Int = 1 shl 8

    const val TYPE_REFERENCE: Byte = 0x01
    const val TYPE_STRING: Byte = 0x03

    const val ANDROID_NS_URI = "http://schemas.android.com/apk/res/android"

    // Android framework attr resource IDs
    const val ATTR_ID_LABEL = 0x01010001
    const val ATTR_ID_NAME = 0x01010003
    const val ATTR_ID_MANAGE_SPACE_ACTIVITY = 0x01010004
    const val ATTR_ID_PERMISSION = 0x01010006
    const val ATTR_ID_READ_PERMISSION = 0x01010007
    const val ATTR_ID_WRITE_PERMISSION = 0x01010008
    const val ATTR_ID_PERMISSION_GROUP = 0x0101000a
    const val ATTR_ID_SHARED_USER_ID = 0x0101000b
    const val ATTR_ID_PROCESS = 0x01010011
    const val ATTR_ID_TASK_AFFINITY = 0x01010012
    const val ATTR_ID_AUTHORITIES = 0x01010018
    const val ATTR_ID_SHARED_USER_LABEL = 0x01010261
    const val ATTR_ID_BACKUP_AGENT = 0x0101027f
    const val ATTR_ID_TARGET_ACTIVITY = 0x01010402
    const val ATTR_ID_APP_COMPONENT_FACTORY = 0x0101057a
}

sealed interface AxmlChunk {
    val type: Short
}

data class RawChunk(
    override val type: Short,
    val headerSize: Short,
    val fullBytes: ByteArray
) : AxmlChunk

data class ResourceMapChunk(
    val resourceIds: IntArray
) : AxmlChunk {
    override val type: Short = AxmlConstants.RES_XML_RESOURCE_MAP_TYPE
}

data class AxmlAttribute(
    var namespaceIndex: Int,
    var nameIndex: Int,
    var rawValueIndex: Int,
    var valueSize: Short,
    var valueRes0: Byte,
    var valueType: Byte,
    var valueData: Int
)

data class StartElementChunk(
    val lineNumber: Int,
    val commentIndex: Int,
    val namespaceIndex: Int,
    val nameIndex: Int,
    val attributeStart: Short,
    val attributeSize: Short,
    val idIndex: Short,
    val classIndex: Short,
    val styleIndex: Short,
    val attributes: MutableList<AxmlAttribute>
) : AxmlChunk {
    override val type: Short = AxmlConstants.RES_XML_START_ELEMENT_TYPE
}
