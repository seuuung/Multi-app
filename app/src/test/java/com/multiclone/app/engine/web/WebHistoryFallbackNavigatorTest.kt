package com.multiclone.app.engine.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebHistoryFallbackNavigatorTest {

    @Test
    fun navigatesBackAndForwardAcrossSeededHistory() {
        val nav = WebHistoryFallbackNavigator()
        nav.seedFullFallback(
            historyUrls = listOf(
                "https://example.com/a",
                "https://example.com/b",
                "https://example.com/c"
            ),
            currentIndex = 2
        )

        assertTrue(nav.canGoBack())
        assertFalse(nav.canGoForward())

        // C -> B -> A
        assertEquals(
            "https://example.com/b",
            nav.stepBackFromNativeStart(listOf("https://example.com/c"))
        )
        assertTrue(nav.canGoBack())
        assertTrue(nav.canGoForward())

        assertEquals(
            "https://example.com/a",
            nav.stepBackFromNativeStart(listOf("https://example.com/b"))
        )
        assertFalse(nav.canGoBack())
        assertTrue(nav.canGoForward())
        assertNull(nav.stepBackFromNativeStart(listOf("https://example.com/a")))

        // A -> B -> C
        assertEquals(
            "https://example.com/b",
            nav.stepForwardFromNativeEnd(listOf("https://example.com/a"))
        )
        assertEquals(
            "https://example.com/c",
            nav.stepForwardFromNativeEnd(listOf("https://example.com/b"))
        )
        assertTrue(nav.canGoBack())
        assertFalse(nav.canGoForward())
    }

    @Test
    fun clearsForwardStackOnNewNavigationWhilePreservingBackStack() {
        val nav = WebHistoryFallbackNavigator()
        nav.seedFullFallback(
            historyUrls = listOf(
                "https://example.com/a",
                "https://example.com/b",
                "https://example.com/c"
            ),
            currentIndex = 1
        )

        assertTrue(nav.canGoBack())
        assertTrue(nav.canGoForward())

        nav.onUserNavigatedToNewPage()
        assertTrue(nav.canGoBack())
        assertFalse(nav.canGoForward())

        val (mergedUrls, mergedIdx) = nav.buildMergedHistory(
            nativeUrls = listOf("https://example.com/b", "https://example.com/d"),
            nativeIndex = 1
        )
        assertEquals(
            listOf(
                "https://example.com/a",
                "https://example.com/b",
                "https://example.com/d"
            ),
            mergedUrls
        )
        assertEquals(2, mergedIdx)
    }

    @Test
    fun seedsOnlyMissingEdgesAroundNativelyRestoredSegment() {
        val nav = WebHistoryFallbackNavigator()
        nav.seedMissingEdges(
            savedHistoryUrls = listOf(
                "https://example.com/a",
                "https://example.com/b",
                "https://example.com/c",
                "https://example.com/d"
            ),
            savedIndex = 2,
            nativeUrls = listOf(
                "https://example.com/b",
                "https://example.com/c"
            ),
            nativeIndex = 1
        )

        assertEquals(listOf("https://example.com/a"), nav.snapshotBackStack())
        assertEquals(listOf("https://example.com/d"), nav.snapshotForwardStack())

        val (mergedUrls, mergedIdx) = nav.buildMergedHistory(
            nativeUrls = listOf("https://example.com/b", "https://example.com/c"),
            nativeIndex = 1
        )
        assertEquals(
            listOf(
                "https://example.com/a",
                "https://example.com/b",
                "https://example.com/c",
                "https://example.com/d"
            ),
            mergedUrls
        )
        assertEquals(2, mergedIdx)
    }

    @Test
    fun ignoresMismatchedSavedHistoryWhenNativeStateDiverged() {
        val nav = WebHistoryFallbackNavigator()
        nav.seedMissingEdges(
            savedHistoryUrls = listOf("https://example.com/a", "https://example.com/old"),
            savedIndex = 1,
            nativeUrls = listOf("https://example.com/fresh"),
            nativeIndex = 0
        )

        assertFalse(nav.canGoBack())
        assertFalse(nav.canGoForward())
    }
}
