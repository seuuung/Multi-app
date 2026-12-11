package com.multiclone.app.domain.model

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val sourceApkPath: String,
    val splitApkPaths: List<String>,
    val isSystemApp: Boolean,
    val totalApkSizeBytes: Long
) {
    val isSplitApk: Boolean
        get() = splitApkPaths.isNotEmpty()
}
