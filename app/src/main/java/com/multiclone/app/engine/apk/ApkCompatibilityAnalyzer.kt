package com.multiclone.app.engine.apk

import com.multiclone.app.domain.model.CompatibilityLevel
import com.multiclone.app.domain.model.CompatibilityNote
import com.multiclone.app.domain.model.CompatibilityReport
import com.multiclone.app.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/**
 * APK 내부 구조를 사전 점검하여 리패키징 복제 시 주의해야 할 요소를 분석합니다.
 */
class ApkCompatibilityAnalyzer {

    private val highRestrictionPackages = setOf(
        "com.kakao.talk",
        "com.instagram.android",
        "com.whatsapp",
        "com.facebook.katana",
        "com.facebook.orca",
        "jp.naver.line.android",
        "com.nhn.android.search"
    )

    suspend fun analyze(app: InstalledAppInfo): CompatibilityReport = withContext(Dispatchers.IO) {
        val notes = mutableListOf<CompatibilityNote>()
        var hasGmsOrFirebase = false
        var hasNativeLibs = false

        val allPaths = listOf(app.sourceApkPath) + app.splitApkPaths
        for (path in allPaths) {
            val file = File(path)
            if (!file.exists()) continue
            runCatching {
                ZipFile(file).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val name = entries.nextElement().name
                        if (!hasNativeLibs && name.startsWith("lib/") && name.endsWith(".so")) {
                            hasNativeLibs = true
                        }
                        if (!hasGmsOrFirebase && (
                                name.startsWith("firebase-") ||
                                    name.startsWith("play-services-") ||
                                    name.contains("google-services") ||
                                    name.contains("messaging")
                                )
                        ) {
                            hasGmsOrFirebase = true
                        }
                    }
                }
            }
        }

        val isKnownRestricted = app.packageName in highRestrictionPackages

        if (isKnownRestricted) {
            notes.add(
                CompatibilityNote(
                    title = "강력한 서명·무결성 검증 앱",
                    description = "이 앱은 자체 서명 검증이나 보안 탐지가 적용되어 있어 APK 재서명 시 실행 차단 또는 로그인 오류가 발생할 수 있습니다. 웹 버전을 지원하는 서비스라면 '웹 컨테이너' 탭 사용을 권장합니다.",
                    isWarning = true
                )
            )
        }

        if (app.isSplitApk) {
            notes.add(
                CompatibilityNote(
                    title = "Split APK (${app.splitApkPaths.size + 1}개 분할 패키지)",
                    description = "MultiClone이 base 및 split APK의 패키지명을 동기화해 함께 서명·설치합니다. 단, 일부 분할 모듈이 원본 패키지명을 직접 참조하는 앱은 실행 중 오류가 날 수 있습니다.",
                    isWarning = true
                )
            )
        } else {
            notes.add(
                CompatibilityNote(
                    title = "단일 APK 구조",
                    description = "단일 APK 형태여서 리패키징 호환성이 상대적으로 유리합니다.",
                    isWarning = false
                )
            )
        }

        if (hasGmsOrFirebase) {
            notes.add(
                CompatibilityNote(
                    title = "Google Play Services / Firebase 연동 감지",
                    description = "구글 로그인, FCM 푸시 알림, Google 지도 API 등 서명 SHA-1 및 패키지명에 묶인 기능은 복제본에서 동작하지 않을 수 있습니다.",
                    isWarning = true
                )
            )
        }

        if (hasNativeLibs) {
            notes.add(
                CompatibilityNote(
                    title = "네이티브 라이브러리(.so) 포함",
                    description = "Android 14/15 호환을 위해 .so 파일을 무압축 16KB 정렬로 재패키징합니다. 단, 네이티브 코드 내부에서 서명을 검증하는 앱은 차단될 수 있습니다.",
                    isWarning = false
                )
            )
        }

        val level = when {
            isKnownRestricted -> CompatibilityLevel.LIMITED
            app.isSplitApk || hasGmsOrFirebase -> CompatibilityLevel.CAUTION
            else -> CompatibilityLevel.GOOD
        }

        CompatibilityReport(
            packageName = app.packageName,
            level = level,
            isSplitApk = app.isSplitApk,
            splitCount = app.splitApkPaths.size,
            hasGmsOrFirebaseHint = hasGmsOrFirebase,
            hasNativeLibraries = hasNativeLibs,
            notes = notes
        )
    }
}
