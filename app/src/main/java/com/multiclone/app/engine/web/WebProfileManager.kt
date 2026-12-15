package com.multiclone.app.engine.web

import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * AndroidX WebKit MULTI_PROFILE API를 사용해
 * 프로필별로 쿠키·스토리지·캐시·위치권한이 엄격하게 격리된 WebView 환경을 관리합니다.
 *
 * Fail-Closed 원칙: MULTI_PROFILE 미지원 또는 프로필 미존재 시 전역 CookieManager로 폴백하지 않습니다.
 */
class WebProfileManager {

    fun isMultiProfileSupported(): Boolean {
        return WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }

    fun attachProfile(
        webView: WebView,
        profileKey: String,
        allowThirdPartyCookies: Boolean = false
    ): Profile? {
        if (!isMultiProfileSupported() || profileKey.isBlank()) return null
        return runCatching {
            val store = ProfileStore.getInstance()
            val profile = store.getOrCreateProfile(profileKey)
            WebViewCompat.setProfile(webView, profileKey)
            profile.cookieManager.setAcceptCookie(true)
            profile.cookieManager.setAcceptThirdPartyCookies(webView, allowThirdPartyCookies)
            profile
        }.getOrNull()
    }

    fun updateThirdPartyCookiePolicy(
        webView: WebView,
        profileKey: String,
        allowThirdPartyCookies: Boolean
    ) {
        val cookieManager = getCookieManager(profileKey) ?: return
        runCatching {
            cookieManager.setAcceptThirdPartyCookies(webView, allowThirdPartyCookies)
        }
    }

    /**
     * 격리된 프로필 전용 CookieManager만 반환합니다.
     * MULTI_PROFILE 미지원 또는 프로필 미존재 시 전역 CookieManager.getInstance()로 폴백하지 않고 null을 반환합니다.
     */
    fun getCookieManager(profileKey: String): CookieManager? {
        if (!isMultiProfileSupported() || profileKey.isBlank()) return null
        return runCatching {
            ProfileStore.getInstance().getProfile(profileKey)?.cookieManager
        }.getOrNull()
    }

    fun flushCookies(profileKey: String) {
        val cookieManager = getCookieManager(profileKey) ?: return
        runCatching {
            cookieManager.flush()
        }
    }

    /**
     * 프로필 전용 쿠키·세션 쿠키·WebStorage·Geolocation 권한을 완료 콜백까지 대기해 삭제한 뒤
     * Chromium ProfileStore에서 프로필 디렉터리를 완전히 제거합니다.
     */
    suspend fun deleteProfileData(profileKey: String): Boolean {
        if (!isMultiProfileSupported() || profileKey.isBlank()) return false
        return withContext(Dispatchers.Main.immediate) {
            runCatching {
                val store = ProfileStore.getInstance()
                val profile = store.getProfile(profileKey)
                if (profile != null) {
                    removeAllCookiesAwaiting(profile.cookieManager)
                    removeSessionCookiesAwaiting(profile.cookieManager)
                    runCatching { profile.cookieManager.flush() }
                    runCatching { profile.webStorage.deleteAllData() }
                    runCatching { profile.geolocationPermissions.clearAll() }
                }

                // WebView.destroy() 직후 Chromium 내부 프로필 해제가 지연될 수 있어 재시도 수행
                var deleted = false
                for (attempt in 0 until DELETE_RETRY_ATTEMPTS) {
                    deleted = runCatching { store.deleteProfile(profileKey) }.getOrDefault(false)
                    if (deleted || store.getProfile(profileKey) == null) {
                        deleted = true
                        break
                    }
                    delay(DELETE_RETRY_DELAY_MS)
                }
                deleted
            }.getOrDefault(false)
        }
    }

    /**
     * Room DB에 더 이상 존재하지 않는 고아(Orphan) MultiClone 웹 프로필을 ProfileStore에서 정리합니다.
     */
    suspend fun purgeOrphanedProfiles(validProfileKeys: Set<String>): Int {
        if (!isMultiProfileSupported()) return 0
        val orphaned = listActiveProfileNames()
            .filter { name -> name.startsWith(PROFILE_KEY_PREFIX) && name !in validProfileKeys }
        var purged = 0
        for (orphanKey in orphaned) {
            if (deleteProfileData(orphanKey)) {
                purged++
            }
        }
        return purged
    }

    fun listActiveProfileNames(): List<String> {
        if (!isMultiProfileSupported()) return emptyList()
        return runCatching {
            ProfileStore.getInstance().allProfileNames
        }.getOrDefault(emptyList())
    }

    private suspend fun removeAllCookiesAwaiting(cookieManager: CookieManager) {
        withTimeoutOrNull(COOKIE_CLEAR_TIMEOUT_MS) {
            suspendCancellableCoroutine<Boolean> { cont ->
                runCatching {
                    cookieManager.removeAllCookies { removed ->
                        if (cont.isActive) cont.resume(removed)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
    }

    private suspend fun removeSessionCookiesAwaiting(cookieManager: CookieManager) {
        withTimeoutOrNull(COOKIE_CLEAR_TIMEOUT_MS) {
            suspendCancellableCoroutine<Boolean> { cont ->
                runCatching {
                    cookieManager.removeSessionCookies { removed ->
                        if (cont.isActive) cont.resume(removed)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
    }

    companion object {
        private const val PROFILE_KEY_PREFIX = "mc_web_"
        private const val COOKIE_CLEAR_TIMEOUT_MS = 1500L
        private const val DELETE_RETRY_ATTEMPTS = 3
        private const val DELETE_RETRY_DELAY_MS = 120L
    }
}
