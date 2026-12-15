package com.multiclone.app.engine.web.adblock

import java.util.concurrent.ConcurrentHashMap

/**
 * 도메인 계층(서브도메인 → 상위 도메인)을 순회해 고속으로 광고 요청 차단 여부를 판정합니다.
 * 메인 프레임 문서 탐색과 사용자 예외 허용 사이트는 절대 차단하지 않습니다.
 */
class AdBlockRuleMatcher(
    val blockedDomains: Set<String>,
    val exceptionDomains: Set<String> = emptySet(),
    val genericCosmeticSelectors: Set<String> = emptySet(),
    val siteCosmeticSelectors: Map<String, Set<String>> = emptyMap(),
    val siteScopedBlockedDomains: Map<String, Set<String>> = emptyMap(),
    val domainPathRules: Map<String, Set<String>> = emptyMap()
) {
    private val requestHostBlockCache = ConcurrentHashMap<String, Boolean>()

    fun shouldBlockRequest(
        requestUrl: String,
        pageUrl: String?,
        isMainFrame: Boolean,
        enabled: Boolean,
        userAllowlistedHosts: Set<String>
    ): Boolean {
        if (!enabled || isMainFrame) return false
        if (blockedDomains.isEmpty() && siteScopedBlockedDomains.isEmpty() && domainPathRules.isEmpty()) {
            return false
        }

        val pageHost = AdBlockFilterParser.extractHost(pageUrl)
        if (userAllowlistedHosts.isNotEmpty() && pageHost != null &&
            matchesDomainOrParent(pageHost, userAllowlistedHosts)
        ) {
            return false
        }

        val requestHost = AdBlockFilterParser.extractHost(requestUrl) ?: return false
        if (isRequestHostBlocked(requestHost)) return true
        if (pageHost != null && matchesSiteScopedDomain(pageHost, requestHost)) return true
        if (matchesDomainPathRule(requestHost, requestUrl)) return true
        return false
    }

    /**
     * 페이지 단위로 예외 허용 여부를 이미 판정한 핫패스(shouldInterceptRequest)용 고속 판정기입니다.
     * 동일 요청 호스트의 판정 결과를 경량 캐시로 재사용해 도메인 계층 탐색 비용을 줄입니다.
     */
    fun shouldBlockRequestFast(
        requestUrl: String,
        isPageAllowlisted: Boolean,
        isMainFrame: Boolean,
        enabled: Boolean,
        pageHost: String? = null
    ): Boolean {
        if (!enabled || isMainFrame || isPageAllowlisted) return false
        if (blockedDomains.isEmpty() && siteScopedBlockedDomains.isEmpty() && domainPathRules.isEmpty()) {
            return false
        }
        val requestHost = AdBlockFilterParser.extractHost(requestUrl) ?: return false
        if (isRequestHostBlocked(requestHost)) return true
        if (pageHost != null && matchesSiteScopedDomain(pageHost, requestHost)) return true
        if (matchesDomainPathRule(requestHost, requestUrl)) return true
        return false
    }

    private fun isRequestHostBlocked(requestHost: String): Boolean {
        requestHostBlockCache[requestHost]?.let { return it }
        val blocked = if (exceptionDomains.isNotEmpty() && matchesDomainOrParent(requestHost, exceptionDomains)) {
            false
        } else {
            matchesDomainOrParent(requestHost, blockedDomains)
        }
        if (requestHostBlockCache.size >= MAX_HOST_CACHE_SIZE) {
            requestHostBlockCache.clear()
        }
        requestHostBlockCache[requestHost] = blocked
        return blocked
    }

    /**
     * 메인 프레임 페이지 이동(location.href, 숨김 링크, 302 리다이렉트)이
     * 광고·추적기 도메인 또는 타 도메인 팝언더 중계 패턴으로 향할 때 차단합니다.
     */
    fun shouldBlockNavigation(
        targetUrl: String,
        pageUrl: String?,
        enabled: Boolean,
        userAllowlistedHosts: Set<String>,
        isRedirect: Boolean = false
    ): Boolean {
        if (!enabled) return false
        val targetHost = AdBlockFilterParser.extractHost(targetUrl) ?: return false

        val pageHost = AdBlockFilterParser.extractHost(pageUrl)
        if (pageHost != null && matchesDomainOrParent(pageHost, userAllowlistedHosts)) {
            return false
        }

        if (matchesDomainOrParent(targetHost, exceptionDomains)) {
            return false
        }

        if (matchesDomainOrParent(targetHost, blockedDomains)) {
            return true
        }

        if (pageHost != null && matchesSiteScopedDomain(pageHost, targetHost)) {
            return true
        }

        if (matchesDomainPathRule(targetHost, targetUrl)) {
            return true
        }

        if (isRedirect && isSuspiciousAdRedirectUrl(targetUrl, pageUrl)) {
            return true
        }

        return false
    }

    /**
     * 동영상 플레이어 클릭 시 발생하는 window.open() 및 위장 앵커 클릭재킹 팝언더 창을 차단합니다.
     * - 비사용자 제스처 팝업 차단
     * - 광고 도메인 팝업 차단
     * - 앵커 클릭(hitTestResult)이더라도 실제 이동 대상 도메인이 앵커 href와 다르거나 광고 리다이렉트 패턴이면 차단
     * - 일반 링크(<a>) 클릭이 아닌 JS window.open()으로 타 도메인으로 튀는 팝언더 차단
     *   (단, 주요 소셜/OAuth 로그인 도메인은 허용)
     */
    fun shouldBlockPopup(
        targetUrl: String,
        pageUrl: String?,
        isUserGesture: Boolean,
        isFromAnchorLink: Boolean,
        enabled: Boolean,
        userAllowlistedHosts: Set<String>,
        anchorExtraUrl: String? = null
    ): Boolean {
        if (!enabled) return false

        val pageHost = AdBlockFilterParser.extractHost(pageUrl)
        if (pageHost != null && matchesDomainOrParent(pageHost, userAllowlistedHosts)) {
            return false
        }

        if (!isUserGesture) return true

        val targetHost = AdBlockFilterParser.extractHost(targetUrl) ?: return true
        if (matchesDomainOrParent(targetHost, exceptionDomains)) {
            return false
        }
        if (matchesDomainOrParent(targetHost, blockedDomains)) {
            return true
        }

        if (pageHost != null && matchesSiteScopedDomain(pageHost, targetHost)) {
            return true
        }

        if (matchesDomainPathRule(targetHost, targetUrl)) {
            return true
        }

        val effectiveIsAnchor = isVerifiedAnchorLink(
            targetHost = targetHost,
            isFromAnchorLink = isFromAnchorLink,
            anchorExtraUrl = anchorExtraUrl
        )

        if (isSuspiciousAdRedirectUrl(targetUrl, pageUrl)) {
            return true
        }

        if (!effectiveIsAnchor && pageHost != null) {
            val sameSite = isSameSiteDomain(pageHost, targetHost)
            val isAuthHost = isLegitimateAuthHost(targetHost)
            if (!sameSite && !isAuthHost) {
                return true
            }
            // 동일 사이트라도 window.open()으로 광고/팝업/외부 중계 경로를 띄우는 경우 차단
            if (sameSite && !isAuthHost && isSuspiciousSameSitePopupUrl(targetUrl)) {
                return true
            }
        }

        return false
    }

    fun isVerifiedAnchorForMainLoad(
        targetUrl: String,
        pageUrl: String?,
        isFromAnchorLink: Boolean,
        anchorExtraUrl: String?
    ): Boolean {
        if (!isFromAnchorLink) return false
        val targetHost = AdBlockFilterParser.extractHost(targetUrl) ?: return false
        if (!isVerifiedAnchorLink(targetHost, true, anchorExtraUrl)) return false
        if (isSuspiciousAdRedirectUrl(targetUrl, pageUrl)) return false
        return true
    }

    private fun isVerifiedAnchorLink(
        targetHost: String,
        isFromAnchorLink: Boolean,
        anchorExtraUrl: String?
    ): Boolean {
        if (!isFromAnchorLink) return false
        if (anchorExtraUrl == null) return true
        val extraHost = AdBlockFilterParser.extractHost(anchorExtraUrl) ?: return false
        return isSameSiteDomain(extraHost, targetHost)
    }

    private fun matchesSiteScopedDomain(pageHost: String, targetHost: String): Boolean {
        if (siteScopedBlockedDomains.isEmpty()) return false
        if (exceptionDomains.isNotEmpty() && matchesDomainOrParent(targetHost, exceptionDomains)) {
            return false
        }
        var currentPage: String? = pageHost
        while (!currentPage.isNullOrEmpty()) {
            val scopedSet = siteScopedBlockedDomains[currentPage]
            if (scopedSet != null && matchesDomainOrParent(targetHost, scopedSet)) {
                return true
            }
            val dotIndex = currentPage.indexOf('.')
            if (dotIndex < 0) break
            val parent = currentPage.substring(dotIndex + 1)
            if (!parent.contains('.')) break
            currentPage = parent
        }
        return false
    }

    private fun matchesDomainPathRule(targetHost: String, fullUrl: String): Boolean {
        if (domainPathRules.isEmpty()) return false
        if (exceptionDomains.isNotEmpty() && matchesDomainOrParent(targetHost, exceptionDomains)) {
            return false
        }
        val path = extractNormalizedPath(fullUrl) ?: return false
        var current: String? = targetHost
        while (!current.isNullOrEmpty()) {
            val prefixes = domainPathRules[current]
            if (prefixes != null) {
                for (prefix in prefixes) {
                    if (path.startsWith(prefix)) return true
                }
            }
            val dotIndex = current.indexOf('.')
            if (dotIndex < 0) break
            val parent = current.substring(dotIndex + 1)
            if (!parent.contains('.')) break
            current = parent
        }
        return false
    }

    private fun extractNormalizedPath(fullUrl: String): String? {
        val schemeEnd = fullUrl.indexOf("://")
        if (schemeEnd < 0) return null
        val pathStart = fullUrl.indexOf('/', schemeEnd + 3)
        if (pathStart < 0) return null
        return fullUrl.substring(pathStart).lowercase()
    }

    fun getSiteOnlyCosmeticSelectors(pageHost: String): List<String> {
        if (siteCosmeticSelectors.isEmpty()) return emptyList()
        val result = LinkedHashSet<String>()
        var current: String? = pageHost
        while (!current.isNullOrEmpty()) {
            siteCosmeticSelectors[current]?.let { result.addAll(it) }
            val dotIndex = current.indexOf('.')
            if (dotIndex < 0) break
            val parent = current.substring(dotIndex + 1)
            if (!parent.contains('.')) break
            current = parent
        }
        return result.toList()
    }

    /**
     * 현재 페이지에 적용할 화장(CSS) 팝업·배너 숨김 선택자 목록을 반환합니다.
     */
    fun getCosmeticSelectorsForPage(
        pageUrl: String?,
        enabled: Boolean,
        userAllowlistedHosts: Set<String>
    ): List<String> {
        if (!enabled) return emptyList()
        val pageHost = AdBlockFilterParser.extractHost(pageUrl) ?: return emptyList()
        if (matchesDomainOrParent(pageHost, userAllowlistedHosts)) return emptyList()

        val result = LinkedHashSet<String>()
        result.addAll(genericCosmeticSelectors)
        result.addAll(getSiteOnlyCosmeticSelectors(pageHost))
        return result.toList()
    }

    companion object {
        private const val MAX_HOST_CACHE_SIZE = 256

        private val LEGITIMATE_POPUP_AUTH_DOMAINS = setOf(
            "accounts.google.com",
            "kauth.kakao.com",
            "nid.naver.com",
            "appleid.apple.com",
            "login.microsoftonline.com",
            "login.live.com",
            "github.com",
            "facebook.com",
            "instagram.com",
            "x.com",
            "twitter.com",
            "paypal.com",
            "pay.naver.com",
            "kakaopay.com"
        )

        private val TWO_LEVEL_PUBLIC_SUFFIXES = setOf(
            "co.kr", "or.kr", "ne.kr", "go.kr", "ac.kr",
            "co.jp", "ne.jp", "or.jp",
            "co.uk", "org.uk", "com.au", "com.br", "com.cn", "com.tw", "com.hk"
        )

        private val SUSPICIOUS_AD_PATH_MARKERS = listOf(
            "/afu.php",
            "/popunder",
            "/clickunder",
            "/adclick",
            "/directlink",
            "/pops/"
        )

        private val SUSPICIOUS_AD_QUERY_MARKERS = listOf(
            "zoneid=",
            "clickid=",
            "subid=",
            "popunder=",
            "adurl=",
            "bannerid="
        )

        private val SUSPICIOUS_SAME_SITE_POPUP_PATHS = listOf(
            "/popup",
            "/pop_",
            "/pop-",
            "/pop.php",
            "/popunder",
            "/ad_popup",
            "/adpopup",
            "/banner_click",
            "/banner/",
            "/ads/",
            "/adclick",
            "/out.php",
            "/go.php",
            "/link.php",
            "/click.php",
            "/afu.php"
        )

        fun isSuspiciousSameSitePopupUrl(targetUrl: String): Boolean {
            val schemeEnd = targetUrl.indexOf("://")
            if (schemeEnd < 0) return false
            val pathStart = targetUrl.indexOf('/', schemeEnd + 3)
            if (pathStart < 0) return false
            val pathOnly = targetUrl.substring(pathStart).substringBefore('?').lowercase()
            return SUSPICIOUS_SAME_SITE_POPUP_PATHS.any { pathOnly.contains(it) }
        }

        fun isLegitimateAuthHost(host: String): Boolean {
            return matchesDomainOrParent(host, LEGITIMATE_POPUP_AUTH_DOMAINS)
        }

        /**
         * 타 도메인(cross-site) 이동이 명백한 팝언더·광고 클릭 중계 패턴인지 보수적으로 판정합니다.
         * 동일 사이트 내부 탐색 및 주요 OAuth/결제 도메인은 절대 차단하지 않습니다.
         */
        fun isSuspiciousAdRedirectUrl(targetUrl: String, pageUrl: String?): Boolean {
            val targetHost = AdBlockFilterParser.extractHost(targetUrl) ?: return false
            val pageHost = AdBlockFilterParser.extractHost(pageUrl) ?: return false
            if (isSameSiteDomain(pageHost, targetHost)) return false
            if (isLegitimateAuthHost(targetHost)) return false

            val lower = targetUrl.lowercase()
            val schemeEnd = lower.indexOf("://")
            if (schemeEnd < 0) return false
            val pathStart = lower.indexOf('/', schemeEnd + 3)
            if (pathStart < 0) return false
            val pathAndQuery = lower.substring(pathStart)
            val queryIdx = pathAndQuery.indexOf('?')
            val path = if (queryIdx >= 0) pathAndQuery.substring(0, queryIdx) else pathAndQuery
            val query = if (queryIdx >= 0) pathAndQuery.substring(queryIdx + 1) else ""

            if (SUSPICIOUS_AD_PATH_MARKERS.any { path.contains(it) }) {
                return true
            }
            if (query.isNotEmpty() && SUSPICIOUS_AD_QUERY_MARKERS.any { query.contains(it) }) {
                return true
            }
            return false
        }

        fun isSameSiteDomain(hostA: String, hostB: String): Boolean {
            if (hostA == hostB) return true
            return registrableDomain(hostA) == registrableDomain(hostB)
        }

        private fun registrableDomain(host: String): String {
            val parts = host.split('.')
            if (parts.size <= 2) return host
            val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
            return if (lastTwo in TWO_LEVEL_PUBLIC_SUFFIXES && parts.size >= 3) {
                "${parts[parts.size - 3]}.$lastTwo"
            } else {
                lastTwo
            }
        }

        fun matchesDomainOrParent(host: String, domainSet: Set<String>): Boolean {
            if (domainSet.isEmpty()) return false
            var current: String? = host
            while (!current.isNullOrEmpty()) {
                if (current in domainSet) return true
                val dotIndex = current.indexOf('.')
                if (dotIndex < 0) break
                val parent = current.substring(dotIndex + 1)
                if (!parent.contains('.')) break
                current = parent
            }
            return false
        }
    }
}
