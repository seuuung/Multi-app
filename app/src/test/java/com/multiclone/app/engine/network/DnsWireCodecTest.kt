package com.multiclone.app.engine.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

class DnsWireCodecTest {

    @Test
    fun encodesAndDecodesAAndHttpsEchRecordsWithCompressionPointers() {
        val aQuery = DnsWireCodec.encodeQuery("example.com", DnsWireCodec.TYPE_A, queryId = 0x1234)
        assertTrue(aQuery.size > 12)
        assertEquals(0x12, aQuery[0].toInt() and 0xFF)
        assertEquals(0x34, aQuery[1].toInt() and 0xFF)

        val aResp = buildDnsAResponse(aQuery, byteArrayOf(93, 184.toByte(), 216.toByte(), 34), ttl = 120)
        val parsedA = DnsWireCodec.decodeResponse(aResp)
        assertEquals(0, parsedA.rcode)
        assertEquals(listOf("93.184.216.34"), parsedA.ipv4Addresses)
        assertEquals(120, parsedA.minTtlSeconds)

        val httpsQuery = DnsWireCodec.encodeQuery("cloudflare.com", DnsWireCodec.TYPE_HTTPS, queryId = 0x5678)
        val fakeEchBytes = byteArrayOf(0x00, 0x05, 0xFE.toByte(), 0x0D, 0x11, 0x22)
        val httpsResp = buildDnsHttpsEchResponse(httpsQuery, fakeEchBytes, ttl = 240)
        val parsedHttps = DnsWireCodec.decodeResponse(httpsResp)
        assertEquals(0, parsedHttps.rcode)
        assertTrue(parsedHttps.hasEchConfig)
        assertArrayEquals(fakeEchBytes, parsedHttps.echConfigList)
        assertEquals(240, parsedHttps.minTtlSeconds)
    }

    @Test
    fun dohResolverCachesByTtlAndRefreshesAfterExpiry() {
        var fakeNow = 10_000L
        val calls = AtomicInteger(0)
        val resolver = DohResolver(
            transport = { _, queryWire ->
                calls.incrementAndGet()
                val qType = ((queryWire[queryWire.size - 4].toInt() and 0xFF) shl 8) or
                    (queryWire[queryWire.size - 3].toInt() and 0xFF)
                when (qType) {
                    DnsWireCodec.TYPE_A -> buildDnsAResponse(queryWire, byteArrayOf(1, 1, 1, 1), ttl = 60)
                    DnsWireCodec.TYPE_HTTPS -> buildDnsHttpsEchResponse(queryWire, byteArrayOf(1, 2, 3), ttl = 60)
                    else -> buildDnsAResponse(queryWire, byteArrayOf(1, 1, 1, 1), ttl = 60)
                }
            },
            clockMillis = { fakeNow }
        )

        val first = resolver.resolve("example.com", NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL)
        assertFalse(first.fromCache)
        assertEquals(listOf("1.1.1.1"), first.addresses)
        assertTrue(first.hasEchConfig)
        val callsAfterFirst = calls.get()
        assertEquals(2, callsAfterFirst) // A + HTTPS(Type 65)

        // TTL 내 재조회 시 캐시 히트 (외부 호출 0)
        fakeNow += 30_000L
        val second = resolver.resolve("example.com", NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL)
        assertTrue(second.fromCache)
        assertEquals(callsAfterFirst, calls.get())

        // TTL 만료 후 재조회
        fakeNow += 40_000L
        val third = resolver.resolve("example.com", NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL)
        assertFalse(third.fromCache)
        assertEquals(callsAfterFirst + 2, calls.get())
    }

    private fun buildDnsAResponse(query: ByteArray, ipv4: ByteArray, ttl: Int): ByteArray {
        val out = ByteArrayOutputStream()
        // Header: same ID, QR=1(0x8180), QD=1, AN=1
        out.write(query, 0, 2)
        out.write(byteArrayOf(0x81.toByte(), 0x80.toByte()))
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00))
        // Copy Question section
        out.write(query, 12, query.size - 12)
        // Answer: pointer to offset 12 (0xC00C), TYPE A, CLASS IN, TTL, RDLEN=4, IPv4
        out.write(byteArrayOf(0xC0.toByte(), 0x0C))
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x01))
        out.write(
            byteArrayOf(
                ((ttl ushr 24) and 0xFF).toByte(),
                ((ttl ushr 16) and 0xFF).toByte(),
                ((ttl ushr 8) and 0xFF).toByte(),
                (ttl and 0xFF).toByte()
            )
        )
        out.write(byteArrayOf(0x00, 0x04))
        out.write(ipv4)
        return out.toByteArray()
    }

    private fun buildDnsHttpsEchResponse(query: ByteArray, echPayload: ByteArray, ttl: Int): ByteArray {
        val rdata = ByteArrayOutputStream().apply {
            write(byteArrayOf(0x00, 0x01)) // SvcPriority = 1
            write(0x00) // TargetName = '.'
            write(byteArrayOf(0x00, 0x05)) // SvcParamKey = 5 (ech)
            write(byteArrayOf(((echPayload.size ushr 8) and 0xFF).toByte(), (echPayload.size and 0xFF).toByte()))
            write(echPayload)
        }.toByteArray()

        val out = ByteArrayOutputStream()
        out.write(query, 0, 2)
        out.write(byteArrayOf(0x81.toByte(), 0x80.toByte()))
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00))
        out.write(query, 12, query.size - 12)
        out.write(byteArrayOf(0xC0.toByte(), 0x0C))
        out.write(byteArrayOf(0x00, 0x41, 0x00, 0x01)) // TYPE HTTPS(65), CLASS IN
        out.write(
            byteArrayOf(
                ((ttl ushr 24) and 0xFF).toByte(),
                ((ttl ushr 16) and 0xFF).toByte(),
                ((ttl ushr 8) and 0xFF).toByte(),
                (ttl and 0xFF).toByte()
            )
        )
        out.write(byteArrayOf(((rdata.size ushr 8) and 0xFF).toByte(), (rdata.size and 0xFF).toByte()))
        out.write(rdata)
        return out.toByteArray()
    }
}
