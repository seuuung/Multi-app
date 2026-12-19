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
        val hasPrivateProviders: Boolean,
        val components: Components = Components()
    ) : VirtualAppInspection {
        val gemini get() = app.packageName == "com.google.android.apps.bard"
        val warnings: List<String> get() = buildList {
            if (gemini) add("Gemini는 Google 앱에서 실행돼요. 이 공간에서 Google 앱과 계정은 분리되지 않아 바로 닫히거나 원본 계정이 열릴 수 있어요.")
            else if (components.google) add("Google 서비스 연동이 감지됐어요. 계정 로그인과 알림이 제한될 수 있어요.")
            if (hasPrivateProviders) add("원본 전용 데이터 제공자가 있어요. 해당 기능이 필요하면 시작 중 종료될 수 있어요.")
            if (components.multiProcess) add("여러 프로세스를 사용하는 앱이에요. 백그라운드 작업이 제한될 수 있어요.")
            if (components.supportedAbis.isNotEmpty() && nativeAbis.isNotEmpty() &&
                nativeAbis.none { it in components.supportedAbis }) add("기기에 맞는 네이티브 라이브러리가 감지되지 않았어요.")
        }
    }

    data class Components(
        val application: String? = null,
        val activities: Int = 0,
        val aliases: Int = 0,
        val services: Int = 0,
        val receivers: Int = 0,
        val providers: Int = 0,
        val multiProcess: Boolean = false,
        val google: Boolean = false,
        val supportedAbis: List<String> = emptyList()
    )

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
