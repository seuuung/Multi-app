package com.multiclone.app.engine.virtual

import com.multiclone.app.domain.model.InstalledAppInfo
import java.io.IOException
import java.util.zip.ZipFile

/** 설치된 APK의 구조만 조사하며 사용자 앱의 코드를 로드하지 않는다. */
sealed interface VirtualAppInspection {
    data class Details(
        val app: InstalledAppInfo,
        val entryPoint: String?,
        val dexCount: Int,
        val nativeAbis: Set<String>,
        val hasPrivateProviders: Boolean
    ) : VirtualAppInspection

    data class Unavailable(val message: String) : VirtualAppInspection

    companion object {
        private val dex = Regex("classes[0-9]*[.]dex")
        private val library = Regex("lib/([^/]+)/[^/]+[.]so")

        fun inspect(app: InstalledAppInfo, entryPoint: String?, hasPrivateProviders: Boolean = false): VirtualAppInspection {
            var dexCount = 0
            val abis = sortedSetOf<String>()
            try {
                for (path in listOf(app.sourceApkPath) + app.splitApkPaths) {
                    ZipFile(path).use { zip ->
                        if (zip.getEntry("AndroidManifest.xml") == null) {
                            return Unavailable("앱 구성 파일을 찾지 못했어요. 목록을 새로고침해 주세요.")
                        }
                        for (entry in zip.entries()) {
                            if (dex.matches(entry.name)) dexCount++
                            library.matchEntire(entry.name)?.let { abis.add(it.groupValues[1]) }
                        }
                    }
                }
            } catch (_: IOException) {
                return Unavailable("APK 일부를 읽을 수 없어요. 목록을 새로고침해 주세요.")
            }
            return Details(app, entryPoint, dexCount, abis, hasPrivateProviders)
        }
    }
}
