package com.multiclone.app.engine.web

import android.content.Context
import org.json.JSONObject

data class WebNavigationState(
    val lastUrl: String,
    val scrollX: Int = 0,
    val scrollY: Int = 0,
    val savedAtMillis: Long = 0L
)

/**
 * 테스트 가능성을 위해 키-값 저장소를 추상화한 내부 백엔드 인터페이스입니다.
 */
interface NavigationKeyValueStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

private class SharedPrefsNavigationStorage(context: Context) : NavigationKeyValueStorage {
    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    companion object {
        private const val PREF_NAME = "multiclone_web_nav_state"
    }
}

/**
 * 웹 프로필별로 마지막 방문 페이지(URL)와 스크롤 위치(scrollX, scrollY)를 저장·복원합니다.
 * 보안상 http/https URL만 저장하며, 프로필 삭제 또는 시작 주소 변경 시 해당 상태를 정리합니다.
 */
class WebNavigationStateStore internal constructor(
    private val storage: NavigationKeyValueStorage
) {
    constructor(context: Context) : this(SharedPrefsNavigationStorage(context.applicationContext))

    private data class SavedSignature(val url: String, val scrollX: Int, val scrollY: Int)

    private val lastSavedByProfile = java.util.concurrent.ConcurrentHashMap<String, SavedSignature>()

    fun saveState(
        profileKey: String,
        url: String?,
        scrollX: Int,
        scrollY: Int,
        savedAtMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (profileKey.isBlank()) return false
        val sanitized = sanitizeState(url, scrollX, scrollY, savedAtMillis) ?: return false
        val signature = SavedSignature(sanitized.lastUrl, sanitized.scrollX, sanitized.scrollY)
        if (lastSavedByProfile[profileKey] == signature) {
            return true
        }
        val json = JSONObject().apply {
            put(FIELD_URL, sanitized.lastUrl)
            put(FIELD_SCROLL_X, sanitized.scrollX)
            put(FIELD_SCROLL_Y, sanitized.scrollY)
            put(FIELD_SAVED_AT, sanitized.savedAtMillis)
        }
        storage.putString(storageKey(profileKey), json.toString())
        lastSavedByProfile[profileKey] = signature
        return true
    }

    fun loadState(profileKey: String): WebNavigationState? {
        if (profileKey.isBlank()) return null
        val raw = storage.getString(storageKey(profileKey)) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            sanitizeState(
                url = json.optString(FIELD_URL, ""),
                scrollX = json.optInt(FIELD_SCROLL_X, 0),
                scrollY = json.optInt(FIELD_SCROLL_Y, 0),
                savedAtMillis = json.optLong(FIELD_SAVED_AT, 0L)
            )
        }.getOrNull()
    }

    fun clearState(profileKey: String) {
        if (profileKey.isBlank()) return
        lastSavedByProfile.remove(profileKey)
        storage.remove(storageKey(profileKey))
    }

    companion object {
        private const val KEY_PREFIX = "nav_state_"
        private const val FIELD_URL = "url"
        private const val FIELD_SCROLL_X = "scrollX"
        private const val FIELD_SCROLL_Y = "scrollY"
        private const val FIELD_SAVED_AT = "savedAt"

        private fun storageKey(profileKey: String): String = "$KEY_PREFIX$profileKey"

        fun isTransientInterstitialUrl(url: String?): Boolean {
            val lower = url?.trim()?.lowercase().orEmpty()
            if (lower.isEmpty()) return false
            return lower.contains("/cdn-cgi/challenge-platform") ||
                lower.contains("__cf_chl_")
        }

        fun sanitizeState(
            url: String?,
            scrollX: Int,
            scrollY: Int,
            savedAtMillis: Long = 0L
        ): WebNavigationState? {
            val trimmed = url?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val lower = trimmed.lowercase()
            if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
                return null
            }
            if (isTransientInterstitialUrl(trimmed)) {
                return null
            }
            return WebNavigationState(
                lastUrl = trimmed,
                scrollX = scrollX.coerceAtLeast(0),
                scrollY = scrollY.coerceAtLeast(0),
                savedAtMillis = savedAtMillis.coerceAtLeast(0L)
            )
        }
    }
}
