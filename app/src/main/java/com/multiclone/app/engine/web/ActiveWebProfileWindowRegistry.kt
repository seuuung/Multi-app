package com.multiclone.app.engine.web

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * 프로필 삭제 시 즉시 WebView를 파괴하고 재저장을 차단할 수 있는 활성 창 계약입니다.
 */
interface PurgeableWebWindow {
    val windowProfileKey: String
    val isHiddenWindow: Boolean

    /**
     * 메인 스레드에서 호출되며, 이후 모든 상태 저장·쿠키 flush를 차단하고
     * WebView 파기 및 최근 앱 태스크 제거를 수행합니다.
     */
    fun purgeAndCloseForDeletion()
}

/**
 * 프로세스 내 열려 있는 웹 프로필 창들을 profileKey별로 추적합니다.
 * - 프로필 삭제 전 열려 있는 WebView를 먼저 파괴해 ProfileStore.deleteProfile() 실패 및 데이터 부활을 원천 차단합니다.
 * - 숨김 프로필 창이 열려 있는 동안 네트워크 디버그 로그 기록을 억제할 수 있도록 상태를 제공합니다.
 */
object ActiveWebProfileWindowRegistry {

    private val lock = Any()
    private val activeWindows = mutableListOf<WeakReference<PurgeableWebWindow>>()

    fun register(window: PurgeableWebWindow) {
        synchronized(lock) {
            pruneClearedLocked()
            if (activeWindows.none { it.get() === window }) {
                activeWindows.add(WeakReference(window))
            }
        }
    }

    fun unregister(window: PurgeableWebWindow) {
        synchronized(lock) {
            activeWindows.removeAll { ref ->
                val target = ref.get()
                target == null || target === window
            }
        }
    }

    fun hasActiveHiddenWindow(): Boolean {
        synchronized(lock) {
            pruneClearedLocked()
            return activeWindows.any { it.get()?.isHiddenWindow == true }
        }
    }

    /**
     * 해당 profileKey로 열린 모든 창을 메인 스레드에서 동기적으로 파괴·종료합니다.
     */
    suspend fun terminateAndPurge(
        profileKey: String,
        runOnMain: Boolean = true
    ): Int {
        if (profileKey.isBlank()) return 0
        val targets = snapshotTargets(profileKey)
        if (targets.isEmpty()) return 0

        val executePurge: () -> Int = {
            var count = 0
            for (window in targets) {
                runCatching {
                    window.purgeAndCloseForDeletion()
                    count++
                }
                unregister(window)
            }
            count
        }
        return if (runOnMain) {
            withContext(Dispatchers.Main.immediate) { executePurge() }
        } else {
            executePurge()
        }
    }

    internal fun clearAllForTest() {
        synchronized(lock) {
            activeWindows.clear()
        }
    }

    private fun snapshotTargets(profileKey: String): List<PurgeableWebWindow> {
        synchronized(lock) {
            pruneClearedLocked()
            return activeWindows.mapNotNull { it.get() }
                .filter { it.windowProfileKey == profileKey }
        }
    }

    private fun pruneClearedLocked() {
        activeWindows.removeAll { it.get() == null }
    }
}
