package com.multiclone.app.engine.apk

import com.multiclone.app.engine.axml.ManifestPatchRequest
import com.multiclone.app.engine.axml.ManifestPatcher
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * APK 내부의 기존 서명을 제거하고 AndroidManifest.xml을 패치한 뒤,
 * Android 14/15(16KB 페이지 포함) 요건에 맞게 ZIP 정렬하여 재패키징합니다.
 */
class ApkRepackager(
    private val manifestPatcher: ManifestPatcher = ManifestPatcher()
) {

    companion object {
        private const val ALIGN_DEFAULT_STORED = 4
        private const val ALIGN_SHARED_OBJECT = 16384 // Android 15 16KB page size 대응
        private const val LOCAL_FILE_HEADER_FIXED_SIZE = 30
    }

    fun repackage(
        inputApk: File,
        outputApk: File,
        patchRequest: ManifestPatchRequest
    ) {
        repackageInternal(inputApk, outputApk) { rawManifest ->
            manifestPatcher.patch(rawManifest, patchRequest).patchedBytes
        }
    }

    /**
     * 이미 복제 설치된 앱의 이름만 바꾸기 위해 AndroidManifest.xml의 라벨만 교체하고 정렬 재패키징합니다.
     * customAppLabel이 null이면 매니페스트를 수정하지 않고 기존 서명만 제거·정렬합니다(Split APK용).
     */
    fun repackageLabelOnly(
        inputApk: File,
        outputApk: File,
        newAppLabel: String?
    ) {
        repackageInternal(inputApk, outputApk) { rawManifest ->
            if (newAppLabel != null) {
                manifestPatcher.patchAppLabelOnly(rawManifest, newAppLabel).patchedBytes
            } else {
                rawManifest
            }
        }
    }

    private fun repackageInternal(
        inputApk: File,
        outputApk: File,
        manifestTransform: (ByteArray) -> ByteArray
    ) {
        outputApk.parentFile?.mkdirs()

        ZipFile(inputApk).use { zipFile ->
            FileOutputStream(outputApk).use { fos ->
                val buffered = BufferedOutputStream(fos, 64 * 1024)
                val countingOut = CountingOutputStream(buffered)
                ZipOutputStream(countingOut).use { zos ->
                    val entries = zipFile.entries()
                    while (entries.hasMoreElements()) {
                        val origEntry = entries.nextElement()
                        val name = origEntry.name

                        if (isSignatureMetadata(name)) {
                            continue
                        }

                        if (name == "AndroidManifest.xml") {
                            val rawManifest = zipFile.getInputStream(origEntry).use { it.readBytes() }
                            val patched = manifestTransform(rawManifest)
                            writeDeflatedEntry(zos, name, patched)
                            continue
                        }

                        if (origEntry.isDirectory) {
                            val dirEntry = ZipEntry(name).apply {
                                method = ZipEntry.STORED
                                size = 0
                                compressedSize = 0
                                crc = 0
                            }
                            zos.putNextEntry(dirEntry)
                            zos.closeEntry()
                            continue
                        }

                        val shouldStoreAligned = shouldKeepUncompressedAligned(origEntry)
                        if (shouldStoreAligned) {
                            val alignment = if (name.endsWith(".so", ignoreCase = true)) {
                                ALIGN_SHARED_OBJECT
                            } else {
                                ALIGN_DEFAULT_STORED
                            }
                            val data = zipFile.getInputStream(origEntry).use { it.readBytes() }
                            writeAlignedStoredEntry(zos, countingOut, name, data, alignment)
                        } else {
                            val newEntry = ZipEntry(name).apply {
                                method = ZipEntry.DEFLATED
                            }
                            zos.putNextEntry(newEntry)
                            zipFile.getInputStream(origEntry).use { input ->
                                input.copyTo(zos, bufferSize = 32 * 1024)
                            }
                            zos.closeEntry()
                        }
                    }
                }
            }
        }
    }

    private fun writeDeflatedEntry(zos: ZipOutputStream, name: String, data: ByteArray) {
        val entry = ZipEntry(name).apply {
            method = ZipEntry.DEFLATED
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    private fun writeAlignedStoredEntry(
        zos: ZipOutputStream,
        countingOut: CountingOutputStream,
        name: String,
        data: ByteArray,
        alignment: Int
    ) {
        val crc32 = CRC32().apply { update(data) }
        val nameBytesLen = name.toByteArray(Charsets.UTF_8).size
        val baseDataOffset = countingOut.bytesWritten + LOCAL_FILE_HEADER_FIXED_SIZE + nameBytesLen
        val padding = ((alignment - (baseDataOffset % alignment)) % alignment).toInt()

        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = data.size.toLong()
            crc = crc32.value
            if (padding > 0) {
                extra = ByteArray(padding)
            }
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    private fun shouldKeepUncompressedAligned(entry: ZipEntry): Boolean {
        val name = entry.name
        if (name == "resources.arsc") return true
        if (name.endsWith(".so", ignoreCase = true)) return true
        return entry.method == ZipEntry.STORED
    }

    private fun isSignatureMetadata(entryName: String): Boolean {
        if (!entryName.startsWith("META-INF/")) return false
        val fileName = entryName.removePrefix("META-INF/")
        if (fileName.contains("/")) return false
        val upper = fileName.uppercase()
        return upper == "MANIFEST.MF" ||
            upper.endsWith(".SF") ||
            upper.endsWith(".RSA") ||
            upper.endsWith(".DSA") ||
            upper.endsWith(".EC") ||
            upper.startsWith("SIG-")
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            bytesWritten += 1L
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            bytesWritten += len.toLong()
        }
    }
}
