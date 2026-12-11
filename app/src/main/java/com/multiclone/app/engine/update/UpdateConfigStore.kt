package com.multiclone.app.engine.update

import android.content.Context
import com.multiclone.app.BuildConfig
import com.multiclone.app.engine.security.KeystoreSecretBox

/**
 * 업데이트 대상 GitHub 저장소(owner/repo), 자동 확인 여부,
 * 그리고 비공개 저장소용 GitHub PAT를 Android Keystore(AES-256-GCM)로 암호화 보관합니다.
 */
class UpdateConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val secretBox = KeystoreSecretBox(KEYSTORE_ALIAS)

    fun getRepoSlug(): String {
        return prefs.getString(KEY_REPO_SLUG, null)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_UPDATE_REPO
    }

    fun setRepoSlug(slug: String) {
        val normalized = slug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
        prefs.edit()
            .putString(KEY_REPO_SLUG, normalized)
            .remove(KEY_CACHED_REPO_SLUG)
            .remove(KEY_CACHED_ETAG)
            .remove(KEY_CACHED_RELEASE_JSON)
            .apply()
    }

    fun isAutoCheckEnabled(): Boolean {
        return prefs.getBoolean(KEY_AUTO_CHECK, true)
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
    }

    fun hasToken(): Boolean {
        return !prefs.getString(KEY_ENCRYPTED_TOKEN, null).isNullOrBlank()
    }

    fun getTokenPreview(): String {
        return prefs.getString(KEY_TOKEN_PREVIEW, "") ?: ""
    }

    fun saveToken(rawToken: String) {
        val trimmed = rawToken.trim()
        if (trimmed.isEmpty()) {
            clearToken()
            return
        }
        val encrypted = secretBox.encrypt(trimmed)
        val preview = buildMaskedPreview(trimmed)
        prefs.edit()
            .putString(KEY_ENCRYPTED_TOKEN, encrypted)
            .putString(KEY_TOKEN_PREVIEW, preview)
            .remove(KEY_CACHED_ETAG)
            .apply()
    }

    fun getDecryptedToken(): String? {
        val encoded = prefs.getString(KEY_ENCRYPTED_TOKEN, null) ?: return null
        return runCatching { secretBox.decrypt(encoded) }.getOrNull()
    }

    fun clearToken() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_TOKEN)
            .remove(KEY_TOKEN_PREVIEW)
            .remove(KEY_CACHED_ETAG)
            .apply()
    }

    fun getCachedRelease(repoSlug: String): Pair<String, String>? {
        val cachedSlug = prefs.getString(KEY_CACHED_REPO_SLUG, null) ?: return null
        if (!cachedSlug.equals(repoSlug.trim().trim('/'), ignoreCase = true)) return null
        val etag = prefs.getString(KEY_CACHED_ETAG, null)?.trim().orEmpty()
        val json = prefs.getString(KEY_CACHED_RELEASE_JSON, null)?.trim().orEmpty()
        if (etag.isEmpty() || json.isEmpty()) return null
        return etag to json
    }

    fun saveCachedRelease(repoSlug: String, etag: String?, rawJson: String?) {
        val normalizedEtag = etag?.trim().orEmpty()
        val normalizedJson = rawJson?.trim().orEmpty()
        if (normalizedEtag.isEmpty() || normalizedJson.isEmpty()) return
        prefs.edit()
            .putString(KEY_CACHED_REPO_SLUG, repoSlug.trim().trim('/'))
            .putString(KEY_CACHED_ETAG, normalizedEtag)
            .putString(KEY_CACHED_RELEASE_JSON, normalizedJson)
            .apply()
    }

    private fun buildMaskedPreview(token: String): String {
        return when {
            token.length <= 8 -> "••••••••"
            else -> "${token.take(6)}••••${token.takeLast(4)}"
        }
    }

    companion object {
        private const val KEYSTORE_ALIAS = "multiclone_github_token_aes_key"
        private const val PREF_NAME = "multiclone_update_config"
        private const val KEY_REPO_SLUG = "repo_slug"
        private const val KEY_AUTO_CHECK = "auto_check_on_startup"
        private const val KEY_ENCRYPTED_TOKEN = "encrypted_github_pat"
        private const val KEY_TOKEN_PREVIEW = "github_pat_preview"
        private const val KEY_CACHED_REPO_SLUG = "cached_release_repo_slug"
        private const val KEY_CACHED_ETAG = "cached_release_etag"
        private const val KEY_CACHED_RELEASE_JSON = "cached_release_json"
    }
}
