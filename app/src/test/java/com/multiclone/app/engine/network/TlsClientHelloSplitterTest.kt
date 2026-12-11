package com.multiclone.app.engine.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class TlsClientHelloSplitterTest {

    @Test
    fun tcpSegmentSplitDividesSniAndReassemblesIdentically() {
        val host = "secret.example.com"
        val clientHello = buildSyntheticClientHello(sniHost = host, includeEch = false)

        val result = TlsClientHelloSplitter.split(clientHello, TlsSplitStrategy.TCP_SEGMENT)
        assertTrue(result is TlsSplitResult.Fragmented)
        val fragmented = result as TlsSplitResult.Fragmented
        assertEquals(2, fragmented.chunks.size)
        assertEquals(host, fragmented.sniHost)

        // 단일 세그먼트 안에 전체 SNI 문자열이 평문으로 노출되지 않아야 함
        val chunk1Text = String(fragmented.chunks[0], Charsets.ISO_8859_1)
        val chunk2Text = String(fragmented.chunks[1], Charsets.ISO_8859_1)
        assertFalse(chunk1Text.contains(host))
        assertFalse(chunk2Text.contains(host))

        // 두 세그먼트를 합치면 원본 ClientHello와 바이트 단위로 동일해야 함
        val combined = fragmented.chunks[0] + fragmented.chunks[1]
        assertArrayEquals(clientHello, combined)
    }

    @Test
    fun tlsRecordSplitCreatesTwoValidHandshakeRecordsWithoutExposingFullSni() {
        val host = "streaming.testdomain.org"
        val clientHello = buildSyntheticClientHello(sniHost = host, includeEch = false)

        val result = TlsClientHelloSplitter.split(clientHello, TlsSplitStrategy.TLS_RECORD)
        assertTrue(result is TlsSplitResult.Fragmented)
        val fragmented = result as TlsSplitResult.Fragmented
        assertEquals(2, fragmented.chunks.size)

        val rec1 = fragmented.chunks[0]
        val rec2 = fragmented.chunks[1]
        assertEquals(0x16, rec1[0].toInt() and 0xFF)
        assertEquals(0x16, rec2[0].toInt() and 0xFF)
        assertFalse(String(rec1, Charsets.ISO_8859_1).contains(host))
        assertFalse(String(rec2, Charsets.ISO_8859_1).contains(host))

        // 두 TLS 레코드의 페이로드를 합치면 원본 Handshake 페이로드와 정확히 일치해야 함
        val reassembledPayload = rec1.copyOfRange(5, rec1.size) + rec2.copyOfRange(5, rec2.size)
        val originalPayload = clientHello.copyOfRange(5, clientHello.size)
        assertArrayEquals(originalPayload, reassembledPayload)
    }

    @Test
    fun detectsEchExtensionAndPassesThroughUntouched() {
        val clientHelloWithEch = buildSyntheticClientHello(sniHost = "public.cloudflare.com", includeEch = true)
        val result = TlsClientHelloSplitter.split(clientHelloWithEch, TlsSplitStrategy.TCP_SEGMENT)

        assertTrue(result is TlsSplitResult.EchPassthrough)
        val echResult = result as TlsSplitResult.EchPassthrough
        assertArrayEquals(clientHelloWithEch, echResult.data)
    }

    companion object {
        fun buildSyntheticClientHello(sniHost: String, includeEch: Boolean): ByteArray {
            val extensions = ByteArrayOutputStream()
            // SNI extension (0x0000)
            val hostBytes = sniHost.toByteArray(Charsets.US_ASCII)
            val sniListLen = 1 + 2 + hostBytes.size
            val sniExtLen = 2 + sniListLen
            extensions.write(byteArrayOf(0x00, 0x00))
            extensions.write(byteArrayOf(((sniExtLen ushr 8) and 0xFF).toByte(), (sniExtLen and 0xFF).toByte()))
            extensions.write(byteArrayOf(((sniListLen ushr 8) and 0xFF).toByte(), (sniListLen and 0xFF).toByte()))
            extensions.write(0x00) // host_name
            extensions.write(byteArrayOf(((hostBytes.size ushr 8) and 0xFF).toByte(), (hostBytes.size and 0xFF).toByte()))
            extensions.write(hostBytes)

            if (includeEch) {
                val echData = byteArrayOf(0x00, 0x01, 0x02, 0x03)
                extensions.write(byteArrayOf(0xFE.toByte(), 0x0D))
                extensions.write(byteArrayOf(0x00, echData.size.toByte()))
                extensions.write(echData)
            }

            val extBytes = extensions.toByteArray()
            val body = ByteArrayOutputStream().apply {
                write(byteArrayOf(0x03, 0x03)) // TLS 1.2 legacy version
                write(ByteArray(32) { it.toByte() }) // Random
                write(0x00) // Session ID len = 0
                write(byteArrayOf(0x00, 0x02, 0x13, 0x01)) // Cipher suites (TLS_AES_128_GCM_SHA256)
                write(byteArrayOf(0x01, 0x00)) // Compression methods
                write(byteArrayOf(((extBytes.size ushr 8) and 0xFF).toByte(), (extBytes.size and 0xFF).toByte()))
                write(extBytes)
            }.toByteArray()

            val handshake = ByteArrayOutputStream().apply {
                write(0x01) // ClientHello
                write(
                    byteArrayOf(
                        ((body.size ushr 16) and 0xFF).toByte(),
                        ((body.size ushr 8) and 0xFF).toByte(),
                        (body.size and 0xFF).toByte()
                    )
                )
                write(body)
            }.toByteArray()

            return ByteArrayOutputStream().apply {
                write(byteArrayOf(0x16, 0x03, 0x01))
                write(byteArrayOf(((handshake.size ushr 8) and 0xFF).toByte(), (handshake.size and 0xFF).toByte()))
                write(handshake)
            }.toByteArray()
        }
    }
}
