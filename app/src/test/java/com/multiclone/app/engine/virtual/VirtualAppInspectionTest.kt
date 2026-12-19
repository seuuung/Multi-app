package com.multiclone.app.engine.virtual

import com.multiclone.app.domain.model.InstalledAppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class VirtualAppInspectionTest {
    @get:Rule val folder = TemporaryFolder()

    private fun archive(vararg names: String): String {
        val file = folder.newFile()
        ZipOutputStream(file.outputStream()).use { out ->
            for (name in names) {
                out.putNextEntry(ZipEntry(name))
                out.closeEntry()
            }
        }
        return file.path
    }

    private fun app(base: String, vararg splits: String) =
        InstalledAppInfo("org.example.choice", "선택한 앱", "1", 1, base, splits.toList(), false, 0)

    @Test
    fun inspectsSelectedPackageIncludingFeatureAndAbiSplits() {
        val selected = app(
            archive("AndroidManifest.xml", "classes.dex", "assets/classes.dex"),
            archive("AndroidManifest.xml", "classes2.dex", "lib/arm64-v8a/libone.so"),
            archive("AndroidManifest.xml", "lib/x86_64/libone.so")
        )
        val result = VirtualAppInspection.inspect(selected, "org.example.choice.Home") as VirtualAppInspection.Details
        assertEquals(selected, result.app)
        assertEquals("org.example.choice.Home", result.entryPoint)
        assertEquals(2, result.dexCount)
        assertEquals(setOf("arm64-v8a", "x86_64"), result.nativeAbis)
    }

    @Test
    fun missingSplitDoesNotProducePartialResult() {
        val selected = app(archive("AndroidManifest.xml"), folder.root.resolve("missing.apk").path)
        assertTrue(VirtualAppInspection.inspect(selected, null) is VirtualAppInspection.Unavailable)
    }

    @Test
    fun rejectsArchiveWithoutManifest() {
        assertTrue(VirtualAppInspection.inspect(app(archive("classes.dex")), null) is VirtualAppInspection.Unavailable)
    }
}
