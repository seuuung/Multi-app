package com.multiclone.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClonedAppRuntimeStatusTest {

    private fun app(pkg: String, versionName: String, versionCode: Long) = InstalledAppInfo(
        packageName = pkg,
        appName = "Sample",
        versionName = versionName,
        versionCode = versionCode,
        sourceApkPath = "/data/app/$pkg/base.apk",
        splitApkPaths = emptyList(),
        isSystemApp = false,
        totalApkSizeBytes = 1024L
    )

    @Test
    fun detectsUpdateWhenSourceVersionCodeIsHigher() {
        val status = ClonedAppRuntimeStatus.resolve(
            cloneApp = app("com.sample.mc1", "1.0.0", 100),
            sourceApp = app("com.sample", "1.1.0", 110)
        )
        assertTrue(status.isCloneInstalled)
        assertTrue(status.isSourceInstalled)
        assertTrue(status.hasSourceUpdate)
    }

    @Test
    fun reportsNoUpdateWhenVersionsMatchOrSourceMissing() {
        val same = ClonedAppRuntimeStatus.resolve(
            cloneApp = app("com.sample.mc1", "1.1.0", 110),
            sourceApp = app("com.sample", "1.1.0", 110)
        )
        assertFalse(same.hasSourceUpdate)

        val missingSource = ClonedAppRuntimeStatus.resolve(
            cloneApp = app("com.sample.mc1", "1.1.0", 110),
            sourceApp = null
        )
        assertTrue(missingSource.isCloneInstalled)
        assertFalse(missingSource.isSourceInstalled)
        assertFalse(missingSource.hasSourceUpdate)
    }
}
