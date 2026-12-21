package com.multiclone.app.engine.apk

import com.multiclone.app.domain.model.CompatibilityLevel
import com.multiclone.app.domain.model.CompatibilityNote
import com.multiclone.app.domain.model.CompatibilityReport
import com.multiclone.app.domain.model.InstalledAppInfo
import com.multiclone.app.engine.axml.ManifestInspectionResult
import com.multiclone.app.engine.axml.ManifestPatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/**
 * APK 내부 구조와 Binary AndroidManifest.xml을 사전 점검하여 리패키징 복제 시
 * 자동 보정되는 항목과 OS·서명 검증 한계를 사실대로 분석합니다.
 */
class ApkCompatibilityAnalyzer(
    private val manifestPatcher: ManifestPatcher = ManifestPatcher()
) {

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
        var baseManifestInfo: ManifestInspectionResult? = null

        val allPaths = listOf(app.sourceApkPath) + app.splitApkPaths
        allPaths.forEachIndexed { idx, path ->
            val file = File(path)
            if (!file.exists()) return@forEachIndexed
            runCatching {
                ZipFile(file).use { zip ->
                    if (idx == 0) {
                        zip.getEntry("AndroidManifest.xml")?.let { manifestEntry ->
                            val rawBytes = zip.getInputStream(manifestEntry).use { it.readBytes() }
                            baseManifestInfo = runCatching {
                                manifestPatcher.inspectManifest(rawBytes)
                            }.getOrNull()
                        }
                    }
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

        if (baseManifestInfo?.usesGoogleServicesMeta == true) {
            hasGmsOrFirebase = true
        }

        val isGoogleFirstParty = app.packageName.startsWith("com.google.android.")
        val isKnownRestricted = app.packageName in highRestrictionPackages

        if (isGoogleFirstParty) {
            notes.add(
                CompatibilityNote(
                    title = "Google 공식 앱 (GMS 서명 검증 제한)",
                    description = "Google 공식 앱은 Google Play Services가 원본 패키지명과 공식 서명 인증서를 검증합니다. 리패키징 설치가 되더라도 Google 계정 로그인·Gemini 연동·알림은 OS 및 서버 측에서 거부될 수 있습니다.",
                    isWarning = true
                )
            )
        } else if (isKnownRestricted) {
            notes.add(
                CompatibilityNote(
                    title = "강력한 서명·무결성 검증 앱",
                    description = "이 앱은 자체 서명 검증이나 보안 탐지가 적용되어 있어 APK 재서명 시 실행 차단 또는 로그인 오류가 발생할 수 있습니다. 웹 버전을 지원하는 서비스라면 '웹 컨테이너' 탭 사용을 권장합니다.",
                    isWarning = true
                )
            )
        }

        if (baseManifestInfo?.hasSharedUserId == true) {
            notes.add(
                CompatibilityNote(
                    title = "sharedUserId 자동 제거 대상",
                    description = "원본 매니페스트의 sharedUserId 속성이 감지되었습니다. 재서명 설치 충돌을 피하기 위해 복제 시 자동으로 제거합니다.",
                    isWarning = false
                )
            )
        }

        val refProviders = baseManifestInfo?.referenceAuthorityProviderCount ?: 0
        if (refProviders > 0) {
            notes.add(
                CompatibilityNote(
                    title = "리소스 참조 Provider ${refProviders}건 자동 분리",
                    description = "문자열 리소스(@string)로 선언된 ContentProvider 권한을 고유 문자열로 치환해 설치 충돌을 방지합니다.",
                    isWarning = false
                )
            )
        }

        if (app.isSplitApk) {
            notes.add(
                CompatibilityNote(
                    title = "Split APK (${app.splitApkPaths.size + 1}개 분할 패키지)",
                    description = "Base 및 Split APK의 패키지명과 커스텀 권한을 함께 동기화해 스트리밍 정렬·서명합니다. 단, 코드 내부에서 원본 패키지명을 직접 참조하는 일부 모듈은 제한될 수 있습니다.",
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

        if (hasGmsOrFirebase && !isGoogleFirstParty) {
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
                    title = "네이티브 라이브러리(.so) 16KB 정렬 적용",
                    description = "Android 14/15 호환을 위해 .so 파일을 2-Pass 스트리밍 무압축 16KB 정렬로 재패키징합니다. 단, 네이티브 코드 내부에서 서명을 검증하는 앱은 차단될 수 있습니다.",
                    isWarning = false
                )
            )
        }

        val level = when {
            isGoogleFirstParty || isKnownRestricted -> CompatibilityLevel.LIMITED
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
