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
 * APK 내부의 기존 서명 및 서명 스탬프를 제거하고 AndroidManifest.xml을 패치한 뒤,
 * Android 14/15(16KB 페이지 포함) 요건에 맞게 2-Pass 스트리밍 ZIP 정렬하여 재패키징합니다.
 */
class ApkRepackager(
    private val manifestPatcher: ManifestPatcher = ManifestPatcher()
) {

    companion object {
        private const val ALIGN_DEFAULT_STORED = 4
        private const val ALIGN_SHARED_OBJECT = 16384 // Android 15 16KB page size 대응
        private const val LOCAL_FILE_HEADER_FIXED_SIZE = 30
        private const val STREAM_BUFFER_BYTES = 64 * 1024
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
        val sharedBuffer = ByteArray(STREAM_BUFFER_BYTES)

        ZipFile(inputApk).use { zipFile ->
            FileOutputStream(outputApk).use { fos ->
                val buffered = BufferedOutputStream(fos, STREAM_BUFFER_BYTES)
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
                            zos.flush()
                            continue
                        }

                        val shouldStoreAligned = shouldKeepUncompressedAligned(origEntry)
                        if (shouldStoreAligned) {
                            val alignment = if (name.endsWith(".so", ignoreCase = true)) {
                                ALIGN_SHARED_OBJECT
                            } else {
                                ALIGN_DEFAULT_STORED
                            }
                            writeAlignedStoredEntryStreaming(
                                zipFile = zipFile,
                                origEntry = origEntry,
                                zos = zos,
                                countingOut = countingOut,
                                name = name,
                                alignment = alignment,
                                buffer = sharedBuffer
                            )
                        } else {
                            val newEntry = ZipEntry(name).apply {
                                method = ZipEntry.DEFLATED
                            }
                            zos.putNextEntry(newEntry)
                            zipFile.getInputStream(origEntry).use { input ->
                                while (true) {
                                    val read = input.read(sharedBuffer)
                                    if (read <= 0) break
                                    zos.write(sharedBuffer, 0, read)
                                }
                            }
                            zos.closeEntry()
                            zos.flush()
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
        zos.flush()
    }

    /**
     * 대용량 .so / resources.arsc / 무압축 에셋에서 OOM을 방지하기 위해
     * 1패스에서 CRC32·크기만 계산하고 2패스에서 정밀 정렬 패딩 후 64KB 청크로 스트리밍 복사합니다.
     */
    private fun writeAlignedStoredEntryStreaming(
        zipFile: ZipFile,
        origEntry: ZipEntry,
        zos: ZipOutputStream,
        countingOut: CountingOutputStream,
        name: String,
        alignment: Int,
        buffer: ByteArray
    ) {
        // 직전 엔트리의 ZipOutputStream 내부 버퍼 잔여 바이트를 모두 비워 정확한 오프셋 확보
        zos.flush()

        val crc32 = CRC32()
        var totalSize = 0L
        zipFile.getInputStream(origEntry).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                crc32.update(buffer, 0, read)
                totalSize += read
            }
        }

        val nameBytesLen = name.toByteArray(Charsets.UTF_8).size
        val baseDataOffset = countingOut.bytesWritten + LOCAL_FILE_HEADER_FIXED_SIZE + nameBytesLen
        val padding = ((alignment - (baseDataOffset % alignment)) % alignment).toInt()

        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = totalSize
            compressedSize = totalSize
            crc = crc32.value
            if (padding > 0) {
                extra = ByteArray(padding)
            }
        }
        zos.putNextEntry(entry)
        zipFile.getInputStream(origEntry).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                zos.write(buffer, 0, read)
            }
        }
        zos.closeEntry()
        zos.flush()
    }

    private fun shouldKeepUncompressedAligned(entry: ZipEntry): Boolean {
        val name = entry.name
        if (name == "resources.arsc") return true
        if (name.endsWith(".so", ignoreCase = true)) return true
        return entry.method == ZipEntry.STORED
    }

    private fun isSignatureMetadata(entryName: String): Boolean {
        if (entryName.equals("stamp-cert-sha256", ignoreCase = true)) return true
        if (!entryName.startsWith("META-INF/")) return false
        val fileName = entryName.removePrefix("META-INF/")
        if (fileName.contains("/")) return false
        val upper = fileName.uppercase()
        return upper == "MANIFEST.MF" ||
            upper == "STAMP-CERT-SHA256" ||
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
