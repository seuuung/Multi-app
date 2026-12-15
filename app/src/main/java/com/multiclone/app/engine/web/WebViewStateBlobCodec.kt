package com.multiclone.app.engine.web

import android.os.Bundle
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * WebView.saveState(Bundle) 데이터를 Android Parcel 포맷에 의존하지 않고
 * 자체 버전 헤더 바이너리 포맷으로 안전하게 직렬화·역직렬화합니다.
 */
object WebViewStateBlobCodec {

    private val MAGIC = byteArrayOf(
        'M'.code.toByte(),
        'C'.code.toByte(),
        'W'.code.toByte(),
        'S'.code.toByte()
    )
    private const val FORMAT_VERSION = 1
    private const val MAX_ENTRY_COUNT = 256
    private const val MAX_KEY_BYTES = 4096

    /** 디스크 I/O 및 메모리 보호를 위한 단일 프로필 스냅샷 최대 크기(2MB). */
    const val MAX_STATE_BYTES = 2 * 1024 * 1024

    private const val TYPE_BYTE_ARRAY: Byte = 1
    private const val TYPE_STRING: Byte = 2
    private const val TYPE_INT: Byte = 3
    private const val TYPE_LONG: Byte = 4
    private const val TYPE_BOOLEAN: Byte = 5

    fun encodeBundle(bundle: Bundle): ByteArray? {
        val entries = extractBundleEntries(bundle) ?: return null
        return encodeEntries(entries)
    }

    internal fun extractBundleEntries(bundle: Bundle): Map<String, Any>? {
        val keys = bundle.keySet()
        if (keys.isNullOrEmpty()) return null
        val entries = LinkedHashMap<String, Any>(keys.size)
        for (key in keys) {
            if (key == null) return null
            @Suppress("DEPRECATION")
            val value = bundle.get(key) ?: continue
            if (!isSupportedValue(value)) {
                return null
            }
            entries[key] = value
        }
        return if (entries.isEmpty()) null else entries
    }

    fun decodeBundle(raw: ByteArray): Bundle? {
        val entries = decodeEntries(raw) ?: return null
        return Bundle().apply {
            for ((key, value) in entries) {
                when (value) {
                    is ByteArray -> putByteArray(key, value)
                    is String -> putString(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Boolean -> putBoolean(key, value)
                }
            }
        }
    }

    internal fun encodeEntries(entries: Map<String, Any>): ByteArray? {
        if (entries.isEmpty() || entries.size > MAX_ENTRY_COUNT) return null
        val sortedKeys = entries.keys.sorted()
        return runCatching {
            val baos = ByteArrayOutputStream(minOf(4096, MAX_STATE_BYTES))
            DataOutputStream(baos).use { dos ->
                dos.write(MAGIC)
                dos.writeInt(FORMAT_VERSION)
                dos.writeInt(sortedKeys.size)

                for (key in sortedKeys) {
                    val value = entries[key] ?: return null
                    val keyBytes = key.toByteArray(Charsets.UTF_8)
                    if (keyBytes.size > MAX_KEY_BYTES) return null
                    dos.writeInt(keyBytes.size)
                    dos.write(keyBytes)

                    when (value) {
                        is ByteArray -> {
                            dos.writeByte(TYPE_BYTE_ARRAY.toInt())
                            dos.writeInt(value.size)
                            dos.write(value)
                        }
                        is String -> {
                            val strBytes = value.toByteArray(Charsets.UTF_8)
                            dos.writeByte(TYPE_STRING.toInt())
                            dos.writeInt(strBytes.size)
                            dos.write(strBytes)
                        }
                        is Int -> {
                            dos.writeByte(TYPE_INT.toInt())
                            dos.writeInt(value)
                        }
                        is Long -> {
                            dos.writeByte(TYPE_LONG.toInt())
                            dos.writeLong(value)
                        }
                        is Boolean -> {
                            dos.writeByte(TYPE_BOOLEAN.toInt())
                            dos.writeBoolean(value)
                        }
                        else -> return null
                    }
                    if (baos.size() > MAX_STATE_BYTES) return null
                }
                dos.flush()
            }
            val result = baos.toByteArray()
            if (result.size > MAX_STATE_BYTES) null else result
        }.getOrNull()
    }

    internal fun decodeEntries(raw: ByteArray): Map<String, Any>? {
        if (raw.size < MAGIC.size + 8 || raw.size > MAX_STATE_BYTES) return null
        return runCatching {
            val bais = ByteArrayInputStream(raw)
            DataInputStream(bais).use { dis ->
                val header = ByteArray(MAGIC.size)
                dis.readFully(header)
                if (!header.contentEquals(MAGIC)) return null

                val version = dis.readInt()
                if (version != FORMAT_VERSION) return null

                val count = dis.readInt()
                if (count <= 0 || count > MAX_ENTRY_COUNT) return null

                val entries = LinkedHashMap<String, Any>(count)
                repeat(count) {
                    val keyLen = dis.readInt()
                    if (keyLen < 0 || keyLen > MAX_KEY_BYTES || keyLen > bais.available()) {
                        return null
                    }
                    val keyBytes = ByteArray(keyLen)
                    dis.readFully(keyBytes)
                    val key = String(keyBytes, Charsets.UTF_8)

                    val type = dis.readByte()
                    val value: Any = when (type) {
                        TYPE_BYTE_ARRAY -> {
                            val len = dis.readInt()
                            if (len < 0 || len > bais.available()) return null
                            ByteArray(len).also { dis.readFully(it) }
                        }
                        TYPE_STRING -> {
                            val len = dis.readInt()
                            if (len < 0 || len > bais.available()) return null
                            val strBytes = ByteArray(len)
                            dis.readFully(strBytes)
                            String(strBytes, Charsets.UTF_8)
                        }
                        TYPE_INT -> dis.readInt()
                        TYPE_LONG -> dis.readLong()
                        TYPE_BOOLEAN -> dis.readBoolean()
                        else -> return null
                    }
                    entries[key] = value
                }

                // 트레일링 잔여 바이트가 남아 있으면 손상된 데이터로 간주
                if (bais.available() != 0) return null
                entries
            }
        }.getOrNull()
    }

    private fun isSupportedValue(value: Any): Boolean =
        value is ByteArray ||
            value is String ||
            value is Int ||
            value is Long ||
            value is Boolean
}
