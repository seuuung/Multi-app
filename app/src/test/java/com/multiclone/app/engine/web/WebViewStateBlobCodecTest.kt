package com.multiclone.app.engine.web

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WebViewStateBlobCodecTest {

    @Test
    fun encodesAndDecodesSupportedEntriesDeterministically() {
        val chromiumBlob = byteArrayOf(0x01, 0x02, 0x7F, -0x80, 0x42)
        val inputA = linkedMapOf<String, Any>(
            "WEBVIEW_CHROMIUM_STATE" to chromiumBlob,
            "title" to "테스트 페이지",
            "index" to 3,
            "timestamp" to 1734144000000L,
            "desktop" to true
        )
        val inputB = linkedMapOf<String, Any>(
            "desktop" to true,
            "timestamp" to 1734144000000L,
            "index" to 3,
            "title" to "테스트 페이지",
            "WEBVIEW_CHROMIUM_STATE" to chromiumBlob
        )

        val encodedA = WebViewStateBlobCodec.encodeEntries(inputA)
        val encodedB = WebViewStateBlobCodec.encodeEntries(inputB)
        assertNotNull(encodedA)
        assertNotNull(encodedB)
        assertArrayEquals(encodedA, encodedB)

        val decoded = WebViewStateBlobCodec.decodeEntries(encodedA!!)
        assertNotNull(decoded)
        assertArrayEquals(chromiumBlob, decoded!!["WEBVIEW_CHROMIUM_STATE"] as ByteArray)
        assertEquals("테스트 페이지", decoded["title"])
        assertEquals(3, decoded["index"])
        assertEquals(1734144000000L, decoded["timestamp"])
        assertEquals(true, decoded["desktop"])
    }

    @Test
    fun rejectsEmptyUnsupportedOrOversizedEntries() {
        assertNull(WebViewStateBlobCodec.encodeEntries(emptyMap()))
        assertNull(WebViewStateBlobCodec.encodeEntries(mapOf("unsupported" to Any())))

        val oversized = ByteArray(WebViewStateBlobCodec.MAX_STATE_BYTES + 1)
        assertNull(WebViewStateBlobCodec.encodeEntries(mapOf("WEBVIEW_CHROMIUM_STATE" to oversized)))
    }

    @Test
    fun rejectsCorruptedTruncatedOrTrailingPayload() {
        val valid = WebViewStateBlobCodec.encodeEntries(
            mapOf("WEBVIEW_CHROMIUM_STATE" to byteArrayOf(10, 20, 30, 40))
        )!!

        // 매직 헤더 변조
        val badMagic = valid.copyOf().apply { this[0] = 'X'.code.toByte() }
        assertNull(WebViewStateBlobCodec.decodeEntries(badMagic))

        // 버전 불일치
        val badVersion = valid.copyOf().apply { this[7] = 99 }
        assertNull(WebViewStateBlobCodec.decodeEntries(badVersion))

        // 중간 잘림
        val truncated = valid.copyOf(valid.size - 2)
        assertNull(WebViewStateBlobCodec.decodeEntries(truncated))

        // 끝단 잔여 바이트
        val withTrailing = valid + byteArrayOf(0x00)
        assertNull(WebViewStateBlobCodec.decodeEntries(withTrailing))

        // 빈 입력
        assertNull(WebViewStateBlobCodec.decodeEntries(ByteArray(0)))
    }
}
