package com.multiclone.app.engine.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebNavigationStateStoreTest {

    private class FakeStorage : NavigationKeyValueStorage {
        private val map = mutableMapOf<String, String>()
        var putCount: Int = 0
        override fun getAllKeys(): Set<String> = map.keys.toSet()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String) {
            putCount++
            map[key] = value
        }
        override fun remove(key: String) {
            map.remove(key)
        }
    }

    @Test
    fun toolbarModeIsIndependentOfPageHistoryAndOtherProfiles() {
        val storage = FakeStorage()
        val store = WebNavigationStateStore(storage)
        assertEquals(WebToolbarMode.AUTO, store.toolbarMode("a"))
        store.saveToolbarMode("a", WebToolbarMode.FULLSCREEN)
        store.saveToolbarMode("b", null)
        store.clearState("a")
        val reopened = WebNavigationStateStore(storage)
        assertEquals(WebToolbarMode.FULLSCREEN, reopened.toolbarMode("a"))
        assertNull(reopened.toolbarMode("b"))
        reopened.purgeOrphanedStates(setOf("a"))
        assertEquals(WebToolbarMode.AUTO, reopened.toolbarMode("b"))
        assertEquals(WebToolbarMode.FULLSCREEN, reopened.toolbarMode("a"))
        reopened.clearToolbarMode("a")
        assertEquals(WebToolbarMode.AUTO, reopened.toolbarMode("a"))
    }

    @Test
    fun savesAndRestoresLastUrlAndScrollPositionPerProfile() {
        val store = WebNavigationStateStore(FakeStorage())

        assertTrue(store.saveState("mc_web_a", "https://m.naver.com/article/1", 12, 1840, 1000L))
        assertTrue(store.saveState("mc_web_b", "https://github.com/seuuung/Multi-app", 0, 520, 2000L))

        val stateA = store.loadState("mc_web_a")
        val stateB = store.loadState("mc_web_b")

        assertNotNull(stateA)
        assertEquals("https://m.naver.com/article/1", stateA!!.lastUrl)
        assertEquals(12, stateA.scrollX)
        assertEquals(1840, stateA.scrollY)

        assertNotNull(stateB)
        assertEquals("https://github.com/seuuung/Multi-app", stateB!!.lastUrl)
        assertEquals(0, stateB.scrollX)
        assertEquals(520, stateB.scrollY)
    }

    @Test
    fun rejectsUnsafeOrBlankUrlsAndClampsNegativeScroll() {
        val store = WebNavigationStateStore(FakeStorage())

        assertFalse(store.saveState("mc_web_a", "about:blank", 0, 100))
        assertFalse(store.saveState("mc_web_a", "javascript:alert(1)", 0, 100))
        assertFalse(store.saveState("mc_web_a", "file:///etc/hosts", 0, 100))
        assertNull(store.loadState("mc_web_a"))

        assertTrue(store.saveState("mc_web_a", "  https://example.com/page  ", -30, -500, 3000L))
        val loaded = store.loadState("mc_web_a")!!
        assertEquals("https://example.com/page", loaded.lastUrl)
        assertEquals(0, loaded.scrollX)
        assertEquals(0, loaded.scrollY)
    }

    @Test
    fun clearStateRemovesSavedHistoryCompletely() {
        val store = WebNavigationStateStore(FakeStorage())
        store.saveState("mc_web_a", "https://news.ycombinator.com", 0, 900)
        assertNotNull(store.loadState("mc_web_a"))

        store.clearState("mc_web_a")
        assertNull(store.loadState("mc_web_a"))
    }

    @Test
    fun skipsSavingTransientInterstitialUrlsToPreserveRealPage() {
        val store = WebNavigationStateStore(FakeStorage())
        assertTrue(store.saveState("mc_web_a", "https://example.com/articles/42", 0, 750, 1000L))

        assertFalse(
            store.saveState(
                "mc_web_a",
                "https://example.com/cdn-cgi/challenge-platform/h/b/orchestrate",
                0,
                0,
                2000L
            )
        )
        assertFalse(
            store.saveState(
                "mc_web_a",
                "https://example.com/articles/42?__cf_chl_rt_tk=abc123",
                0,
                0,
                3000L
            )
        )

        val preserved = store.loadState("mc_web_a")
        assertNotNull(preserved)
        assertEquals("https://example.com/articles/42", preserved!!.lastUrl)
        assertEquals(750, preserved.scrollY)
    }

    private class FakeBlobStorage : NavigationBlobStorage {
        private val map = mutableMapOf<String, ByteArray>()
        var writeCount: Int = 0
        var deleteCount: Int = 0
        override fun readBytes(key: String): ByteArray? = map[key]?.copyOf()
        override fun writeBytes(key: String, bytes: ByteArray): Boolean {
            writeCount++
            map[key] = bytes.copyOf()
            return true
        }
        override fun delete(key: String) {
            deleteCount++
            map.remove(key)
        }
    }

    @Test
    fun deduplicatesIdenticalConsecutiveStateWrites() {
        val storage = FakeStorage()
        val store = WebNavigationStateStore(storage)

        assertTrue(store.saveState("mc_web_a", "https://example.com/feed", 0, 500, 1000L))
        assertTrue(store.saveState("mc_web_a", "https://example.com/feed", 0, 500, 2000L))
        assertEquals(1, storage.putCount)

        assertTrue(store.saveState("mc_web_a", "https://example.com/feed", 0, 820, 3000L))
        assertEquals(2, storage.putCount)
    }

    @Test
    fun savesAndRestoresHistoryListAndPreservesHistoryOnScrollOnlyUpdate() {
        val storage = FakeStorage()
        val store = WebNavigationStateStore(storage)
        val history = listOf(
            "https://example.com/home",
            "https://example.com/list",
            "https://example.com/detail/7"
        )

        assertTrue(
            store.saveState(
                profileKey = "mc_web_a",
                url = "https://example.com/detail/7",
                scrollX = 0,
                scrollY = 300,
                savedAtMillis = 1000L,
                historyUrls = history,
                currentHistoryIndex = 2
            )
        )

        // 스크롤만 갱신(historyUrls = null)해도 기존 이전 페이지 기록이 유지되어야 함
        assertTrue(
            store.saveState(
                profileKey = "mc_web_a",
                url = "https://example.com/detail/7",
                scrollX = 0,
                scrollY = 920,
                savedAtMillis = 2000L
            )
        )

        val loaded = store.loadState("mc_web_a")
        assertNotNull(loaded)
        assertEquals(920, loaded!!.scrollY)
        assertEquals(history, loaded.historyUrls)
        assertEquals(2, loaded.currentHistoryIndex)
    }

    @Test
    fun filtersInterstitialsAndTrimsHistoryWhileKeepingAccurateIndex() {
        val (sanitized, index) = WebNavigationStateStore.sanitizeHistory(
            urls = listOf(
                "https://example.com/1",
                "about:blank",
                "https://example.com/cdn-cgi/challenge-platform/h/b",
                "https://example.com/2",
                "https://example.com/2",
                "https://example.com/3"
            ),
            currentIndex = 4,
            fallbackLastUrl = "https://example.com/2"
        )

        assertEquals(
            listOf(
                "https://example.com/1",
                "https://example.com/2",
                "https://example.com/3"
            ),
            sanitized
        )
        assertEquals(1, index)

        val longHistory = (1..70).map { "https://example.com/p/$it" }
        val (trimmed, trimmedIndex) = WebNavigationStateStore.sanitizeHistory(
            urls = longHistory,
            currentIndex = 65,
            fallbackLastUrl = "https://example.com/p/66",
            maxEntries = 50
        )
        assertEquals(50, trimmed.size)
        assertEquals("https://example.com/p/66", trimmed[trimmedIndex])
    }

    @Test
    fun loadsLegacyJsonWithoutHistoryFieldsGracefully() {
        val storage = FakeStorage()
        storage.putString(
            "nav_state_mc_web_legacy",
            """{"url":"https://example.com/old","scrollX":4,"scrollY":120,"savedAt":500}"""
        )
        val store = WebNavigationStateStore(storage)

        val loaded = store.loadState("mc_web_legacy")
        assertNotNull(loaded)
        assertEquals("https://example.com/old", loaded!!.lastUrl)
        assertEquals(listOf("https://example.com/old"), loaded.historyUrls)
        assertEquals(0, loaded.currentHistoryIndex)
    }

    @Test
    fun persistsDeduplicatesAndClearsWebViewStateBlobWithProfile() {
        val kv = FakeStorage()
        val blob = FakeBlobStorage()
        val store = WebNavigationStateStore(kv, blob)
        val payload = WebViewStateBlobCodec.encodeEntries(
            mapOf("WEBVIEW_CHROMIUM_STATE" to byteArrayOf(1, 2, 3, 4))
        )!!

        assertTrue(store.saveState("mc_web_a", "https://example.com/a", 0, 0, 1000L))
        assertTrue(store.saveWebViewStateBytes("mc_web_a", payload))
        assertTrue(store.saveWebViewStateBytes("mc_web_a", payload))
        assertEquals(1, blob.writeCount)
        assertNotNull(store.loadWebViewStateBytes("mc_web_a"))

        store.clearState("mc_web_a")
        assertNull(store.loadState("mc_web_a"))
        assertNull(store.loadWebViewStateBytes("mc_web_a"))
        assertEquals(1, blob.deleteCount)
    }

    @Test
    fun loadInitialSnapshotReturnsPreloadedStateAndAsyncClearPreventsStaleWrite() {
        val kv = FakeStorage()
        val blob = FakeBlobStorage()
        val store = WebNavigationStateStore(kv, blob)
        val payload = WebViewStateBlobCodec.encodeEntries(
            mapOf("WEBVIEW_CHROMIUM_STATE" to byteArrayOf(9, 8, 7, 6))
        )!!

        assertTrue(
            store.saveState(
                profileKey = "mc_web_async",
                url = "https://example.com/b",
                scrollX = 0,
                scrollY = 400,
                savedAtMillis = 5000L,
                historyUrls = listOf("https://example.com/a", "https://example.com/b"),
                currentHistoryIndex = 1
            )
        )
        store.saveWebViewStateBytesAsync("mc_web_async", payload)
        // 비동기 쓰기 직후 clearState 호출 시 세대 번호로 구버전 쓰기 차단
        store.clearState("mc_web_async")
        Thread.sleep(80L)

        val (clearedState, _) = store.loadInitialSnapshot("mc_web_async")
        assertNull(clearedState)
        assertNull(store.loadWebViewStateBytes("mc_web_async"))
    }
}
