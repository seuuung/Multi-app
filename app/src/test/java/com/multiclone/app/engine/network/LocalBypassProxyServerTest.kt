package com.multiclone.app.engine.network

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class LocalBypassProxyServerTest {

    private val executor = Executors.newCachedThreadPool()
    private val closables = CopyOnWriteArrayList<AutoCloseable>()

    @After
    fun tearDown() {
        closables.forEach { runCatching { it.close() } }
        executor.shutdownNow()
    }

    @Test
    fun dohSplitMode_tunnelsAndSplitsClientHelloAndRelaysStreamIntact() {
        val targetServer = ServerSocket(0, 5, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
        closables.add(targetServer)

        val clientHello = TlsClientHelloSplitterTest.buildSyntheticClientHello("video.example.com", includeEch = false)
        val appPayload = "encrypted-stream-payload-12345".toByteArray()
        val expectedInbound = clientHello + appPayload
        val receivedBytes = ByteArrayOutputStream()
        val targetDone = CountDownLatch(1)

        executor.submit {
            targetServer.accept().use { s ->
                val input = s.getInputStream()
                val buf = ByteArray(4096)
                while (receivedBytes.size() < expectedInbound.size) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    receivedBytes.write(buf, 0, read)
                }
                s.getOutputStream().write("SERVER_OK".toByteArray())
                s.getOutputStream().flush()
                targetDone.countDown()
            }
        }

        val fakeDoh = DohResolver(
            transport = { _, queryWire ->
                // 항상 127.0.0.1 응답
                val out = ByteArrayOutputStream()
                out.write(queryWire, 0, 2)
                out.write(byteArrayOf(0x81.toByte(), 0x80.toByte(), 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00))
                out.write(queryWire, 12, queryWire.size - 12)
                out.write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x3C, 0x00, 0x04, 127, 0, 0, 1))
                out.toByteArray()
            }
        )

        val logs = CopyOnWriteArrayList<NetworkDebugEntry>()
        val proxy = LocalBypassProxyServer(
            dohResolver = fakeDoh,
            configProvider = {
                NetworkPrivacyConfig(
                    enabled = true,
                    mode = NetworkPrivacyMode.DOH_SPLIT,
                    splitStrategy = TlsSplitStrategy.TCP_SEGMENT,
                    debugLoggingEnabled = true
                )
            },
            remotePasswordProvider = { null },
            onDebugLog = { logs.add(it) }
        )

        val proxyPort = proxy.start()
        assertTrue(proxy.isRunning)
        assertTrue(proxyPort > 0)

        try {
            Socket("127.0.0.1", proxyPort).use { client ->
                val out = client.getOutputStream()
                val input = client.getInputStream()

                out.write("CONNECT video.example.com:${targetServer.localPort} HTTP/1.1\r\nHost: video.example.com\r\n\r\n".toByteArray())
                out.flush()

                val statusLine = readHeader(input)
                assertTrue(statusLine.startsWith("HTTP/1.1 200"))

                out.write(clientHello)
                out.flush()
                Thread.sleep(20)
                out.write(appPayload)
                out.flush()
                client.shutdownOutput()

                val reply = input.readBytes().toString(Charsets.UTF_8)
                assertEquals("SERVER_OK", reply)
            }

            assertTrue(targetDone.await(3, TimeUnit.SECONDS))
            assertArrayEquals(expectedInbound, receivedBytes.toByteArray())
            assertTrue(logs.any { it.modeLabel == "DOH_TCP_SPLIT" && it.targetHost == "video.example.com" })
        } finally {
            proxy.stop()
            assertFalse(proxy.isRunning)
        }
    }

    @Test
    fun remoteSocks5Mode_forwardsDomainNameWithoutLocalDnsLeak() {
        val mockSocksServer = ServerSocket(0, 5, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
        closables.add(mockSocksServer)

        val capturedAtyp = AtomicReference<Int>()
        val capturedDomain = AtomicReference<String>()
        val capturedUser = AtomicReference<String>()
        val socksDone = CountDownLatch(1)

        executor.submit {
            mockSocksServer.accept().use { s ->
                val input = s.getInputStream()
                val out = s.getOutputStream()

                // 1) Greeting
                val ver = input.read()
                val nMethods = input.read()
                val methods = ByteArray(nMethods)
                input.read(methods)
                assertEquals(5, ver)
                out.write(byteArrayOf(0x05, 0x02)) // require username/password
                out.flush()

                // 2) Username/password auth
                val authVer = input.read()
                assertEquals(1, authVer)
                val uLen = input.read()
                val uBytes = ByteArray(uLen)
                input.read(uBytes)
                val pLen = input.read()
                val pBytes = ByteArray(pLen)
                input.read(pBytes)
                capturedUser.set("${String(uBytes)}:${String(pBytes)}")
                out.write(byteArrayOf(0x01, 0x00)) // auth ok
                out.flush()

                // 3) CONNECT request
                val reqHead = ByteArray(4)
                input.read(reqHead)
                val atyp = reqHead[3].toInt() and 0xFF
                capturedAtyp.set(atyp)
                val domLen = input.read()
                val domBytes = ByteArray(domLen)
                input.read(domBytes)
                capturedDomain.set(String(domBytes, Charsets.US_ASCII))
                input.read(ByteArray(2)) // port

                // Reply OK
                out.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0, 80))
                out.flush()

                val msg = ByteArray(4)
                input.read(msg)
                out.write(("ECHO:" + String(msg)).toByteArray())
                out.flush()
                socksDone.countDown()
            }
        }

        val proxy = LocalBypassProxyServer(
            dohResolver = DohResolver(transport = { _, _ -> throw AssertionError("원격 SOCKS5 모드에서 로컬 DoH가 호출되면 안 됩니다.") }),
            configProvider = {
                NetworkPrivacyConfig(
                    enabled = true,
                    mode = NetworkPrivacyMode.REMOTE_PROXY,
                    remoteProxyType = RemoteProxyType.SOCKS5,
                    remoteProxyHost = "127.0.0.1",
                    remoteProxyPort = mockSocksServer.localPort,
                    remoteProxyUsername = "alice",
                    hasRemoteProxyPassword = true,
                    debugLoggingEnabled = true
                )
            },
            remotePasswordProvider = { "pw123" }
        )

        val proxyPort = proxy.start()
        try {
            Socket("127.0.0.1", proxyPort).use { client ->
                val out = client.getOutputStream()
                val input = client.getInputStream()

                out.write("CONNECT remote-only.invalid:443 HTTP/1.1\r\nHost: remote-only.invalid\r\n\r\n".toByteArray())
                out.flush()

                val status = readHeader(input)
                assertTrue(status.startsWith("HTTP/1.1 200"))

                out.write("PING".toByteArray())
                out.flush()
                client.shutdownOutput()

                val echo = input.readBytes().toString(Charsets.UTF_8)
                assertEquals("ECHO:PING", echo)
            }

            assertTrue(socksDone.await(3, TimeUnit.SECONDS))
            assertEquals("alice:pw123", capturedUser.get())
            assertEquals(0x03, capturedAtyp.get()) // ATYP=DOMAINNAME (DNS Leak 방지)
            assertEquals("remote-only.invalid", capturedDomain.get())
        } finally {
            proxy.stop()
        }
    }

    private fun readHeader(input: java.io.InputStream): String {
        val out = ByteArrayOutputStream()
        var p1 = -1
        var p2 = -1
        var p3 = -1
        while (true) {
            val b = input.read()
            if (b < 0) break
            out.write(b)
            if (p3 == '\r'.code && p2 == '\n'.code && p1 == '\r'.code && b == '\n'.code) break
            p3 = p2
            p2 = p1
            p1 = b
        }
        return out.toString(Charsets.ISO_8859_1.name())
    }
}
