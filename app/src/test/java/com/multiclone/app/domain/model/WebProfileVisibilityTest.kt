package com.multiclone.app.domain.model

import com.multiclone.app.engine.security.AppLockSessionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebProfileVisibilityTest {

    @Test
    fun partitionsVisibleAndHiddenProfilesAccurately() {
        val all = listOf(
            WebProfile(id = 1L, profileKey = "k1", displayName = "일반 인스타", url = "https://instagram.com", isHidden = false),
            WebProfile(id = 2L, profileKey = "k2", displayName = "비밀 프로필", url = "https://example.com", isHidden = true),
            WebProfile(id = 3L, profileKey = "k3", displayName = "업무 노션", url = "https://notion.so", isHidden = false),
            WebProfile(id = 4L, profileKey = "k4", displayName = "비밀 X", url = "https://x.com", isHidden = true)
        )

        val visible = all.filterNot { it.isHidden }
        val hidden = all.filter { it.isHidden }

        assertEquals(2, visible.size)
        assertEquals(2, hidden.size)
        assertTrue(visible.none { it.isHidden })
        assertTrue(hidden.all { it.isHidden })
    }

    @Test
    fun hiddenVaultTrackerRelocksOnManualLockAndBackgroundTransition() {
        val vaultTracker = AppLockSessionTracker()

        // 초기 상태는 잠김
        assertTrue(vaultTracker.isAuthenticationRequired(lockEnabled = true))

        // 인증 후 열림, 내부 Activity 전환(MainActivity -> 숨김 WebProfileActivity) 동안 유지
        vaultTracker.onActivityStarted() // MainActivity
        vaultTracker.markUnlocked()
        assertFalse(vaultTracker.isAuthenticationRequired(lockEnabled = true))

        vaultTracker.onActivityStarted() // WebProfileActivity (hidden)
        vaultTracker.onActivityStopped(isChangingConfigurations = false) // MainActivity stopped
        assertFalse(vaultTracker.isAuthenticationRequired(lockEnabled = true))

        // 백그라운드로 완전히 내려가면 자동 재잠금
        vaultTracker.onActivityStopped(isChangingConfigurations = false) // WebProfileActivity stopped
        assertTrue(vaultTracker.isAuthenticationRequired(lockEnabled = true))

        // 다시 열었다가 수동 잠그기 호출 시 즉시 재잠금
        vaultTracker.onActivityStarted()
        vaultTracker.markUnlocked()
        assertFalse(vaultTracker.isAuthenticationRequired(lockEnabled = true))
        vaultTracker.lockNow()
        assertTrue(vaultTracker.isAuthenticationRequired(lockEnabled = true))
    }
}
