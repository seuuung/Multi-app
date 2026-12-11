package com.multiclone.app.engine.update

import android.content.Context
import com.multiclone.app.BuildConfig
import com.multiclone.app.domain.model.GitHubReleaseInfo
import com.multiclone.app.engine.apk.SplitApkInstaller
import java.io.File

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult
    data class UpToDate(val latestVersionName: String) : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

/**
 * GitHub 릴리스 확인, APK 다운로드, 자기 자신 업데이트 설치를 조율합니다.
 */
class AppUpdateManager(
    private val context: Context,
    val configStore: UpdateConfigStore,
    private val releaseClient: GitHubReleaseClient = GitHubReleaseClient(),
    private val installer: SplitApkInstaller
) {

    suspend fun checkForUpdate(): UpdateCheckResult {
        val repoSlug = configStore.getRepoSlug()
        val token = configStore.getDecryptedToken()
        val cached = configStore.getCachedRelease(repoSlug)
        return try {
            val result = releaseClient.fetchLatestReleaseWithCache(
                repoSlug = repoSlug,
                token = token,
                cachedEtag = cached?.first,
                cachedJson = cached?.second
            )
            if (!result.fromCache304 && !result.etag.isNullOrBlank() && !result.rawJson.isNullOrBlank()) {
                configStore.saveCachedRelease(repoSlug, result.etag, result.rawJson)
            }
            val release = result.release
            if (ReleaseVersionComparator.isNewer(release.versionName, BuildConfig.VERSION_NAME)) {
                UpdateCheckResult.UpdateAvailable(release)
            } else {
                UpdateCheckResult.UpToDate(release.versionName)
            }
        } catch (e: Throwable) {
            UpdateCheckResult.Failed(e.message ?: "업데이트 확인 중 오류가 발생했습니다.")
        }
    }

    suspend fun downloadAndInstallUpdate(
        release: GitHubReleaseInfo,
        onProgress: (Float) -> Unit
    ) {
        val apkAsset = release.apkAsset
            ?: throw GitHubUpdateException("이 릴리스(${release.tagName})에 첨부된 APK 파일이 없습니다.")

        if (!installer.canRequestPackageInstalls()) {
            throw GitHubUpdateException("'알 수 없는 앱 설치' 권한이 허용되어 있지 않습니다.")
        }

        val updatesDir = File(context.cacheDir, "self_updates").apply { mkdirs() }
        // 이전 임시 업데이트 APK 정리
        updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

        val safeName = sanitizeApkFileName(
            rawName = apkAsset.name,
            fallback = "MultiClone-${release.versionName}.apk"
        )
        val targetApk = File(updatesDir, safeName)
        require(targetApk.canonicalFile.parentFile == updatesDir.canonicalFile) {
            "유효하지 않은 업데이트 파일 경로입니다."
        }
        val token = configStore.getDecryptedToken()
        releaseClient.downloadReleaseApk(
            asset = apkAsset,
            token = token,
            destinationFile = targetApk,
            onProgress = onProgress
        )

        installer.installApks(
            apkFiles = listOf(targetApk),
            targetPackageName = context.packageName
        )
    }

    fun clearDownloadedUpdates(): Long {
        val dir = File(context.cacheDir, "self_updates")
        if (!dir.exists()) return 0L
        val reclaimed = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        dir.deleteRecursively()
        return reclaimed
    }

    companion object {
        fun sanitizeApkFileName(rawName: String, fallback: String): String {
            val base = rawName.replace('\\', '/').substringAfterLast('/').trim()
            val cleaned = base.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace("..", "_")
                .trim('.')
            return if (cleaned.isBlank() || !cleaned.endsWith(".apk", ignoreCase = true)) {
                fallback.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            } else {
                cleaned
            }
        }
    }
}
