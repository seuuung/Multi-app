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
}
