package com.multiclone.app.engine.web

import java.net.URI
import java.net.URLDecoder

/**
 * WebView가 모바일 Chrome과 동일하게 동작하도록 User-Agent 정규화,
 * intent:// 폴백 URL 추출, 다운로드 파일명 정리 등 순수 유틸리티를 제공합니다.
 */
object WebChromeCompatHelper {

    private val webViewMarkerRegex = Regex(";\\s*wv(?=\\))", RegexOption.IGNORE_CASE)
    private val versionTokenRegex = Regex("\\bVersion/\\d+(?:\\.\\d+)*\\s*", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("\\s{2,}")

    /**
     * Android 시스템 WebView 기본 User-Agent에서 '; wv'와 'Version/x.y' 표식을 제거해
     * 모바일 Chrome과 동일한 표준 User-Agent로 정규화합니다.
     */
    fun buildMobileChromeUserAgent(defaultWebViewUa: String): String {
        val cleaned = defaultWebViewUa
            .replace(webViewMarkerRegex, "")
            .replace(versionTokenRegex, "")
            .replace(multiSpaceRegex, " ")
            .trim()
        return cleaned.ifBlank { FALLBACK_MOBILE_CHROME_UA }
    }

    /**
     * 국내 웹 서비스에서 흔한 intent:// 링크에 S.browser_fallback_url이 포함되어 있고
     * 안전한 http/https URL이면 컨테이너 내부에서 열 수 있도록 추출합니다.
     */
    fun extractIntentFallbackUrl(intentUrl: String?): String? {
        val raw = intentUrl?.trim().orEmpty()
        if (!raw.startsWith("intent://", ignoreCase = true)) return null
        val marker = "S.browser_fallback_url="
        val idx = raw.indexOf(marker)
        if (idx < 0) return null

        val valueStart = idx + marker.length
        val valueEnd = raw.indexOf(';', startIndex = valueStart).let { if (it < 0) raw.length else it }
        val encoded = raw.substring(valueStart, valueEnd).trim()
        if (encoded.isEmpty()) return null

        val decoded = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrElse { encoded }.trim()
        val lower = decoded.lowercase()
        return if (lower.startsWith("https://") || lower.startsWith("http://")) decoded else null
    }

    /**
     * 다운로드 파일명에서 경로 이탈 문자·제어 문자를 제거해 안전한 파일명으로 정리합니다.
     */
    fun sanitizeDownloadFileName(rawName: String?, fallbackUrl: String): String {
        val fromHeader = rawName?.trim()?.substringAfterLast('/')?.substringAfterLast('\\')
        val candidate = if (!fromHeader.isNullOrBlank()) {
            fromHeader
        } else {
            runCatching {
                val path = URI(fallbackUrl).path.orEmpty()
                path.substringAfterLast('/').takeIf { it.isNotBlank() }
            }.getOrNull() ?: "download_file"
        }

        val sanitized = candidate
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim('.')
            .trim()
            .take(120)

        return sanitized.ifBlank { "download_file" }
    }

    private const val FALLBACK_MOBILE_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
}
