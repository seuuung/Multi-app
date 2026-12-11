package com.multiclone.app.domain.model

data class ReleaseAssetInfo(
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val apiUrl: String,
    val browserDownloadUrl: String,
    val sha256Digest: String? = null
)

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkAsset: ReleaseAssetInfo?
)

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    INSTALLING,
    ERROR
}

data class UpdateUiState(
    val status: UpdateStatus = UpdateStatus.IDLE,
    val currentVersionName: String = "",
    val repoSlug: String = "",
    val hasTokenConfigured: Boolean = false,
    val tokenPreview: String = "",
    val autoCheckOnStartup: Boolean = true,
    val latestRelease: GitHubReleaseInfo? = null,
    val downloadProgress: Float = 0f,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val showUpdateDialog: Boolean = false
)
