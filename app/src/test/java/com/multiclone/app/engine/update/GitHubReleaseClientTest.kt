package com.multiclone.app.engine.update

import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GitHubReleaseClientTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var serverSocket: ServerSocket
    private val executor = Executors.newCachedThreadPool()
    private lateinit var baseUrl: String
    private lateinit var sampleApkBytes: ByteArray

    @Volatile
    private var running = true

    @Volatile
    private var s3ReceivedAuthHeader: String? = "UNSET"

    @Before
    fun setUp() {
        sampleApkBytes = buildMinimalZipBytes()
        serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        baseUrl = "http://127.0.0.1:$port"

        executor.submit {
            while (running && !serverSocket.isClosed) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                executor.submit { handleHttpConnection(client) }
            }
        }
    }

    @After
    fun tearDown() {
        running = false
        runCatching { serverSocket.close() }
        executor.shutdownNow()
    }

    private fun handleHttpConnection(socket: java.net.Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val path = requestLine.split(" ").getOrNull(1) ?: "/"

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            val out = s.getOutputStream()
            when (path) {
                "/repos/seuuung/Multi-app/releases/latest" -> {
                    val auth = headers["authorization"]
                    if (auth != "Bearer secret_pat_123") {
                        writeResponse(out, 404, "Not Found", body = """{"message":"Not Found"}""".toByteArray())
                        return
                    }
                    if (headers["if-none-match"] == "\"etag-v102\"") {
                        writeResponse(out, 304, "Not Modified")
                        return
                    }
                    val expectedSha = sha256Hex(sampleApkBytes)
                    val payload = """
                        {
                          "tag_name": "v1.0.2",
                          "name": "MultiClone v1.0.2",
                          "body": "버그 수정 및 개선",
                          "published_at": "2026-12-11T00:00:00Z",
                          "html_url": "https://github.com/seuuung/Multi-app/releases/tag/v1.0.2",
                          "assets": [
                            {
                              "id": 999,
                              "name": "MultiClone-v1.0.2-release.apk",
                              "size": ${sampleApkBytes.size},
                              "digest": "sha256:$expectedSha",
                              "url": "$baseUrl/repos/seuuung/Multi-app/releases/assets/999",
                              "browser_download_url": "https://github.com/seuuung/Multi-app/releases/download/v1.0.2/MultiClone-v1.0.2-release.apk"
                            }
                          ]
                        }
                    """.trimIndent().toByteArray()
                    writeResponse(
                        out,
                        200,
                        "OK",
                        extraHeaders = mapOf("ETag" to "\"etag-v102\""),
                        body = payload
                    )
                }

                "/repos/seuuung/RateLimited-app/releases/latest" -> {
                    writeResponse(
                        out,
                        403,
                        "Forbidden",
                        body = """{"message":"API rate limit exceeded for 193.148.16.3"}""".toByteArray()
                    )
                }

                "/seuuung/RateLimited-app/releases/latest" -> {
                    writeResponse(
                        out,
                        302,
                        "Found",
                        extraHeaders = mapOf("Location" to "$baseUrl/seuuung/RateLimited-app/releases/tag/v1.0.6")
                    )
                }

                "/seuuung/RateLimited-app/releases/expanded_assets/v1.0.6" -> {
                    val expectedSha = sha256Hex(sampleApkBytes)
                    val html = """
                        <ul>
                          <li>
                            <a href="/seuuung/RateLimited-app/releases/download/v1.0.6/MultiClone-v1.0.6-release.apk">
                              MultiClone-v1.0.6-release.apk
                            </a>
                            <span>sha256:$expectedSha</span>
                          </li>
                        </ul>
                    """.trimIndent().toByteArray()
                    writeResponse(out, 200, "OK", body = html)
                }

                "/seuuung/RateLimited-app/releases/download/v1.0.6/MultiClone-v1.0.6-release.apk" -> {
                    writeResponse(out, 200, "OK", body = sampleApkBytes)
                }

                "/repos/seuuung/Multi-app/releases/assets/999" -> {
                    val auth = headers["authorization"]
                    val accept = headers["accept"]
                    if (auth != "Bearer secret_pat_123" || accept != "application/octet-stream") {
                        writeResponse(out, 401, "Unauthorized")
                        return
                    }
                    writeResponse(
                        out,
                        302,
                        "Found",
                        extraHeaders = mapOf("Location" to "$baseUrl/s3-signed/MultiClone-v1.0.2-release.apk")
                    )
                }

                "/s3-signed/MultiClone-v1.0.2-release.apk" -> {
                    s3ReceivedAuthHeader = headers["authorization"]
                    if (s3ReceivedAuthHeader != null) {
                        writeResponse(out, 400, "Bad Request")
                        return
                    }
                    writeResponse(out, 200, "OK", body = sampleApkBytes)
                }

                else -> writeResponse(out, 404, "Not Found")
            }
        }
    }

    private fun writeResponse(
        out: java.io.OutputStream,
        status: Int,
        reason: String,
        extraHeaders: Map<String, String> = emptyMap(),
        body: ByteArray = ByteArray(0)
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 $status $reason\r\n")
        sb.append("Content-Length: ${body.size}\r\n")
        sb.append("Connection: close\r\n")
        extraHeaders.forEach { (k, v) -> sb.append("$k: $v\r\n") }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
        if (body.isNotEmpty()) {
            out.write(body)
        }
        out.flush()
    }

    @Test
    fun privateRepoWithoutToken_throwsHelpfulNotFoundMessage() = runTest {
        val client = GitHubReleaseClient(apiBaseUrl = baseUrl)
        var thrown: GitHubUpdateException? = null
        try {
            client.fetchLatestRelease(repoSlug = "seuuung/Multi-app", token = null)
        } catch (e: GitHubUpdateException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertEquals(404, thrown?.httpStatus)
        assertTrue(thrown!!.message!!.contains("비공개 저장소"))
    }

    @Test
    fun privateRepoWithToken_fetchesReleaseAndDownloadsViaTwoStepRedirectWithoutLeakingAuthHeader() = runTest {
        val client = GitHubReleaseClient(apiBaseUrl = baseUrl)
        val release = client.fetchLatestRelease(repoSlug = "seuuung/Multi-app", token = "secret_pat_123")

        assertEquals("v1.0.2", release.tagName)
        assertEquals("1.0.2", release.versionName)
        val asset = release.apkAsset
        assertNotNull(asset)
        assertEquals("MultiClone-v1.0.2-release.apk", asset!!.name)

        val outFile = File(tempFolder.root, "downloaded.apk")
        var lastProgress = 0f
        client.downloadReleaseApk(
            asset = asset,
            token = "secret_pat_123",
            destinationFile = outFile,
            onProgress = { lastProgress = it }
        )

        assertNull("S3 리다이렉트 요청에는 Authorization 헤더가 전달되면 안 됩니다.", s3ReceivedAuthHeader)
        assertTrue(outFile.exists())
        assertEquals(sampleApkBytes.size.toLong(), outFile.length())
        assertEquals(1f, lastProgress, 0.001f)
    }

    @Test
    fun tamperedSha256Digest_failsValidationAndDeletesTempFile() = runTest {
        val client = GitHubReleaseClient(apiBaseUrl = baseUrl, requireHttps = false)
        val release = client.fetchLatestRelease(repoSlug = "seuuung/Multi-app", token = "secret_pat_123")
        val tamperedAsset = release.apkAsset!!.copy(
            sha256Digest = "0".repeat(64)
        )
        val outFile = File(tempFolder.root, "tampered.apk")
        var thrown: GitHubUpdateException? = null
        try {
            client.downloadReleaseApk(
                asset = tamperedAsset,
                token = "secret_pat_123",
                destinationFile = outFile,
                onProgress = {}
            )
        } catch (e: GitHubUpdateException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertTrue(thrown!!.message!!.contains("SHA-256"))
        assertTrue(!outFile.exists())
    }

    @Test
    fun requireHttps_blocksInsecureHttpDownloadUrl() = runTest {
        val client = GitHubReleaseClient(apiBaseUrl = baseUrl, requireHttps = true)
        val insecureAsset = com.multiclone.app.domain.model.ReleaseAssetInfo(
            id = 1L,
            name = "test.apk",
            sizeBytes = 10L,
            apiUrl = "http://127.0.0.1/insecure.apk",
            browserDownloadUrl = "http://127.0.0.1/insecure.apk"
        )
        var thrown: GitHubUpdateException? = null
        try {
            client.downloadReleaseApk(
                asset = insecureAsset,
                token = null,
                destinationFile = File(tempFolder.root, "blocked.apk"),
                onProgress = {}
            )
        } catch (e: GitHubUpdateException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertTrue(thrown!!.message!!.contains("HTTPS"))
    }

    @Test
    fun etagConditionalRequest_reusesCachedReleaseOn304() = runTest {
        val client = GitHubReleaseClient(apiBaseUrl = baseUrl, webBaseUrl = baseUrl, requireHttps = false)
        val first = client.fetchLatestReleaseWithCache(
            repoSlug = "seuuung/Multi-app",
            token = "secret_pat_123",
            cachedEtag = null,
            cachedJson = null
        )
        assertEquals("\"etag-v102\"", first.etag)
        assertNotNull(first.rawJson)
        assertTrue(!first.fromCache304)

        val second = client.fetchLatestReleaseWithCache(
            repoSlug = "seuuung/Multi-app",
            token = "secret_pat_123",
            cachedEtag = first.etag,
            cachedJson = first.rawJson
        )
        assertTrue(second.fromCache304)
        assertEquals("v1.0.2", second.release.tagName)
        assertEquals("MultiClone-v1.0.2-release.apk", second.release.apkAsset?.name)
    }

    @Test
    fun publicRepoRateLimit403_fallsBackToWebReleaseAndDownloadsApkWithSha256() = runTest {
        val client = GitHubReleaseClient(apiBaseUrl = baseUrl, webBaseUrl = baseUrl, requireHttps = false)
        val result = client.fetchLatestReleaseWithCache(
            repoSlug = "seuuung/RateLimited-app",
            token = null,
            cachedEtag = null,
            cachedJson = null
        )

        assertTrue(result.fromWebFallback)
        assertEquals("v1.0.6", result.release.tagName)
        val asset = result.release.apkAsset
        assertNotNull(asset)
        assertEquals("MultiClone-v1.0.6-release.apk", asset!!.name)
        assertEquals(sha256Hex(sampleApkBytes), asset.sha256Digest)

        val outFile = File(tempFolder.root, "fallback.apk")
        client.downloadReleaseApk(
            asset = asset,
            token = null,
            destinationFile = outFile,
            onProgress = {}
        )
        assertTrue(outFile.exists())
        assertEquals(sampleApkBytes.size.toLong(), outFile.length())
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun buildMinimalZipBytes(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write("test-apk-content".toByteArray())
            zos.closeEntry()
        }
        return baos.toByteArray()
    }
}
