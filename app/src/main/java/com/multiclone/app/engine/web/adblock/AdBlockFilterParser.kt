package com.multiclone.app.engine.web.adblock

import java.io.BufferedReader
import java.io.Reader

data class ParsedFilterRules(
    val blockedDomains: Set<String>,
    val exceptionDomains: Set<String>,
    val genericCosmeticSelectors: Set<String> = emptySet(),
    val siteCosmeticSelectors: Map<String, Set<String>> = emptyMap(),
    val siteScopedBlockedDomains: Map<String, Set<String>> = emptyMap(),
    val domainPathRules: Map<String, Set<String>> = emptyMap()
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

    fun parse(reader: Reader, includeGenericCosmetic: Boolean = false): ParsedFilterRules {
        val blocked = LinkedHashSet<String>()
        val exceptions = LinkedHashSet<String>()
        val genericCosmetics = LinkedHashSet<String>()
        val siteCosmetics = LinkedHashMap<String, LinkedHashSet<String>>()
        val siteScopedBlocked = LinkedHashMap<String, LinkedHashSet<String>>()
        val domainPathRules = LinkedHashMap<String, LinkedHashSet<String>>()

        BufferedReader(reader).useLines { lines ->
            lines.forEach { rawLine ->
                parseLine(
                    rawLine = rawLine,
                    blockedOut = blocked,
                    exceptionsOut = exceptions,
                    genericCosmeticOut = if (includeGenericCosmetic) genericCosmetics else null,
                    siteCosmeticOut = siteCosmetics,
                    siteScopedBlockedOut = siteScopedBlocked,
                    domainPathRulesOut = domainPathRules
                )
            }
        }
        return ParsedFilterRules(
            blockedDomains = blocked,
            exceptionDomains = exceptions,
            genericCosmeticSelectors = genericCosmetics,
            siteCosmeticSelectors = siteCosmetics,
            siteScopedBlockedDomains = siteScopedBlocked,
            domainPathRules = domainPathRules
        )
    }

    fun parseLine(
        rawLine: String,
        blockedOut: MutableSet<String>,
        exceptionsOut: MutableSet<String>,
        genericCosmeticOut: MutableSet<String>? = null,
        siteCosmeticOut: MutableMap<String, LinkedHashSet<String>>? = null,
        siteScopedBlockedOut: MutableMap<String, LinkedHashSet<String>>? = null,
        domainPathRulesOut: MutableMap<String, LinkedHashSet<String>>? = null
    ) {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.startsWith("!") || trimmed.startsWith("[")) return

        // 화장(CSS) 필터 파싱: ##selector 또는 domain1.com,domain2.com##selector
        val cosmeticIdx = trimmed.indexOf("##")
        if (cosmeticIdx >= 0) {
            // 예외 화장 규칙(#@#), 확장 문법(#?#, #$#, ##+js)은 제외
            if (trimmed.contains("#@#") || trimmed.contains("#?#") || trimmed.contains("#$#")) {
                return
            }
            val domainsPart = trimmed.substring(0, cosmeticIdx).trim()
            val selector = trimmed.substring(cosmeticIdx + 2).trim()
            if (!isSafeCssSelector(selector)) return

            if (domainsPart.isEmpty()) {
                genericCosmeticOut?.add(selector)
            } else if (siteCosmeticOut != null) {
                // 부정 도메인(~example.com)이 섞인 복합 규칙은 오탐 방지를 위해 건너뜀
                val rawDomains = domainsPart.split(',')
                if (rawDomains.any { it.trim().startsWith("~") }) return
                for (rawDomain in rawDomains) {
                    val normalized = normalizeHost(rawDomain) ?: continue
                    val bucket = siteCosmeticOut.getOrPut(normalized) { LinkedHashSet() }
                    if (bucket.size < MAX_COSMETIC_SELECTORS_PER_DOMAIN) {
                        bucket.add(selector)
                    }
                }
            }
            return
        }

        if (trimmed.startsWith("#") || trimmed.startsWith("/")) return
        if (trimmed.contains("#@#") || trimmed.contains("#?#") || trimmed.contains("#$#")) return

        // Adblock 예외 규칙: @@||example.com^ 또는 @@||example.com^$...
        if (trimmed.startsWith("@@||")) {
            extractAdblockDomain(trimmed.removePrefix("@@||"))?.let { exceptionsOut.add(it) }
            return
        }

        // Adblock 차단 규칙: ||example.com^, ||example.com^$domain=a.com|b.com, ||example.com/ads/
        if (trimmed.startsWith("||")) {
            parseAdblockBlockRule(
                afterPrefix = trimmed.removePrefix("||"),
                blockedOut = blockedOut,
                siteScopedBlockedOut = siteScopedBlockedOut,
                domainPathRulesOut = domainPathRulesOut
            )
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

    private fun parseAdblockBlockRule(
        afterPrefix: String,
        blockedOut: MutableSet<String>,
        siteScopedBlockedOut: MutableMap<String, LinkedHashSet<String>>?,
        domainPathRulesOut: MutableMap<String, LinkedHashSet<String>>?
    ) {
        val dollarIdx = afterPrefix.indexOf('$')
        val patternPart = if (dollarIdx >= 0) afterPrefix.substring(0, dollarIdx) else afterPrefix
        val optionsPart = if (dollarIdx >= 0) afterPrefix.substring(dollarIdx + 1) else ""

        // denyallow / redirect / csp 등 특수 옵션은 오탐 방지를 위해 건너뜀
        if (optionsPart.contains("denyallow=", ignoreCase = true) ||
            optionsPart.contains("redirect", ignoreCase = true) ||
            optionsPart.contains("csp=", ignoreCase = true) ||
            optionsPart.contains("badfilter", ignoreCase = true)
        ) {
            return
        }

        val scopedDomains = extractPositiveScopedDomains(optionsPart)
        if (optionsPart.contains("domain=", ignoreCase = true) && scopedDomains == null) {
            // 부정 도메인(~example.com)이 포함된 복합 규칙은 과차단 방지를 위해 제외
            return
        }

        // 1) 순수 도메인 규칙: example.com^ 또는 example.com$...
        if (patternPart.endsWith("^") || (dollarIdx >= 0 && !patternPart.contains('/') && !patternPart.contains('^'))) {
            val hostCandidate = patternPart.removeSuffix("^")
            if (hostCandidate.contains('/') || hostCandidate.contains('*') || hostCandidate.contains(':')) {
                return
            }
            val targetHost = normalizeHost(hostCandidate) ?: return
            if (scopedDomains == null) {
                blockedOut.add(targetHost)
            } else if (siteScopedBlockedOut != null) {
                for (pageDomain in scopedDomains) {
                    val bucket = siteScopedBlockedOut.getOrPut(pageDomain) { LinkedHashSet() }
                    if (bucket.size < MAX_SCOPED_DOMAINS_PER_SITE) {
                        bucket.add(targetHost)
                    }
                }
            }
            return
        }

        // 2) 고정 접두 경로 규칙: example.com/ads/ 또는 example.com/popup.js (와일드카드 없는 명확한 경로만)
        if (domainPathRulesOut != null && scopedDomains == null && !patternPart.contains('*')) {
            val slashIdx = patternPart.indexOf('/')
            if (slashIdx <= 0) return
            val hostPart = patternPart.substring(0, slashIdx)
            if (hostPart.contains(':') || hostPart.contains('^')) return
            val targetHost = normalizeHost(hostPart) ?: return
            val rawPath = patternPart.substring(slashIdx).removeSuffix("^").lowercase()
            if (rawPath.length < MIN_PATH_PREFIX_LENGTH || rawPath.length > MAX_PATH_PREFIX_LENGTH) return
            if (rawPath == "/" || rawPath.contains('^')) return
            val bucket = domainPathRulesOut.getOrPut(targetHost) { LinkedHashSet() }
            if (bucket.size < MAX_PATH_RULES_PER_HOST) {
                bucket.add(rawPath)
            }
        }
    }

    private fun extractPositiveScopedDomains(optionsPart: String): List<String>? {
        if (optionsPart.isEmpty()) return null
        val options = optionsPart.split(',')
        for (opt in options) {
            val trimmedOpt = opt.trim()
            if (trimmedOpt.startsWith("domain=", ignoreCase = true)) {
                val rawList = trimmedOpt.substring(7).split('|')
                if (rawList.isEmpty()) return null
                val domains = ArrayList<String>(rawList.size)
                for (raw in rawList) {
                    val item = raw.trim()
                    if (item.isEmpty()) continue
                    if (item.startsWith("~")) return null
                    val normalized = normalizeHost(item) ?: return null
                    domains.add(normalized)
                }
                return domains.takeIf { it.isNotEmpty() }
            }
        }
        return null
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

    private const val MAX_COSMETIC_SELECTORS_PER_DOMAIN = 100
    private const val MAX_SCOPED_DOMAINS_PER_SITE = 100
    private const val MAX_PATH_RULES_PER_HOST = 40
    private const val MIN_PATH_PREFIX_LENGTH = 4
    private const val MAX_PATH_PREFIX_LENGTH = 96

    fun isSafeCssSelector(selector: String): Boolean {
        val trimmed = selector.trim()
        if (trimmed.isEmpty() || trimmed.length > 180) return false
        if (trimmed.startsWith("+js(") || trimmed.startsWith("^")) return false

        // CSS 구문 탈출·스크립트 주입·비표준 확장 문법 차단 (자식 결합자 '>'는 허용)
        val forbiddenTokens = arrayOf(
            "{", "}", ";", "<", "\\", "@import", "url(", "expression(",
            ":has-text(", ":-abp-", ":xpath(", ":style(", ":remove(",
            ":upward(", ":matches-css(", ":matches-path(", ":min-text-length("
        )
        val lower = trimmed.lowercase()
        for (token in forbiddenTokens) {
            if (lower.contains(token)) return false
        }
        return true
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
        if (url.isNullOrEmpty()) return null
        val len = url.length
        var start = 0
        while (start < len && url[start] <= ' ') start++
        var end = len
        while (end > start && url[end - 1] <= ' ') end--
        if (end - start < 8) return null

        val hostStart = when {
            url.regionMatches(start, "https://", 0, 8, ignoreCase = true) -> start + 8
            url.regionMatches(start, "http://", 0, 7, ignoreCase = true) -> start + 7
            else -> return null
        }

        // '/', '?', '#', ':'(포트), '@'(userinfo)까지 스캔 (URI 객체 생성·예외 비용 제거)
        var authorityEnd = hostStart
        var userInfoEnd = -1
        while (authorityEnd < end) {
            val c = url[authorityEnd]
            if (c == '/' || c == '?' || c == '#') break
            if (c == '@') userInfoEnd = authorityEnd
            authorityEnd++
        }

        val effectiveHostStart = if (userInfoEnd >= 0) userInfoEnd + 1 else hostStart
        if (effectiveHostStart >= authorityEnd) return null
        if (url[effectiveHostStart] == '[') return null // IPv6 리터럴 제외

        var hostEnd = effectiveHostStart
        while (hostEnd < authorityEnd && url[hostEnd] != ':') {
            hostEnd++
        }
        while (hostEnd > effectiveHostStart && url[hostEnd - 1] == '.') {
            hostEnd--
        }
        if (hostEnd <= effectiveHostStart) return null

        val rawHost = url.substring(effectiveHostStart, hostEnd).lowercase()
        val host = if (rawHost.startsWith("www.") && rawHost.length > 4) {
            rawHost.substring(4)
        } else {
            rawHost
        }
        if (host.isEmpty() || !host.contains('.') || host in ignoredHosts) return null
        return host
    }
}
