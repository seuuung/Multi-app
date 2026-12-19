package com.multiclone.app.engine.apk

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.multiclone.app.domain.model.CloneConfig
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import com.multiclone.app.domain.model.InstalledAppInfo
import com.multiclone.app.domain.model.VirtualSpace
import com.multiclone.app.engine.axml.ManifestPatchRequest
import com.multiclone.app.engine.axml.SpaceSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * APK 추출 -> Binary Manifest 패치 -> 정렬 재패키징 -> v2/v3 서명 -> 시스템 설치 요청까지
 * 전체 복제 파이프라인을 실행하고 단계별 진행 상태를 방출합니다.
 */
class ApkClonerEngine(
    private val context: Context,
    private val extractor: ApkExtractor = ApkExtractor(),
    private val repackager: ApkRepackager = ApkRepackager(),
    private val signerManager: ApkSignerManager = ApkSignerManager(context),
    private val installer: SplitApkInstaller = SplitApkInstaller(context)
) {

    fun cloneAndInstall(
        app: InstalledAppInfo,
        config: CloneConfig
    ): Flow<CloneProgress> = flow {
        val validationError = config.validate()
        if (validationError != null) {
            emit(
                CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = validationError,
                    errorDetail = validationError
                )
            )
            return@flow
        }

        if (!installer.canRequestPackageInstalls()) {
            emit(
                CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = "'알 수 없는 앱 설치' 권한이 허용되어 있지 않습니다.",
                    errorDetail = "설정 탭 또는 설치 권한 요청 버튼에서 MultiClone의 앱 설치 권한을 허용해 주세요."
                )
            )
            return@flow
        }

        val workDir = File(context.cacheDir, "clone_work/${UUID.randomUUID()}").apply { mkdirs() }
        try {
            emit(CloneProgress(CloneStage.EXTRACTING, 0.12f,
                if (config.virtual) "가상 공간 실행 패키지 준비 중..." else "원본 APK 파일 추출 중..."))
            val source = if (config.virtual) resolveSpaceSource(app, config.targetPackageName) else null
            val bundle = if (config.virtual) {
                val template = File(workDir, "base.apk")
                context.assets.open("space.bin").use { input ->
                    template.outputStream().use { input.copyTo(it) }
                }
                ExtractedApkBundle(workDir, template, emptyList())
            } else extractor.extract(app, workDir)

            val allExtracted = listOf(bundle.baseApk) + bundle.splitApks
            val cloneSuffix = deriveSuffix(config.sourcePackageName, config.targetPackageName, config.cloneIndex)
            // 사용자가 원본 앱 이름을 그대로 유지한 경우 null을 넘겨 원본 다국어 리소스 라벨을 보존합니다.
            val customLabel = config.targetAppName.trim().takeIf { it != app.appName.trim() }

            val basePatchRequest = ManifestPatchRequest(
                sourcePackageName = if (config.virtual) VirtualSpace.TEMPLATE else config.sourcePackageName,
                targetPackageName = config.targetPackageName,
                cloneSuffix = cloneSuffix,
                customAppLabel = if (config.virtual) config.targetAppName.trim() else customLabel,
                spaceSource = source
            )
            val splitPatchRequest = ManifestPatchRequest(
                sourcePackageName = config.sourcePackageName,
                targetPackageName = config.targetPackageName,
                cloneSuffix = cloneSuffix,
                customAppLabel = null
            )

            val repackagedDir = File(workDir, "repackaged").apply { mkdirs() }
            val signedDir = File(workDir, "signed").apply { mkdirs() }
            val signedApks = mutableListOf<File>()

            allExtracted.forEachIndexed { idx, apkFile ->
                val isBase = idx == 0
                val stepBase = 0.20f + (idx.toFloat() / allExtracted.size) * 0.55f

                emit(
                    CloneProgress(
                        stage = CloneStage.PATCHING_MANIFEST,
                        progressFraction = stepBase,
                        message = "매니페스트 패치 및 정렬 중 (${idx + 1}/${allExtracted.size}): ${apkFile.name}"
                    )
                )

                val repackagedApk = File(repackagedDir, apkFile.name)
                repackager.repackage(
                    inputApk = apkFile,
                    outputApk = repackagedApk,
                    patchRequest = if (isBase) basePatchRequest else splitPatchRequest
                )

                emit(
                    CloneProgress(
                        stage = CloneStage.SIGNING,
                        progressFraction = stepBase + (0.28f / allExtracted.size),
                        message = "APK v2/v3 서명 중 (${idx + 1}/${allExtracted.size}): ${apkFile.name}"
                    )
                )

                val signedApk = File(signedDir, apkFile.name)
                signerManager.signApk(repackagedApk, signedApk)
                signedApks.add(signedApk)
            }

            emit(
                CloneProgress(
                    stage = CloneStage.INSTALLING,
                    progressFraction = 0.90f,
                    message = "Android 시스템 설치 세션 전송 중..."
                )
            )
            installer.installApks(signedApks, config.targetPackageName)

            emit(
                CloneProgress(
                    stage = CloneStage.INSTALLING,
                    progressFraction = 0.95f,
                    message = "시스템 설치 확인 창에서 설치를 완료해 주세요."
                )
            )
        } catch (e: Throwable) {
            emit(
                CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = "복제 처리 중 오류가 발생했습니다.",
                    errorDetail = e.message ?: e.javaClass.simpleName
                )
            )
        } finally {
            // 설치 세션 스트리밍이 끝난 임시 작업 디렉터리는 즉시 정리
            runCatching { workDir.deleteRecursively() }
        }
    }.flowOn(Dispatchers.IO)

    @Suppress("DEPRECATION")
    private fun resolveSpaceSource(app: InstalledAppInfo, target: String): SpaceSource {
        require(Build.VERSION.SDK_INT >= 30) { "가상 공간에는 Android 11 이상이 필요합니다." }
        val pm = context.packageManager
        val info = pm.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES or
            PackageManager.GET_ACTIVITIES or PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or PackageManager.GET_META_DATA)
        require(info.applicationInfo?.sourceDir == app.sourceApkPath && info.longVersionCode == app.versionCode) {
            "원본 앱이 변경됐어요. 다시 선택해 주세요."
        }
        require(pm.getLaunchIntentForPackage(app.packageName) != null) { "시작 화면이 없는 앱입니다." }
        val signer = requireNotNull(info.signingInfo?.apkContentsSigners?.singleOrNull()) {
            "단일 서명 인증서를 확인할 수 없는 앱입니다."
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(signer.toByteArray())
        val fingerprint = "sha256:" + digest.joinToString("") { "%02x".format(it) }
        val installed = try {
            pm.getApplicationInfo(target, PackageManager.GET_META_DATA)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
        if (installed != null) {
            require(installed.metaData?.getString("source") == app.packageName &&
                installed.metaData?.getString("certificate") == fingerprint) {
                "기존 공간의 원본 앱 또는 서명이 달라 업데이트할 수 없어요."
            }
        }
        fun eligible(component: android.content.pm.ComponentInfo) =
            component.enabled && !component.exported && component.processName == info.applicationInfo?.processName &&
                !component.name.startsWith("${VirtualSpace.TEMPLATE}.") && component.metaData == null
        return SpaceSource(
            packageName = app.packageName,
            certificate = fingerprint,
            usesInternet = info.requestedPermissions.orEmpty().contains(android.Manifest.permission.INTERNET),
            activities = info.activities.orEmpty()
                .filter { it.enabled && it.targetActivity == null && it.permission == null }
                .map { it.name }
                .filterNot { it.startsWith("${VirtualSpace.TEMPLATE}.") }
                .distinct(),
            services = info.services.orEmpty().filter {
                eligible(it) && it.permission == null && it.flags and android.content.pm.ServiceInfo.FLAG_ISOLATED_PROCESS == 0
            }.map { it.name },
            receivers = info.receivers.orEmpty().filter { eligible(it) && it.permission == null }.map { it.name },
            providers = info.providers.orEmpty().filter {
                eligible(it) && it.readPermission == null && it.writePermission == null &&
                    !it.grantUriPermissions && it.pathPermissions.isNullOrEmpty() &&
                    it.authority?.startsWith("${app.packageName}.") == true && ';' !in it.authority
            }.associate { it.name to it.authority }
        )
    }

    /**
     * 이미 복제 설치된 앱의 현재 APK를 추출해 앱 표시 이름(android:label)만 변경한 뒤
     * 동일한 패키지명 및 동일한 로컬 서명 키로 덮어쓰기 업데이트 설치합니다(기존 데이터 유지).
     */
    fun renameInstalledClone(
        installedCloneApp: InstalledAppInfo,
        newAppName: String
    ): Flow<CloneProgress> = flow {
        val trimmedName = newAppName.trim()
        if (trimmedName.isEmpty()) {
            emit(
                CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = "새 앱 이름을 입력해 주세요.",
                    errorDetail = "앱 이름은 비워둘 수 없습니다."
                )
            )
            return@flow
        }

        if (!installer.canRequestPackageInstalls()) {
            emit(
                CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = "'알 수 없는 앱 설치' 권한이 허용되어 있지 않습니다.",
                    errorDetail = "설정에서 MultiClone의 앱 설치 권한을 허용해 주세요."
                )
            )
            return@flow
        }

        val workDir = File(context.cacheDir, "clone_work/${UUID.randomUUID()}").apply { mkdirs() }
        try {
            emit(CloneProgress(CloneStage.EXTRACTING, 0.15f, "설치된 복제 앱 APK 추출 중..."))
            val bundle = extractor.extract(installedCloneApp, workDir)
            val allExtracted = listOf(bundle.baseApk) + bundle.splitApks

            val repackagedDir = File(workDir, "repackaged").apply { mkdirs() }
            val signedDir = File(workDir, "signed").apply { mkdirs() }
            val signedApks = mutableListOf<File>()

            allExtracted.forEachIndexed { idx, apkFile ->
                val isBase = idx == 0
                val stepBase = 0.25f + (idx.toFloat() / allExtracted.size) * 0.50f

                emit(
                    CloneProgress(
                        stage = CloneStage.PATCHING_MANIFEST,
                        progressFraction = stepBase,
                        message = if (isBase) "앱 이름 변경 및 정렬 중..." else "Split APK 정렬 중 (${idx + 1}/${allExtracted.size})"
                    )
                )
                val repackagedApk = File(repackagedDir, apkFile.name)
                repackager.repackageLabelOnly(
                    inputApk = apkFile,
                    outputApk = repackagedApk,
                    newAppLabel = if (isBase) trimmedName else null
                )

                emit(
                    CloneProgress(
                        stage = CloneStage.SIGNING,
                        progressFraction = stepBase + (0.25f / allExtracted.size),
                        message = "동일 로컬 키로 v2/v3 서명 중 (${idx + 1}/${allExtracted.size})"
                    )
                )
                val signedApk = File(signedDir, apkFile.name)
                signerManager.signApk(repackagedApk, signedApk)
                signedApks.add(signedApk)
            }

            emit(
                CloneProgress(
                    stage = CloneStage.INSTALLING,
                    progressFraction = 0.90f,
                    message = "덮어쓰기 업데이트 세션 전송 중..."
                )
            )
            installer.installApks(signedApks, installedCloneApp.packageName)

            emit(
                CloneProgress(
                    stage = CloneStage.INSTALLING,
                    progressFraction = 0.95f,
                    message = "시스템 업데이트 확인 창에서 설치를 완료해 주세요."
                )
            )
        } catch (e: Throwable) {
            emit(
                CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = "앱 이름 변경 처리 중 오류가 발생했습니다.",
                    errorDetail = e.message ?: e.javaClass.simpleName
                )
            )
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * 원본 앱의 최신 APK를 기존 복제 패키지명·사용자 지정 이름·동일 로컬 서명 키로 다시 패치해
     * 기존 복제 앱의 데이터를 유지한 채 최신 버전으로 덮어쓰기 업데이트합니다.
     */
    fun updateCloneFromLatestSource(
        latestSourceApp: InstalledAppInfo,
        installedCloneApp: InstalledAppInfo,
        targetAppName: String,
        cloneIndex: Int
    ): Flow<CloneProgress> {
        val virtual = VirtualSpace.isInstance(installedCloneApp.packageName)
        if (!virtual && latestSourceApp.versionCode < installedCloneApp.versionCode) {
            return flow {
                emit(
                    CloneProgress(
                        stage = CloneStage.FAILED,
                        progressFraction = 0f,
                        message = "원본 앱 버전이 현재 복제 앱보다 낮아 업데이트할 수 없습니다.",
                        errorDetail = "원본(code ${latestSourceApp.versionCode}) < 복제본(code ${installedCloneApp.versionCode})"
                    )
                )
            }
        }
        val config = CloneConfig(
            sourcePackageName = latestSourceApp.packageName,
            targetPackageName = installedCloneApp.packageName,
            targetAppName = targetAppName.ifBlank { latestSourceApp.appName },
            cloneIndex = cloneIndex,
            virtual = virtual
        )
        return cloneAndInstall(latestSourceApp, config)
    }

    fun clearAllWorkCache(): Long {
        val root = File(context.cacheDir, "clone_work")
        if (!root.exists()) return 0L
        val reclaimed = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        root.deleteRecursively()
        return reclaimed
    }

    private fun deriveSuffix(sourcePkg: String, targetPkg: String, cloneIndex: Int): String {
        val raw = if (targetPkg.startsWith("$sourcePkg.")) {
            targetPkg.removePrefix("$sourcePkg.")
        } else {
            "mc$cloneIndex"
        }
        return raw.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "mc$cloneIndex" }
    }
}
