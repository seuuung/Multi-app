package com.multiclone.app.engine.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebUrlResolverTest {

    @Test
    fun resolvesDirectHttpAndHttpsUrls() {
        assertEquals("https://www.naver.com", WebUrlResolver.resolveInput("https://www.naver.com"))
        assertEquals("http://example.com/path", WebUrlResolver.resolveInput(" http://example.com/path "))
    }

    @Test
    fun prependsHttpsToBareDomains() {
        assertEquals("https://github.com/seuuung/Multi-app", WebUrlResolver.resolveInput("github.com/seuuung/Multi-app"))
        assertEquals("https://m.naver.com", WebUrlResolver.resolveInput("m.naver.com"))
    }

    @Test
    fun routesSearchQueriesAndUnsafeSchemesToGoogleSearch() {
        val koreanQuery = WebUrlResolver.resolveInput("오늘 서울 날씨")
        assertTrue(koreanQuery!!.startsWith("https://www.google.com/search?q="))

        val jsPayload = WebUrlResolver.resolveInput("javascript:alert(1)")
        assertTrue(jsPayload!!.startsWith("https://www.google.com/search?q="))

        val filePayload = WebUrlResolver.resolveInput("file:///etc/hosts")
        assertTrue(filePayload!!.startsWith("https://www.google.com/search?q="))

        assertNull(WebUrlResolver.resolveInput("   "))
    }
}
