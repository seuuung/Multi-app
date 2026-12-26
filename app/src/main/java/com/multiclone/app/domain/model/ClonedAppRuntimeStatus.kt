package com.multiclone.app.domain.model

data class ClonedAppRuntimeStatus(
    val isCloneInstalled: Boolean,
    val isSourceInstalled: Boolean,
    val installedCloneVersionName: String? = null,
    val installedCloneVersionCode: Long? = null,
    val sourceVersionName: String? = null,
    val sourceVersionCode: Long? = null,
    val hasSourceUpdate: Boolean = false
) {
    val isSameVersion: Boolean
        get() = isCloneInstalled && isSourceInstalled && sourceVersionCode != null &&
            sourceVersionCode == installedCloneVersionCode

    val isDowngrade: Boolean
        get() = sourceVersionCode != null && installedCloneVersionCode != null &&
            sourceVersionCode < installedCloneVersionCode

    companion object {
        fun resolve(
            cloneApp: InstalledAppInfo?,
            sourceApp: InstalledAppInfo?
        ): ClonedAppRuntimeStatus {
            val cloneInstalled = cloneApp != null
            val sourceInstalled = sourceApp != null
            val hasUpdate = cloneApp != null &&
                sourceApp != null &&
                sourceApp.versionCode > cloneApp.versionCode

            return ClonedAppRuntimeStatus(
                isCloneInstalled = cloneInstalled,
                isSourceInstalled = sourceInstalled,
                installedCloneVersionName = cloneApp?.versionName,
                installedCloneVersionCode = cloneApp?.versionCode,
                sourceVersionName = sourceApp?.versionName,
                sourceVersionCode = sourceApp?.versionCode,
                hasSourceUpdate = hasUpdate
            )
        }
    }
}
