package com.multiclone.app.engine.web.adblock

/**
 * 도메인 계층(서브도메인 → 상위 도메인)을 순회해 고속으로 광고 요청 차단 여부를 판정합니다.
 * 메인 프레임 문서 탐색과 사용자 예외 허용 사이트는 절대 차단하지 않습니다.
 */
class AdBlockRuleMatcher(
    val blockedDomains: Set<String>,
    val exceptionDomains: Set<String> = emptySet()
) {

    fun shouldBlockRequest(
        requestUrl: String,
        pageUrl: String?,
        isMainFrame: Boolean,
        enabled: Boolean,
        userAllowlistedHosts: Set<String>
    ): Boolean {
        if (!enabled || isMainFrame) return false

        val requestHost = AdBlockFilterParser.extractHost(requestUrl) ?: return false

        val pageHost = AdBlockFilterParser.extractHost(pageUrl)
        if (pageHost != null && matchesDomainOrParent(pageHost, userAllowlistedHosts)) {
            return false
        }

        if (matchesDomainOrParent(requestHost, exceptionDomains)) {
            return false
        }

        return matchesDomainOrParent(requestHost, blockedDomains)
    }

    companion object {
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
