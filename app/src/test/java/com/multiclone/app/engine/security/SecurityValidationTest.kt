package com.multiclone.app.engine.security

import com.multiclone.app.engine.update.AppUpdateManager
import com.multiclone.app.ui.screens.webcontainer.WebProfileActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityValidationTest {

    @Test
    fun sanitizeApkFileName_blocksPathTraversalPayloads() {
        assertEquals(
            "evil.apk",
            AppUpdateManager.sanitizeApkFileName("../../evil.apk", "fallback.apk")
        )
        assertEquals(
            "evil.apk",
            AppUpdateManager.sanitizeApkFileName("..\\..\\evil.apk", "fallback.apk")
        )
        assertEquals(
            "fallback.apk",
            AppUpdateManager.sanitizeApkFileName("../not_an_apk.sh", "fallback.apk")
        )
        assertEquals(
            "MultiClone-v1.0.2-release.apk",
            AppUpdateManager.sanitizeApkFileName("MultiClone-v1.0.2-release.apk", "fallback.apk")
        )
    }

    @Test
    fun isAllowedWebUrl_permitsOnlyHttpAndHttpsSchemes() {
        assertTrue(WebProfileActivity.isAllowedWebUrl("https://www.instagram.com/"))
        assertTrue(WebProfileActivity.isAllowedWebUrl("http://example.com"))
        assertFalse(WebProfileActivity.isAllowedWebUrl("javascript:alert(1)"))
        assertFalse(WebProfileActivity.isAllowedWebUrl("file:///data/data/com.multiclone.app/databases/multiclone.db"))
        assertFalse(WebProfileActivity.isAllowedWebUrl("content://com.example.provider/secret"))
        assertFalse(WebProfileActivity.isAllowedWebUrl("intent://scan/#Intent;end"))
        assertFalse(WebProfileActivity.isAllowedWebUrl(""))
    }
}
