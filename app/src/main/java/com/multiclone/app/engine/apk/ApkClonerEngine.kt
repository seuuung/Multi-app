package com.multiclone.app.engine.apk

import android.content.Context
import com.multiclone.app.domain.model.CloneConfig
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import com.multiclone.app.domain.model.InstalledAppInfo
import com.multiclone.app.engine.axml.ManifestPatchRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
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
            emit(CloneProgress(CloneStage.EXTRACTING, 0.12f, "원본 APK 파일 추출 중..."))
            val bundle = extractor.extract(app, workDir)

            val allExtracted = listOf(bundle.baseApk) + bundle.splitApks
            val cloneSuffix = deriveSuffix(config.sourcePackageName, config.targetPackageName, config.cloneIndex)
            // 사용자가 원본 앱 이름을 그대로 유지한 경우 null을 넘겨 원본 다국어 리소스 라벨을 보존합니다.
            val customLabel = config.targetAppName.trim().takeIf { it != app.appName.trim() }

            val basePatchRequest = ManifestPatchRequest(
                sourcePackageName = config.sourcePackageName,
                targetPackageName = config.targetPackageName,
                cloneSuffix = cloneSuffix,
                customAppLabel = customLabel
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
