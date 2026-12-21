package com.multiclone.app.engine.apk

import com.android.apksig.ApkVerifier
import com.multiclone.app.engine.axml.AxmlAttribute
import com.multiclone.app.engine.axml.AxmlChunk
import com.multiclone.app.engine.axml.AxmlConstants
import com.multiclone.app.engine.axml.BinaryXmlDocument
import com.multiclone.app.engine.axml.BinaryXmlStringPool
import com.multiclone.app.engine.axml.ManifestPatchRequest
import com.multiclone.app.engine.axml.ResourceMapChunk
import com.multiclone.app.engine.axml.StartElementChunk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ApkRepackagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun repackageAndSignApk_alignsEntriesStripsOldSignatureAndPassesApksigVerifier() {
        val inputApk = tempFolder.newFile("input.apk")
        val repackagedApk = tempFolder.newFile("repackaged.apk")
        val signedApk = tempFolder.newFile("signed.apk")
        val keystoreFile = File(tempFolder.root, "test_signer.p12")

        createMinimalTestApk(inputApk)

        val repackager = ApkRepackager()
        repackager.repackage(
            inputApk = inputApk,
            outputApk = repackagedApk,
            patchRequest = ManifestPatchRequest(
                sourcePackageName = "com.demo.app",
                targetPackageName = "com.demo.app.mc1",
                cloneSuffix = "mc1",
                customAppLabel = null
            )
        )

        // 기존 서명 파일 및 Play 서명 스탬프 제거 및 패치된 매니페스트 검증
        ZipFile(repackagedApk).use { zip ->
            assertNull(zip.getEntry("META-INF/CERT.RSA"))
            assertNull(zip.getEntry("META-INF/CERT.SF"))
            assertNull(zip.getEntry("META-INF/MANIFEST.MF"))
            assertNull(zip.getEntry("stamp-cert-sha256"))
            val manifestEntry = zip.getEntry("AndroidManifest.xml")
            assertNotNull(manifestEntry)
            val parsed = BinaryXmlDocument.parse(zip.getInputStream(manifestEntry).readBytes())
            val manifestEl = parsed.chunks.filterIsInstance<StartElementChunk>()
                .first { parsed.getString(it.nameIndex) == "manifest" }
            val pkgAttr = manifestEl.attributes.first { parsed.getString(it.nameIndex) == "package" }
            assertEquals("com.demo.app.mc1", parsed.getStringAttributeValue(pkgAttr))
            val soBytes = zip.getInputStream(zip.getEntry("lib/arm64-v8a/libdemo.so")).readBytes()
            assertEquals(180 * 1024, soBytes.size)
            assertEquals(0x7F.toByte(), soBytes[0])
            assertEquals(0x7F.toByte(), soBytes.last())
        }

        // ZIP 정렬 검증: resources.arsc(4B), lib/arm64-v8a/libdemo.so(16384B)
        val offsets = scanLocalEntryDataOffsets(repackagedApk)
        val arscOffset = requireNotNull(offsets["resources.arsc"])
        val soOffset = requireNotNull(offsets["lib/arm64-v8a/libdemo.so"])
        assertEquals("resources.arsc must be 4-byte aligned", 0L, arscOffset % 4L)
        assertEquals(".so must be 16KB aligned", 0L, soOffset % 16384L)

        // v1/v2/v3 서명 및 apksig ApkVerifier 검증 (API 24~35 전 구간에서 v2 + v3 동시 검증)
        val signerManager = ApkSignerManager(
            keystoreFile = keystoreFile,
            passwordProvider = { "unitTestSecretPass".toCharArray() }
        )
        signerManager.signApk(repackagedApk, signedApk, minSdkVersion = 24)

        val verification = ApkVerifier.Builder(signedApk)
            .setMinCheckedPlatformVersion(24)
            .setMaxCheckedPlatformVersion(35)
            .build()
            .verify()

        assertTrue("APK verification failed: ${verification.errors}", verification.isVerified)
        assertTrue(verification.isVerifiedUsingV2Scheme)
        assertTrue(verification.isVerifiedUsingV3Scheme)
        assertFalse(verification.signerCertificates.isEmpty())
    }

    private fun createMinimalTestApk(target: File) {
        val strings = mutableListOf(
            "name",
            AxmlConstants.ANDROID_NS_URI,
            "manifest",
            "package",
            "com.demo.app",
            "application",
            ".DemoApp"
        )
        val pool = BinaryXmlStringPool(
            strings = strings,
            isUtf8 = true,
            flags = AxmlConstants.STRING_POOL_UTF8_FLAG,
            styleOffsets = IntArray(0),
            stylesRawData = ByteArray(0)
        )
        val resMap = ResourceMapChunk(intArrayOf(AxmlConstants.ATTR_ID_NAME))
        fun attr(ns: Int, name: Int, strIdx: Int) = AxmlAttribute(
            ns, name, strIdx, 8, 0, AxmlConstants.TYPE_STRING, strIdx
        )
        val manifestEl = StartElementChunk(
            1, -1, -1, 2, 20, 20, 0, 0, 0,
            mutableListOf(attr(-1, 3, 4))
        )
        val appEl = StartElementChunk(
            2, -1, -1, 5, 20, 20, 0, 0, 0,
            mutableListOf(attr(1, 0, 6))
        )
        val manifestBytes = BinaryXmlDocument(
            pool, resMap, mutableListOf<AxmlChunk>(pool, resMap, manifestEl, appEl)
        ).serialize()

        ZipOutputStream(FileOutputStream(target)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write(manifestBytes)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("classes.dex"))
            zos.write("dummy-dex-content".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("resources.arsc"))
            zos.write(ByteArray(128) { 0x01 })
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("lib/arm64-v8a/libdemo.so"))
            zos.write(ByteArray(180 * 1024) { 0x7F })
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("stamp-cert-sha256"))
            zos.write("play-stamp".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
            zos.write("Manifest-Version: 1.0\r\n".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("META-INF/CERT.SF"))
            zos.write("Signature-Version: 1.0\r\n".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("META-INF/CERT.RSA"))
            zos.write(byteArrayOf(1, 2, 3, 4))
            zos.closeEntry()
        }
    }

    private fun scanLocalEntryDataOffsets(zipFile: File): Map<String, Long> {
        val bytes = zipFile.readBytes()
        val result = mutableMapOf<String, Long>()

        // End of Central Directory (0x06054b50) 탐색
        var eocdOffset = -1
        for (i in bytes.size - 22 downTo maxOf(0, bytes.size - 65557)) {
            if (bytes[i] == 0x50.toByte() &&
                bytes[i + 1] == 0x4B.toByte() &&
                bytes[i + 2] == 0x05.toByte() &&
                bytes[i + 3] == 0x06.toByte()
            ) {
                eocdOffset = i
                break
            }
        }
        require(eocdOffset >= 0) { "ZIP EOCD를 찾을 수 없습니다." }

        val eocdBuf = ByteBuffer.wrap(bytes, eocdOffset, 22).slice().order(ByteOrder.LITTLE_ENDIAN)
        eocdBuf.position(10)
        val totalEntries = eocdBuf.short.toInt() and 0xFFFF
        eocdBuf.position(16)
        val cdOffset = eocdBuf.int

        var pos = cdOffset
        repeat(totalEntries) {
            val cdBuf = ByteBuffer.wrap(bytes, pos, 46).slice().order(ByteOrder.LITTLE_ENDIAN)
            require(cdBuf.int == 0x02014B50) { "Central Directory 헤더 시그니처 불일치" }
            cdBuf.position(28)
            val nameLen = cdBuf.short.toInt() and 0xFFFF
            val extraLen = cdBuf.short.toInt() and 0xFFFF
            val commentLen = cdBuf.short.toInt() and 0xFFFF
            cdBuf.position(42)
            val localHeaderOffset = cdBuf.int

            val name = String(bytes, pos + 46, nameLen, Charsets.UTF_8)

            // Local File Header에서 실제 nameLen/extraLen을 읽어 데이터 시작 오프셋 계산
            val lfhBuf = ByteBuffer.wrap(bytes, localHeaderOffset, 30).slice().order(ByteOrder.LITTLE_ENDIAN)
            require(lfhBuf.int == 0x04034B50) { "Local File Header 시그니처 불일치" }
            lfhBuf.position(26)
            val lfhNameLen = lfhBuf.short.toInt() and 0xFFFF
            val lfhExtraLen = lfhBuf.short.toInt() and 0xFFFF
            val dataOffset = localHeaderOffset.toLong() + 30L + lfhNameLen + lfhExtraLen
            result[name] = dataOffset

            pos += 46 + nameLen + extraLen + commentLen
        }
        return result
    }
}
