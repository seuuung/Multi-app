package com.multiclone.app.engine.web.adblock

import java.io.BufferedReader
import java.io.Reader
import java.net.URI

data class ParsedFilterRules(
    val blockedDomains: Set<String>,
    val exceptionDomains: Set<String>
)

/**
 * Hosts 파일(0.0.0.0 domain) 및 AdGuard/EasyList 도메인 규칙(||domain^, @@||domain^)을
 * 고속 도메인 매칭용 집합으로 파싱합니다.
 */
object AdBlockFilterParser {

    private val hostnameRegex = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$")
    private val ignoredHosts = setOf(
        "localhost",
        "localhost.localdomain",
        "local",
        "broadcasthost",
        "ip6-localhost",
        "ip6-loopback",
        "ip6-localnet",
        "ip6-mcastprefix",
        "ip6-allnodes",
        "ip6-allrouters",
        "0.0.0.0",
        "127.0.0.1"
    )

    fun parse(reader: Reader): ParsedFilterRules {
        val blocked = LinkedHashSet<String>()
        val exceptions = LinkedHashSet<String>()

        BufferedReader(reader).useLines { lines ->
            lines.forEach { rawLine ->
                parseLine(rawLine, blocked, exceptions)
            }
        }
        return ParsedFilterRules(
            blockedDomains = blocked,
            exceptionDomains = exceptions
        )
    }

    fun parseLine(
        rawLine: String,
        blockedOut: MutableSet<String>,
        exceptionsOut: MutableSet<String>
    ) {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.startsWith("!") || trimmed.startsWith("#") || trimmed.startsWith("[")) return

        // 화장(CSS) 필터나 정규식 필터는 도메인 차단 목록에서 제외
        if (trimmed.contains("##") || trimmed.contains("#@#") || trimmed.contains("#?#") ||
            trimmed.startsWith("/")
        ) {
            return
        }

        // Adblock 예외 규칙: @@||example.com^ 또는 @@||example.com^$...
        if (trimmed.startsWith("@@||")) {
            extractAdblockDomain(trimmed.removePrefix("@@||"))?.let { exceptionsOut.add(it) }
            return
        }

        // Adblock 차단 규칙: ||example.com^ 또는 ||example.com^$third-party
        if (trimmed.startsWith("||")) {
            extractAdblockDomain(trimmed.removePrefix("||"))?.let { blockedOut.add(it) }
            return
        }

        // 일반 예외 규칙 무시
        if (trimmed.startsWith("@@")) return

        // 인라인 주석 제거 후 Hosts 형식 또는 단순 도메인 행 처리
        val withoutComment = trimmed.substringBefore('#').trim()
        if (withoutComment.isEmpty()) return

        val tokens = withoutComment.split(Regex("\\s+"))
        when {
            tokens.size >= 2 && (tokens[0] == "0.0.0.0" || tokens[0] == "127.0.0.1" || tokens[0] == "::" || tokens[0] == "::1") -> {
                for (i in 1 until tokens.size) {
                    normalizeHost(tokens[i])?.let { blockedOut.add(it) }
                }
            }
            tokens.size == 1 -> {
                normalizeHost(tokens[0])?.let { blockedOut.add(it) }
            }
        }
    }

    private fun extractAdblockDomain(afterPrefix: String): String? {
        // 경로(/), 와일드카드(*)가 포함된 세부 URL 패턴은 도메인 전체 차단으로 오탐되지 않게 제외
        val separatorIndex = afterPrefix.indexOfAny(charArrayOf('^', '$'))
        if (separatorIndex <= 0) return null

        val candidate = afterPrefix.substring(0, separatorIndex)
        if (candidate.contains('/') || candidate.contains('*') || candidate.contains(':')) {
            return null
        }

        val remainder = afterPrefix.substring(separatorIndex)
        // 경로 뒤에 추가 패턴이 붙는 경우(||example.com/ads.js 등)는 제외, ^ 또는 ^$옵션만 허용
        if (remainder.startsWith("^")) {
            val afterCaret = remainder.removePrefix("^")
            if (afterCaret.isNotEmpty() && !afterCaret.startsWith("$")) {
                return null
            }
            // $important, $third-party 등은 허용하되 domain= 특정 사이트 한정 규칙은 과차단 방지를 위해 제외
            if (afterCaret.contains("domain=", ignoreCase = true) ||
                afterCaret.contains("denyallow=", ignoreCase = true)
            ) {
                return null
            }
        }

        return normalizeHost(candidate)
    }

    fun normalizeHost(raw: String?): String? {
        val cleaned = raw?.trim()?.lowercase()?.trimEnd('.') ?: return null
        if (cleaned.isEmpty() || cleaned in ignoredHosts) return null
        val withoutWww = cleaned.removePrefix("www.")
        if (withoutWww.isEmpty() || withoutWww in ignoredHosts) return null
        if (!hostnameRegex.matches(withoutWww)) return null
        return withoutWww
    }

    fun extractHost(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        return runCatching {
            val uri = URI(trimmed)
            normalizeHost(uri.host)
        }.getOrNull()
    }
}
