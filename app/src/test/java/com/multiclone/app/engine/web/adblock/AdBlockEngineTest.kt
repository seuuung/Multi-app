package com.multiclone.app.engine.web.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

class AdBlockEngineTest {

    @Test
    fun parsesHostsAndAdGuardDomainAndExceptionRules() {
        val sample = """
            ! Title: Sample Filter
            # Comment line
            0.0.0.0 doubleclick.net
            127.0.0.1 ad.daum.net # inline comment
            0.0.0.0 localhost
            ||googlesyndication.com^
            ||ad.naver.com^${'$'}third-party
            @@||allowed.doubleclick.net^
            ||example.com/banner.js
            ||scoped.ad.net^${'$'}domain=news.com
            example.com##.ad-banner
            criteo.net
        """.trimIndent()

        val parsed = AdBlockFilterParser.parse(StringReader(sample))

        assertTrue("doubleclick.net" in parsed.blockedDomains)
        assertTrue("ad.daum.net" in parsed.blockedDomains)
        assertTrue("googlesyndication.com" in parsed.blockedDomains)
        assertTrue("ad.naver.com" in parsed.blockedDomains)
        assertTrue("criteo.net" in parsed.blockedDomains)

        // localhost, 경로 포함 규칙, 특정 사이트 한정 규칙, CSS 화장 필터는 제외
        assertFalse("localhost" in parsed.blockedDomains)
        assertFalse("example.com" in parsed.blockedDomains)
        assertFalse("scoped.ad.net" in parsed.blockedDomains)

        // 예외 규칙은 exceptionDomains에 저장
        assertTrue("allowed.doubleclick.net" in parsed.exceptionDomains)
    }

