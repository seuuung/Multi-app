package com.multiclone.app.engine.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebChromeCompatHelperTest {

    @Test
    fun stripsWebViewAndVersionMarkersFromMobileUserAgent() {
        val rawWebViewUa =
            "Mozilla/5.0 (Linux; Android 15; SM-S928N Build/AP3A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.200 Mobile Safari/537.36"
        val result = WebChromeCompatHelper.buildMobileChromeUserAgent(rawWebViewUa)

        assertFalse(result.contains("; wv"))
        assertFalse(result.contains("Version/4.0"))
        assertTrue(result.contains("Chrome/131.0.6778.200 Mobile Safari/537.36"))
        assertEquals(
            "Mozilla/5.0 (Linux; Android 15; SM-S928N Build/AP3A) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36",
            result
        )
    }

    @Test
    fun extractsSafeHttpFallbackUrlFromIntentUri() {
        val naverIntent =
            "intent://search?query=test#Intent;scheme=naversearchapp;package=com.nhn.android.search;S.browser_fallback_url=https%3A%2F%2Fm.naver.com%2Fresult;end"
        assertEquals(
            "https://m.naver.com/result",
            WebChromeCompatHelper.extractIntentFallbackUrl(naverIntent)
        )

        val unsafeFallback =
            "intent://x#Intent;S.browser_fallback_url=javascript%3Aalert(1);end"
        assertNull(WebChromeCompatHelper.extractIntentFallbackUrl(unsafeFallback))

        val noFallback = "intent://open#Intent;package=com.example;end"
        assertNull(WebChromeCompatHelper.extractIntentFallbackUrl(noFallback))
    }

    @Test
    fun sanitizesDownloadFileNamesSafely() {
        assertEquals(
            "report_2026.pdf",
            WebChromeCompatHelper.sanitizeDownloadFileName("../../report_2026.pdf", "https://example.com/dl")
        )
        assertEquals(
            "sample.zip",
            WebChromeCompatHelper.sanitizeDownloadFileName(null, "https://example.com/files/sample.zip?token=1")
        )
    }
}
