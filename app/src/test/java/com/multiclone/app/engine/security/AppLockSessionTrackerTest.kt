package com.multiclone.app.engine.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockSessionTrackerTest {

    @Test
    fun lockDisabled_neverRequiresAuthentication() {
        val tracker = AppLockSessionTracker()
        assertFalse(tracker.isAuthenticationRequired(lockEnabled = false))
        tracker.onActivityStarted()
        tracker.onActivityStopped(isChangingConfigurations = false)
        assertFalse(tracker.isAuthenticationRequired(lockEnabled = false))
    }

    @Test
    fun lockEnabled_relocksOnlyWhenAllActivitiesLeaveForeground() {
        val tracker = AppLockSessionTracker()
        assertTrue(tracker.isAuthenticationRequired(lockEnabled = true))

        tracker.onActivityStarted() // MainActivity
        tracker.markUnlocked()
        assertFalse(tracker.isAuthenticationRequired(lockEnabled = true))

        // MainActivity -> WebProfileActivity 내부 전환 시 잠금 유지
        tracker.onActivityStarted() // WebProfileActivity
        tracker.onActivityStopped(isChangingConfigurations = false) // MainActivity stopped
        assertFalse(tracker.isAuthenticationRequired(lockEnabled = true))

        // 화면 회전(config change) 시에도 재잠금되지 않음
        tracker.onActivityStopped(isChangingConfigurations = true)
        assertFalse(tracker.isAuthenticationRequired(lockEnabled = true))

        // 앱이 완전히 백그라운드로 내려가면 재잠금
        tracker.onActivityStarted()
        tracker.onActivityStopped(isChangingConfigurations = false)
        assertTrue(tracker.isAuthenticationRequired(lockEnabled = true))
    }
}
