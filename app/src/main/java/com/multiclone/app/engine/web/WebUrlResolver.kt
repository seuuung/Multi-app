package com.multiclone.app.engine.web

import java.net.URLEncoder

/**
 * 웹 컨테이너 주소창 입력값을 URL 직접 이동 또는 검색 쿼리 URL로 안전하게 변환합니다.
 * 보안상 javascript:, file:, content: 등 비허용 스킴은 실행하지 않고 검색어로 안전 처리합니다.
 */
object WebUrlResolver {

    private val domainRegex = Regex(
        pattern = "^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(:\\d{1,5})?(/.*)?$"
    )

    fun resolveInput(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val lower = trimmed.lowercase()
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return trimmed
        }

        // 위험 스킴(javascript:, file:, content:, intent: 등)은 절대 직접 로드하지 않고 검색어로 처리
        val hasUnsupportedScheme = trimmed.contains("://") ||
            lower.startsWith("javascript:") ||
            lower.startsWith("data:") ||
            lower.startsWith("file:") ||
            lower.startsWith("content:") ||
            lower.startsWith("intent:")

        if (!hasUnsupportedScheme && !trimmed.contains(" ") && domainRegex.matches(trimmed)) {
            return "https://$trimmed"
        }

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return "https://www.google.com/search?q=$encoded"
    }
}
