package com.multiclone.app.engine.web

import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * AndroidX WebKit MULTI_PROFILE API를 사용해
 * 프로필별로 쿠키·스토리지·캐시가 격리된 WebView 환경을 관리합니다.
 */
class WebProfileManager {

    fun isMultiProfileSupported(): Boolean {
        return WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }

    fun attachProfile(webView: WebView, profileKey: String): Profile? {
        if (!isMultiProfileSupported()) return null
        val store = ProfileStore.getInstance()
        val profile = store.getOrCreateProfile(profileKey)
        WebViewCompat.setProfile(webView, profileKey)
        profile.cookieManager.setAcceptCookie(true)
        profile.cookieManager.setAcceptThirdPartyCookies(webView, true)
        return profile
    }

    fun getCookieManager(profileKey: String): CookieManager {
        if (isMultiProfileSupported()) {
            val profileCookieManager = runCatching {
                ProfileStore.getInstance().getProfile(profileKey)?.cookieManager
            }.getOrNull()
            if (profileCookieManager != null) return profileCookieManager
        }
        return CookieManager.getInstance()
    }

    fun flushCookies(profileKey: String) {
        runCatching {
            getCookieManager(profileKey).flush()
        }
    }

    fun deleteProfileData(profileKey: String): Boolean {
        if (!isMultiProfileSupported()) return false
        return runCatching {
            val store = ProfileStore.getInstance()
            store.getProfile(profileKey)?.let { profile ->
                profile.cookieManager.removeAllCookies(null)
                profile.cookieManager.flush()
                profile.webStorage.deleteAllData()
            }
            store.deleteProfile(profileKey)
        }.getOrDefault(false)
    }

    fun listActiveProfileNames(): List<String> {
        if (!isMultiProfileSupported()) return emptyList()
        return runCatching {
            ProfileStore.getInstance().allProfileNames
        }.getOrDefault(emptyList())
    }
}
