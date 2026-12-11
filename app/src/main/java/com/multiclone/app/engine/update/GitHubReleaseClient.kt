package com.multiclone.app.engine.update

import com.multiclone.app.domain.model.GitHubReleaseInfo
import com.multiclone.app.domain.model.ReleaseAssetInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class GitHubUpdateException(message: String, val httpStatus: Int? = null) : IOException(message)

data class ReleaseFetchResult(
    val release: GitHubReleaseInfo,
    val etag: String? = null,
    val rawJson: String? = null,
    val fromCache304: Boolean = false,
    val fromWebFallback: Boolean = false
)

/**
 * GitHub Releases API를 통해 공개 및 비공개 저장소의 최신 릴리스 정보를 조회하고,
 * 비공개 저장소 리다이렉트 규격(1단계 API 인증 -> 2단계 임시 URL 무인증 스트리밍)에 맞춰 APK를 다운로드합니다.
 * - ETag(If-None-Match) 조건부 요청으로 304 응답 시 API 호출 제한을 소모하지 않습니다.
 * - 공개 저장소에서 403/429 API 호출 제한이 걸리면 github.com 공개 릴리스 웹 경로로 자동 폴백합니다.
 */
class GitHubReleaseClient(
    private val apiBaseUrl: String = "https://api.github.com",
    private val webBaseUrl: String = "https://github.com",
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 30_000,
    private val requireHttps: Boolean = apiBaseUrl.startsWith("https://", ignoreCase = true)
) {

    suspend fun fetchLatestRelease(
        repoSlug: String,
        token: String?
    ): GitHubReleaseInfo {
        return fetchLatestReleaseWithCache(
            repoSlug = repoSlug,
            token = token,
            cachedEtag = null,
            cachedJson = null
        ).release
    }

    suspend fun fetchLatestReleaseWithCache(
        repoSlug: String,
        token: String?,
        cachedEtag: String?,
        cachedJson: String?
    ): ReleaseFetchResult = withContext(Dispatchers.IO) {
        val normalizedSlug = repoSlug.trim().trim('/')
        require(normalizedSlug.count { it == '/' } == 1) {
            "저장소 형식이 올바르지 않습니다. '소유자/저장소명' 형식으로 입력해 주세요."
        }

        val endpoint = "${apiBaseUrl.trimEnd('/')}/repos/$normalizedSlug/releases/latest"
        val conn = openConnection(endpoint)
        try {
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            conn.setRequestProperty("User-Agent", USER_AGENT)
            if (!token.isNullOrBlank()) {
                conn.setRequestProperty("Authorization", "Bearer ${token.trim()}")
            }
            if (!cachedEtag.isNullOrBlank() && !cachedJson.isNullOrBlank()) {
                conn.setRequestProperty("If-None-Match", cachedEtag.trim())
            }

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED && !cachedJson.isNullOrBlank()) {
                return@withContext ReleaseFetchResult(
                    release = parseReleaseJson(cachedJson),
                    etag = cachedEtag,
                    rawJson = cachedJson,
                    fromCache304 = true
                )
            }
            if (code == HttpURLConnection.HTTP_OK) {
                val bodyText = conn.inputStream.bufferedReader().use { it.readText() }
                val newEtag = conn.getHeaderField("ETag")?.trim()
                return@withContext ReleaseFetchResult(
                    release = parseReleaseJson(bodyText),
                    etag = newEtag,
                    rawJson = bodyText,
                    fromCache304 = false
                )
            }

            val errorBody = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val isRateLimitedPublic = token.isNullOrBlank() &&
                (code == HttpURLConnection.HTTP_FORBIDDEN || code == 429)
            if (isRateLimitedPublic) {
                val fallback = runCatching {
                    fetchLatestReleaseFromPublicWeb(normalizedSlug)
                }.getOrNull()
                if (fallback != null) {
                    return@withContext ReleaseFetchResult(
                        release = fallback,
                        etag = null,
                        rawJson = null,
                        fromWebFallback = true
                    )
                }
            }

            throw mapHttpError(code, hasToken = !token.isNullOrBlank(), errorBody = errorBody)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 공개 저장소에서 GitHub API 호출 제한(403/429)에 걸렸을 때
     * API 할당량을 쓰지 않는 공개 웹 릴리스 리다이렉트(/releases/latest -> /releases/tag/vX.Y.Z)
     * 및 expanded_assets HTML 조각에서 APK 다운로드 정보를 조회합니다.
     */
    private fun fetchLatestReleaseFromPublicWeb(normalizedSlug: String): GitHubReleaseInfo {
        val cleanWebBase = webBaseUrl.trimEnd('/')
        val latestUrl = "$cleanWebBase/$normalizedSlug/releases/latest"
        enforceTransportSecurity(latestUrl)

        val tagName = resolveLatestTagFromWebRedirect(latestUrl)
            ?: throw GitHubUpdateException("공개 웹 릴리스에서 최신 태그를 찾지 못했습니다.")

        val expandedAssetsUrl = "$cleanWebBase/$normalizedSlug/releases/expanded_assets/$tagName"
        enforceTransportSecurity(expandedAssetsUrl)
        val html = fetchTextFromWeb(expandedAssetsUrl)
        val apkAsset = parseApkAssetFromExpandedAssetsHtml(
            html = html,
            webBase = cleanWebBase,
            normalizedSlug = normalizedSlug,
            tagName = tagName
        )

        return GitHubReleaseInfo(
            tagName = tagName,
            versionName = ReleaseVersionComparator.normalizeTag(tagName),
            title = "MultiClone $tagName",
            body = "GitHub API 호출 제한으로 공개 릴리스 웹 경로를 통해 최신 버전을 확인했습니다.",
            publishedAt = "",
            htmlUrl = "$cleanWebBase/$normalizedSlug/releases/tag/$tagName",
            apkAsset = apkAsset
        )
    }

    private fun resolveLatestTagFromWebRedirect(latestUrl: String): String? {
        val conn = openConnection(latestUrl)
        try {
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "text/html")
            conn.setRequestProperty("User-Agent", USER_AGENT)
            val code = conn.responseCode
            if (code !in setOf(301, 302, 303, 307, 308)) return null
            val rawLocation = conn.getHeaderField("Location")?.trim() ?: return null
            val location = if (rawLocation.startsWith("/")) {
                "${webBaseUrl.trimEnd('/')}$rawLocation"
            } else {
                rawLocation
            }
            enforceTransportSecurity(location)
            val tagMarker = "/releases/tag/"
            val idx = location.indexOf(tagMarker)
            if (idx < 0) return null
            return location.substring(idx + tagMarker.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
                .takeIf { it.isNotBlank() }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchTextFromWeb(url: String): String {
        val conn = openConnection(url)
        try {
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Accept", "text/html")
            conn.setRequestProperty("User-Agent", USER_AGENT)
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw GitHubUpdateException("공개 릴리스 목록 조회 실패 (HTTP $code)", code)
            }
            if (requireHttps && !conn.url.protocol.equals("https", ignoreCase = true)) {
                throw GitHubUpdateException("보안 정책상 HTTPS가 아닌 리다이렉트는 허용되지 않습니다.")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseApkAssetFromExpandedAssetsHtml(
        html: String,
        webBase: String,
        normalizedSlug: String,
        tagName: String
    ): ReleaseAssetInfo? {
        val escapedSlug = Regex.escape(normalizedSlug)
        val escapedTag = Regex.escape(tagName)
        val linkRegex = Regex(
            """href="(/$escapedSlug/releases/download/$escapedTag/([^"?#]+\.apk))"""",
            RegexOption.IGNORE_CASE
        )
        val matches = linkRegex.findAll(html).toList()
        if (matches.isEmpty()) return null

        val bestMatch = matches.sortedByDescending { m ->
            val fileName = m.groupValues[2]
            when {
                fileName.contains("release", ignoreCase = true) -> 2
                fileName.contains("universal", ignoreCase = true) -> 1
                else -> 0
            }
        }.first()

        val relativePath = bestMatch.groupValues[1]
        val fileName = bestMatch.groupValues[2]
        val nearbyEnd = (bestMatch.range.last + 1200).coerceAtMost(html.length)
        val nearbySlice = html.substring(bestMatch.range.first, nearbyEnd)
        val sha256 = Regex("""sha256:([0-9a-fA-F]{64})""").find(nearbySlice)?.groupValues?.get(1)

        return ReleaseAssetInfo(
            id = 0L,
            name = fileName,
            sizeBytes = 0L,
            apiUrl = "",
            browserDownloadUrl = "${webBase.trimEnd('/')}$relativePath",
            sha256Digest = sha256
        )
    }

    /**
     * 비공개 저장소에서도 동작하는 2단계 APK 다운로드:
     * 1) asset.apiUrl에 Accept: application/octet-stream + Bearer 토큰으로 요청(자동 리다이렉트 비활성화)
     * 2) 3xx 응답의 Location(임시 서명 URL)으로 Authorization 헤더 없이 스트리밍 다운로드
     */
    suspend fun downloadReleaseApk(
        asset: ReleaseAssetInfo,
        token: String?,
        destinationFile: File,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        destinationFile.parentFile?.mkdirs()
        val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.part")
        if (tempFile.exists()) tempFile.delete()

        val initialUrl = asset.apiUrl.ifBlank { asset.browserDownloadUrl }
        enforceTransportSecurity(initialUrl)
        val firstConn = openConnection(initialUrl)
        try {
            firstConn.requestMethod = "GET"
            firstConn.instanceFollowRedirects = false
            firstConn.setRequestProperty("Accept", "application/octet-stream")
            firstConn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            firstConn.setRequestProperty("User-Agent", USER_AGENT)
            if (!token.isNullOrBlank()) {
                firstConn.setRequestProperty("Authorization", "Bearer ${token.trim()}")
            }

            val firstCode = firstConn.responseCode
            when (firstCode) {
                HttpURLConnection.HTTP_MOVED_PERM,
                HttpURLConnection.HTTP_MOVED_TEMP,
                HttpURLConnection.HTTP_SEE_OTHER,
                307,
                308 -> {
                    val redirectLocation = firstConn.getHeaderField("Location")
                        ?: throw GitHubUpdateException("다운로드 리다이렉트 주소를 받지 못했습니다.", firstCode)
                    enforceTransportSecurity(redirectLocation)
                    firstConn.disconnect()
                    downloadFromDirectUrl(redirectLocation, asset.sizeBytes, tempFile, onProgress)
                }

                HttpURLConnection.HTTP_OK -> {
                    val expectedLength = firstConn.contentLengthLong.takeIf { it > 0L } ?: asset.sizeBytes
                    streamToFile(firstConn, expectedLength, tempFile, onProgress)
                }

                else -> {
                    val errorBody = firstConn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw mapHttpError(firstCode, hasToken = !token.isNullOrBlank(), errorBody = errorBody)
                }
            }
        } catch (e: Throwable) {
            runCatching { tempFile.delete() }
            throw e
        } finally {
            firstConn.disconnect()
        }

        validateDownloadedApk(tempFile, asset.sizeBytes, asset.sha256Digest)
        if (destinationFile.exists()) destinationFile.delete()
        if (!tempFile.renameTo(destinationFile)) {
            tempFile.copyTo(destinationFile, overwrite = true)
            tempFile.delete()
        }
        destinationFile
    }

    private fun downloadFromDirectUrl(
        directUrl: String,
        expectedSizeBytes: Long,
        targetFile: File,
        onProgress: (Float) -> Unit
    ) {
        val conn = openConnection(directUrl)
        try {
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            // 임시 서명 URL(S3 등)에는 Authorization 헤더를 절대 첨부하지 않음

            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw GitHubUpdateException("APK 파일 다운로드에 실패했습니다. (HTTP $code)", code)
            }
            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: expectedSizeBytes
            streamToFile(conn, totalBytes, targetFile, onProgress)
        } finally {
            conn.disconnect()
        }
    }

    private fun streamToFile(
        conn: HttpURLConnection,
        totalBytes: Long,
        targetFile: File,
        onProgress: (Float) -> Unit
    ) {
        var downloaded = 0L
        val buffer = ByteArray(32 * 1024)
        conn.inputStream.use { input ->
            FileOutputStream(targetFile).use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (totalBytes > 0L) {
                        onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                    }
                }
                output.flush()
            }
        }
        onProgress(1f)
    }

    private fun validateDownloadedApk(
        file: File,
        expectedSizeBytes: Long,
        expectedSha256Hex: String?
    ) {
        if (!file.exists() || file.length() < 4L) {
            throw GitHubUpdateException("다운로드된 APK 파일이 비어 있습니다.")
        }
        if (expectedSizeBytes > 0L && file.length() != expectedSizeBytes) {
            throw GitHubUpdateException(
                "다운로드된 파일 크기가 일치하지 않습니다. (기대: ${expectedSizeBytes}B, 실제: ${file.length()}B)"
            )
        }
        val magic = ByteArray(4)
        file.inputStream().use { it.read(magic) }
        val isZip = magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
        if (!isZip) {
            throw GitHubUpdateException("다운로드된 파일이 유효한 APK(ZIP) 형식이 아닙니다.")
        }
        if (!expectedSha256Hex.isNullOrBlank()) {
            val actualSha256 = computeSha256Hex(file)
            if (!actualSha256.equals(expectedSha256Hex, ignoreCase = true)) {
                throw GitHubUpdateException("다운로드된 APK의 SHA-256 무결성 검증에 실패했습니다.")
            }
        }
    }

    private fun enforceTransportSecurity(urlString: String) {
        if (!requireHttps) return
        if (!urlString.trim().startsWith("https://", ignoreCase = true)) {
            throw GitHubUpdateException("보안 정책상 HTTPS가 아닌 다운로드 주소는 허용되지 않습니다.")
        }
    }

    private fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun parseReleaseJson(jsonText: String): GitHubReleaseInfo {
        val root = JSONObject(jsonText)
        val tagName = root.optString("tag_name").trim()
        val title = root.optString("name").trim().ifBlank { tagName }
        val body = root.optString("body").trim()
        val publishedAt = root.optString("published_at").trim()
        val htmlUrl = root.optString("html_url").trim()
        val assets = parseAssets(root.optJSONArray("assets"))

        val preferredApk = assets
            .filter { it.name.endsWith(".apk", ignoreCase = true) }
            .sortedByDescending { asset ->
                when {
                    asset.name.contains("release", ignoreCase = true) -> 2
                    asset.name.contains("universal", ignoreCase = true) -> 1
                    else -> 0
                }
            }
            .firstOrNull()

        return GitHubReleaseInfo(
            tagName = tagName,
            versionName = ReleaseVersionComparator.normalizeTag(tagName),
            title = title,
            body = body,
            publishedAt = publishedAt,
            htmlUrl = htmlUrl,
            apkAsset = preferredApk
        )
    }

    private fun parseAssets(array: JSONArray?): List<ReleaseAssetInfo> {
        if (array == null) return emptyList()
        val list = ArrayList<ReleaseAssetInfo>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawDigest = obj.optString("digest").trim()
            val sha256 = if (rawDigest.startsWith("sha256:", ignoreCase = true)) {
                rawDigest.substringAfter(":").trim().takeIf { it.length == 64 }
            } else {
                null
            }
            list.add(
                ReleaseAssetInfo(
                    id = obj.optLong("id", 0L),
                    name = obj.optString("name"),
                    sizeBytes = obj.optLong("size", 0L),
                    apiUrl = obj.optString("url"),
                    browserDownloadUrl = obj.optString("browser_download_url"),
                    sha256Digest = sha256
                )
            )
        }
        return list
    }

    private fun mapHttpError(code: Int, hasToken: Boolean, errorBody: String): GitHubUpdateException {
        val msg = when (code) {
            HttpURLConnection.HTTP_UNAUTHORIZED ->
                "GitHub 토큰 인증에 실패했습니다(401). 토큰이 유효하거나 만료되지 않았는지 확인해 주세요."
            HttpURLConnection.HTTP_FORBIDDEN ->
                "GitHub API 접근이 거부되었습니다(403). 토큰의 Contents(Read-only) 권한 또는 API 호출 제한을 확인해 주세요."
            HttpURLConnection.HTTP_NOT_FOUND ->
                if (!hasToken) {
                    "릴리스 또는 저장소를 찾을 수 없습니다(404). 비공개 저장소라면 GitHub 토큰을 입력하거나, 아직 발행된 Release가 있는지 확인해 주세요."
                } else {
                    "최신 릴리스를 찾을 수 없습니다(404). 저장소 경로(owner/repo), 토큰 대상 저장소 권한, 또는 발행된 Release 존재 여부를 확인해 주세요."
                }
            else -> "GitHub API 요청에 실패했습니다. (HTTP $code)"
        }
        val detail = if (errorBody.isNotBlank()) " [$errorBody]".take(180) else ""
        return GitHubUpdateException(msg + detail, code)
    }

    private fun openConnection(url: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
        }
    }

    companion object {
        private const val USER_AGENT = "MultiClone-Android-Updater"
    }
}