    @Test
    fun blocksSubdomainsWhileRespectingMainFrameExceptionsAndAllowlist() {
        val matcher = AdBlockRuleMatcher(
            blockedDomains = setOf("doubleclick.net", "ad.naver.com", "criteo.com"),
            exceptionDomains = setOf("safe.doubleclick.net")
        )

        // 일반 하위 리소스 광고 요청은 차단
        assertTrue(
            matcher.shouldBlockRequest(
                requestUrl = "https://stats.g.doubleclick.net/collect",
                pageUrl = "https://m.naver.com/article",
                isMainFrame = false,
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )

        // 전역 꺼짐 상태에서는 차단하지 않음
        assertFalse(
            matcher.shouldBlockRequest(
                requestUrl = "https://stats.g.doubleclick.net/collect",
                pageUrl = "https://m.naver.com/article",
                isMainFrame = false,
                enabled = false,
                userAllowlistedHosts = emptySet()
            )
        )

        // 메인 프레임 문서는 절대 차단하지 않음
        assertFalse(
            matcher.shouldBlockRequest(
                requestUrl = "https://ad.naver.com/",
                pageUrl = "https://ad.naver.com/",
                isMainFrame = true,
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )

        // 업스트림 예외 규칙(@@||...) 일치 시 허용
        assertFalse(
            matcher.shouldBlockRequest(
                requestUrl = "https://safe.doubleclick.net/sdk.js",
                pageUrl = "https://m.naver.com/article",
                isMainFrame = false,
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )

        // 현재 페이지가 사용자 예외 허용 사이트면 모든 광고 요청 허용
        assertFalse(
            matcher.shouldBlockRequest(
                requestUrl = "https://bid.criteo.com/ad.js",
                pageUrl = "https://blog.example.com/post/1",
                isMainFrame = false,
                enabled = true,
                userAllowlistedHosts = setOf("example.com")
            )
        )
    }

    @Test
    fun extractsAndNormalizesHostsSafely() {
        assertEquals("naver.com", AdBlockFilterParser.extractHost("https://www.naver.com/news"))
        assertEquals("m.daum.net", AdBlockFilterParser.extractHost("http://M.DAUM.NET:8080/test"))
        assertEquals("cdn.example.com", AdBlockFilterParser.extractHost("https://cdn.example.com/a?q=[raw space]"))
        assertNull(AdBlockFilterParser.extractHost("https://[::1]:8080/test"))
        assertNull(AdBlockFilterParser.extractHost("javascript:alert(1)"))
        assertNull(AdBlockFilterParser.extractHost("about:blank"))
    }

    @Test
    fun blocksAdNavigationAndCrossDomainVideoPopundersWhileAllowingAuthAndAnchors() {
        val matcher = AdBlockRuleMatcher(
            blockedDomains = setOf("popads.net", "adsterra.com"),
            exceptionDomains = emptySet()
        )

        // 광고 도메인 메인 프레임 리다이렉트 차단
        assertTrue(
            matcher.shouldBlockNavigation(
                targetUrl = "https://go.popads.net/click?id=1",
                pageUrl = "https://video-site.com/watch/123",
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )

        // 일반 사이트 이동은 허용
        assertFalse(
            matcher.shouldBlockNavigation(
                targetUrl = "https://video-site.com/watch/456",
                pageUrl = "https://video-site.com/watch/123",
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )

        // 동영상 플레이어 클릭 시 필터에 없는 신규 타 도메인 JS window.open() 팝언더 차단
        assertTrue(
            matcher.shouldBlockPopup(
                targetUrl = "https://random-new-ad-landing.xyz/promo",
                pageUrl = "https://video-site.com/watch/123",
                isUserGesture = true,
                isFromAnchorLink = false,
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )

        // 비사용자 제스처 자동 팝업 차단
        assertTrue(
            matcher.shouldBlockPopup(
                targetUrl = "https://video-site.com/ad",
                pageUrl = "https://video-site.com/watch/123",
                isUserGesture = false,
                isFromAnchorLink = false,
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )

        // OAuth 로그인 팝업은 허용
        assertFalse(
            matcher.shouldBlockPopup(
                targetUrl = "https://accounts.google.com/o/oauth2/v2/auth",
                pageUrl = "https://video-site.com/login",
                isUserGesture = true,
                isFromAnchorLink = false,
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )

        // 사용자가 실제 <a target="_blank"> 링크를 누른 비광고 외부 링크는 허용
        assertFalse(
            matcher.shouldBlockPopup(
                targetUrl = "https://docs.example.org/guide",
                pageUrl = "https://video-site.com/watch/123",
                isUserGesture = true,
                isFromAnchorLink = true,
                enabled = true,
                userAllowlistedHosts = emptySet()
            )
        )
    }

    @Test
    fun parsesSafeCosmeticPopupSelectorsAndRespectsAllowlist() {
        val sample = """
            ##.ad-popup
            news.example.com##body > .layer_popup
            a.co.kr,b.co.kr###floating-ad
            ~excluded.com##.ignored
            news.example.com##+js(abort-on-property-read)
            news.example.com##div:has-text(광고)
            news.example.com##.bad{color:red}
            news.example.com#@#.allowed-banner
        """.trimIndent()

        val parsed = AdBlockFilterParser.parse(StringReader(sample), includeGenericCosmetic = true)
        assertTrue(".ad-popup" in parsed.genericCosmeticSelectors)
        assertTrue("body > .layer_popup" in parsed.siteCosmeticSelectors["news.example.com"].orEmpty())
        assertTrue("#floating-ad" in parsed.siteCosmeticSelectors["a.co.kr"].orEmpty())
        assertTrue("#floating-ad" in parsed.siteCosmeticSelectors["b.co.kr"].orEmpty())

        // 위험/비표준/부정/예외 화장 규칙은 제외
        assertFalse(parsed.siteCosmeticSelectors["news.example.com"].orEmpty().any { it.contains("+js") })
        assertFalse(parsed.siteCosmeticSelectors["news.example.com"].orEmpty().any { it.contains(":has-text") })
        assertFalse(parsed.siteCosmeticSelectors["news.example.com"].orEmpty().any { it.contains("{") })

        val matcher = AdBlockRuleMatcher(
            blockedDomains = emptySet(),
            genericCosmeticSelectors = parsed.genericCosmeticSelectors,
            siteCosmeticSelectors = parsed.siteCosmeticSelectors
        )

        val selectors = matcher.getCosmeticSelectorsForPage(
            pageUrl = "https://m.news.example.com/article/1",
            enabled = true,
            userAllowlistedHosts = emptySet()
        )
        assertTrue(".ad-popup" in selectors)
        assertTrue("body > .layer_popup" in selectors)

        // 예외 허용 사이트에서는 화장 필터를 적용하지 않음
        assertTrue(
            matcher.getCosmeticSelectorsForPage(
                pageUrl = "https://m.news.example.com/article/1",
                enabled = true,
                userAllowlistedHosts = setOf("example.com")
            ).isEmpty()
        )

        val script = AdBlockManager.buildCosmeticInjectionScript(selectors)
        assertTrue(script.contains("mc-adblock-style"))
        assertTrue(script.contains("mcOverlayGuardInstalled"))
        assertTrue(script.contains("sweepPopupCandidates"))
        assertTrue(script.contains("sweepMediaOverlays"))
        assertTrue(script.contains("elementsFromPoint"))
        assertTrue(script.contains("subtree: false"))
        assertTrue(script.contains("requestIdleCallback"))
    }

    @Test
    fun blocksDisguisedAnchorClickjackingAndSuspiciousCrossSiteAdRedirects() {
        val matcher = AdBlockRuleMatcher(
            blockedDomains = setOf("popads.net"),
            exceptionDomains = emptySet()
        )

        // 1. 앵커 클릭(isFromAnchorLink=true)으로 위장했지만 실제 hitExtra 도메인이 다른 JS 클릭재킹 차단
        assertTrue(
            matcher.shouldBlockPopup(
                targetUrl = "https://rotating-landing-99.xyz/offer",
                pageUrl = "https://video-site.com/watch/123",
                isUserGesture = true,
                isFromAnchorLink = true,
                enabled = true,
                userAllowlistedHosts = emptySet(),
                anchorExtraUrl = "https://video-site.com/watch/123"
            )
        )
        assertFalse(
            matcher.isVerifiedAnchorForMainLoad(
                targetUrl = "https://rotating-landing-99.xyz/offer",
                pageUrl = "https://video-site.com/watch/123",
                isFromAnchorLink = true,
                anchorExtraUrl = "javascript:void(0)"
            )
        )

        // 2. 타 도메인 광고 중계 쿼리/경로(zoneid, /afu.php) 팝업 및 302 리다이렉트 차단
        assertTrue(
            matcher.shouldBlockPopup(
                targetUrl = "https://new-rotator.top/afu.php?zoneid=778899",
                pageUrl = "https://video-site.com/watch/123",
                isUserGesture = true,
                isFromAnchorLink = true,
                enabled = true,
                userAllowlistedHosts = emptySet(),
                anchorExtraUrl = "https://new-rotator.top/afu.php?zoneid=778899"
            )
        )
        assertTrue(
            matcher.shouldBlockNavigation(
                targetUrl = "https://new-rotator.top/redirect?clickid=abc123",
                pageUrl = "https://video-site.com/watch/123",
                enabled = true,
                userAllowlistedHosts = emptySet(),
                isRedirect = true
            )
        )

        // 3. 실제 도메인이 일치하는 정상 외부 <a> 링크와 동일 사이트 302 리다이렉트는 허용
        assertFalse(
            matcher.shouldBlockPopup(
                targetUrl = "https://docs.example.org/guide",
                pageUrl = "https://video-site.com/watch/123",
                isUserGesture = true,
                isFromAnchorLink = true,
                enabled = true,
                userAllowlistedHosts = emptySet(),
                anchorExtraUrl = "https://docs.example.org/guide"
            )
        )
        assertTrue(
            matcher.isVerifiedAnchorForMainLoad(
                targetUrl = "https://docs.example.org/guide",
                pageUrl = "https://video-site.com/watch/123",
                isFromAnchorLink = true,
                anchorExtraUrl = "https://docs.example.org/guide"
            )
        )
        assertFalse(
            matcher.shouldBlockNavigation(
                targetUrl = "https://cdn.video-site.com/watch?zoneid=1",
                pageUrl = "https://video-site.com/watch/123",
                enabled = true,
                userAllowlistedHosts = emptySet(),
                isRedirect = true
            )
        )
    }

    @Test
    fun fastHotPathCachesHostDecisionsAndRespectsPageAllowlist() {
        val matcher = AdBlockRuleMatcher(
            blockedDomains = setOf("doubleclick.net", "adservice.example.com"),
            exceptionDomains = setOf("safe.doubleclick.net")
        )

        // 동일 호스트 반복 조회 및 예외 도메인 일관성 검증
        repeat(3) {
            assertTrue(
                matcher.shouldBlockRequestFast(
                    requestUrl = "https://stats.doubleclick.net/pixel.js",
                    isPageAllowlisted = false,
                    isMainFrame = false,
                    enabled = true
                )
            )
            assertFalse(
                matcher.shouldBlockRequestFast(
                    requestUrl = "https://safe.doubleclick.net/sdk.js",
                    isPageAllowlisted = false,
                    isMainFrame = false,
                    enabled = true
                )
            )
            assertFalse(
                matcher.shouldBlockRequestFast(
                    requestUrl = "https://stats.doubleclick.net/pixel.js",
                    isPageAllowlisted = true,
                    isMainFrame = false,
                    enabled = true
                )
            )
            assertFalse(
                matcher.shouldBlockRequestFast(
                    requestUrl = "https://stats.doubleclick.net/page.html",
                    isPageAllowlisted = false,
                    isMainFrame = true,
                    enabled = true
                )
            )
        }
    }

    @Test
    fun enforcesSiteScopedDomainsPathRulesAndSameSiteAdPopups() {
        val sample = """
            ||cdn.site.com/ads/
            ||relay-ad.xyz^${'$'}popup,domain=stream.kr|board.kr
            ||negated-only.xyz^${'$'}domain=~safe.kr
        """.trimIndent()

        val parsed = AdBlockFilterParser.parse(StringReader(sample))
        assertTrue("/ads/" in parsed.domainPathRules["cdn.site.com"].orEmpty())
        assertTrue("relay-ad.xyz" in parsed.siteScopedBlockedDomains["stream.kr"].orEmpty())
        assertTrue("relay-ad.xyz" in parsed.siteScopedBlockedDomains["board.kr"].orEmpty())
        assertFalse("relay-ad.xyz" in parsed.blockedDomains)
        assertFalse("negated-only.xyz" in parsed.blockedDomains)

        val matcher = AdBlockRuleMatcher(
            blockedDomains = parsed.blockedDomains,
            exceptionDomains = parsed.exceptionDomains,
            siteScopedBlockedDomains = parsed.siteScopedBlockedDomains,
            domainPathRules = parsed.domainPathRules
        )

        // 경로 기반 규칙: /ads/ 하위만 차단하고 정상 콘텐츠 경로는 허용
        assertTrue(
            matcher.shouldBlockRequestFast(
                requestUrl = "https://cdn.site.com/ads/banner.gif",
                isPageAllowlisted = false,
                isMainFrame = false,
                enabled = true,
                pageHost = "stream.kr"
            )
        )
        assertFalse(
            matcher.shouldBlockRequestFast(
                requestUrl = "https://cdn.site.com/video/stream.m3u8",
                isPageAllowlisted = false,
                isMainFrame = false,
                enabled = true,
                pageHost = "stream.kr"
            )
        )

        // 사이트 한정 규칙: 지정된 사이트(stream.kr)에서는 차단, 무관한 사이트에서는 허용
        assertTrue(
            matcher.shouldBlockRequestFast(
                requestUrl = "https://go.relay-ad.xyz/p.js",
                isPageAllowlisted = false,
                isMainFrame = false,
                enabled = true,
                pageHost = "m.stream.kr"
            )
        )
        assertFalse(
            matcher.shouldBlockRequestFast(
                requestUrl = "https://go.relay-ad.xyz/p.js",
                isPageAllowlisted = false,
                isMainFrame = false,
                enabled = true,
                pageHost = "other-news.org"
            )
        )

        // 동일 사이트 window.open() 팝업 경로(/popup.php, /out.php)는 차단, 일반 동일 사이트 창은 허용
        assertTrue(
            matcher.shouldBlockPopup(
                targetUrl = "https://stream.kr/popup.php?id=3",
                pageUrl = "https://stream.kr/watch/10",
                isUserGesture = true,
                isFromAnchorLink = false,
                enabled = true,
                userAllowlistedHosts = emptySet(),
                anchorExtraUrl = ""
            )
        )
        assertFalse(
            matcher.shouldBlockPopup(
                targetUrl = "https://stream.kr/live-chat/10",
                pageUrl = "https://stream.kr/watch/10",
                isUserGesture = true,
                isFromAnchorLink = false,
                enabled = true,
                userAllowlistedHosts = emptySet(),
                anchorExtraUrl = ""
            )
        )
    }
}
