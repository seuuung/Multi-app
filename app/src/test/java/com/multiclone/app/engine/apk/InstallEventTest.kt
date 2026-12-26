package com.multiclone.app.engine.apk

import android.content.pm.PackageInstaller
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallEventTest {
    private fun result(status: Int) =
        InstallEvent.Failed(1, "org.example.clone", status, "시스템 안내").toCloneProgress("설치 실패")

    @Test
    fun distinguishesInterruptedAndBlockedSessionsFromInstallerErrors() {
        val interrupted = result(PackageInstaller.STATUS_FAILURE_ABORTED)
        assertEquals(CloneStage.INTERRUPTED, interrupted.stage)
        assertNull(interrupted.errorDetail)
        val blocked = result(PackageInstaller.STATUS_FAILURE_BLOCKED)
        assertEquals(CloneStage.BLOCKED, blocked.stage)
        assertEquals("시스템 안내", blocked.message)
        val conflict = result(PackageInstaller.STATUS_FAILURE_CONFLICT)
        assertEquals(CloneStage.FAILED, conflict.stage)
        assertEquals("시스템 안내", conflict.errorDetail)
    }

    @Test
    fun preventsAnotherRequestUntilSystemReturnsAResult() {
        assertTrue(CloneStage.PREPARING.isRunning)
        assertTrue(CloneProgress.waitingForSystem().stage.isRunning)
        assertFalse(result(PackageInstaller.STATUS_FAILURE_ABORTED).stage.isRunning)
        assertFalse(result(PackageInstaller.STATUS_FAILURE_BLOCKED).stage.isRunning)
        assertFalse(CloneStage.COMPLETED.isRunning)
    }
}
