package com.multiclone.app.engine.update

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.multiclone.app.BuildConfig
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 업데이트 대상 GitHub 저장소(owner/repo), 자동 확인 여부,
 * 그리고 비공개 저장소용 GitHub PAT를 Android Keystore(AES-256-GCM)로 암호화 보관합니다.
 */
class UpdateConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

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
        prefs.edit().putString(KEY_REPO_SLUG, normalized).apply()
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
        val encrypted = encryptWithKeystore(trimmed)
        val preview = buildMaskedPreview(trimmed)
        prefs.edit()
            .putString(KEY_ENCRYPTED_TOKEN, encrypted)
            .putString(KEY_TOKEN_PREVIEW, preview)
            .apply()
    }

    fun getDecryptedToken(): String? {
        val encoded = prefs.getString(KEY_ENCRYPTED_TOKEN, null) ?: return null
        return runCatching { decryptWithKeystore(encoded) }.getOrNull()
    }

    fun clearToken() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_TOKEN)
            .remove(KEY_TOKEN_PREVIEW)
            .apply()
    }

    private fun buildMaskedPreview(token: String): String {
        return when {
            token.length <= 8 -> "••••••••"
            else -> "${token.take(6)}••••${token.takeLast(4)}"
        }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) {
            return existing.secretKey
        }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptWithKeystore(plainText: String): String {
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptWithKeystore(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLength = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLength)
        val cipherBytes = combined.copyOfRange(1 + ivLength, combined.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, StandardCharsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "multiclone_github_token_aes_key"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

        private const val PREF_NAME = "multiclone_update_config"
        private const val KEY_REPO_SLUG = "repo_slug"
        private const val KEY_AUTO_CHECK = "auto_check_on_startup"
        private const val KEY_ENCRYPTED_TOKEN = "encrypted_github_pat"
        private const val KEY_TOKEN_PREVIEW = "github_pat_preview"
    }
}
