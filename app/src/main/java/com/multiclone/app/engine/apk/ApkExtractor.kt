package com.multiclone.app.engine.apk

import com.multiclone.app.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ExtractedApkBundle(
    val workDir: File,
    val baseApk: File,
    val splitApks: List<File>
)

class ApkExtractor {

    suspend fun extract(app: InstalledAppInfo, workDir: File): ExtractedApkBundle =
        withContext(Dispatchers.IO) {
            val extractedDir = File(workDir, "extracted").apply { mkdirs() }

            val sourceBase = File(app.sourceApkPath)
            require(sourceBase.exists() && sourceBase.canRead()) {
                "원본 APK 파일을 읽을 수 없습니다: ${app.sourceApkPath}"
            }
            val copiedBase = File(extractedDir, "base.apk")
            sourceBase.copyTo(copiedBase, overwrite = true)

            val copiedSplits = app.splitApkPaths.mapIndexed { idx, path ->
                val splitSrc = File(path)
                require(splitSrc.exists() && splitSrc.canRead()) {
                    "Split APK 파일을 읽을 수 없습니다: $path"
                }
                val safeName = splitSrc.name.ifBlank { "split_$idx.apk" }
                val dest = File(extractedDir, safeName)
                splitSrc.copyTo(dest, overwrite = true)
                dest
            }

            ExtractedApkBundle(
                workDir = workDir,
                baseApk = copiedBase,
                splitApks = copiedSplits
            )
        }
}
