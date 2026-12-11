package com.multiclone.app.engine.network

import android.content.Context
import com.multiclone.app.engine.security.KeystoreSecretBox
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 네트워크 프라이버시 모듈의 기능 플래그·DoH·TLS 분할·원격 프록시 설정을 저장합니다.
 * 원격 프록시 비밀번호는 AndroidKeyStore(AES-256-GCM)로 암호화해 보관합니다.
 */
class NetworkPrivacyConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val secretBox = KeystoreSecretBox(KEYSTORE_ALIAS)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<NetworkPrivacyConfig> = _config.asStateFlow()

    private fun readConfig(): NetworkPrivacyConfig {
        val modeName = prefs.getString(KEY_MODE, NetworkPrivacyMode.DOH_SPLIT.name)
        val mode = runCatching { NetworkPrivacyMode.valueOf(modeName ?: "") }
            .getOrDefault(NetworkPrivacyMode.DOH_SPLIT)
        val splitName = prefs.getString(KEY_SPLIT_STRATEGY, TlsSplitStrategy.TCP_SEGMENT.name)
        val splitStrategy = runCatching { TlsSplitStrategy.valueOf(splitName ?: "") }
            .getOrDefault(TlsSplitStrategy.TCP_SEGMENT)
        val proxyTypeName = prefs.getString(KEY_REMOTE_PROXY_TYPE, RemoteProxyType.HTTP_CONNECT.name)
        val proxyType = runCatching { RemoteProxyType.valueOf(proxyTypeName ?: "") }
            .getOrDefault(RemoteProxyType.HTTP_CONNECT)

        return NetworkPrivacyConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            mode = if (mode == NetworkPrivacyMode.OFF) NetworkPrivacyMode.DOH_SPLIT else mode,
            dohServerUrl = prefs.getString(KEY_DOH_URL, NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL)
                ?.trim()
                ?.takeIf { it.startsWith("https://", ignoreCase = true) }
                ?: NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL,
            splitStrategy = splitStrategy,
            remoteProxyType = proxyType,
            remoteProxyHost = prefs.getString(KEY_REMOTE_HOST, "")?.trim().orEmpty(),
            remoteProxyPort = prefs.getInt(KEY_REMOTE_PORT, 8080).coerceIn(1, 65535),
            remoteProxyUsername = prefs.getString(KEY_REMOTE_USERNAME, "")?.trim().orEmpty(),
            hasRemoteProxyPassword = !prefs.getString(KEY_REMOTE_ENCRYPTED_PASSWORD, null).isNullOrBlank(),
            fallbackToDirectOnError = prefs.getBoolean(KEY_FALLBACK_DIRECT, false),
            blockWebRtcInRemoteMode = prefs.getBoolean(KEY_BLOCK_WEBRTC, true),
            debugLoggingEnabled = prefs.getBoolean(KEY_DEBUG_LOGGING, false)
        )
    }

    fun updateConfig(
        transform: (NetworkPrivacyConfig) -> NetworkPrivacyConfig,
        newRemotePassword: String? = null,
        clearRemotePassword: Boolean = false
    ): NetworkPrivacyConfig {
        val updated = transform(_config.value)
        val editor = prefs.edit()
            .putBoolean(KEY_ENABLED, updated.enabled)
            .putString(KEY_MODE, updated.mode.name)
            .putString(KEY_DOH_URL, updated.dohServerUrl.trim())
            .putString(KEY_SPLIT_STRATEGY, updated.splitStrategy.name)
            .putString(KEY_REMOTE_PROXY_TYPE, updated.remoteProxyType.name)
            .putString(KEY_REMOTE_HOST, updated.remoteProxyHost.trim())
            .putInt(KEY_REMOTE_PORT, updated.remoteProxyPort.coerceIn(1, 65535))
            .putString(KEY_REMOTE_USERNAME, updated.remoteProxyUsername.trim())
            .putBoolean(KEY_FALLBACK_DIRECT, updated.fallbackToDirectOnError)
            .putBoolean(KEY_BLOCK_WEBRTC, updated.blockWebRtcInRemoteMode)
            .putBoolean(KEY_DEBUG_LOGGING, updated.debugLoggingEnabled)

        var hasPassword = updated.hasRemoteProxyPassword
        if (clearRemotePassword) {
            editor.remove(KEY_REMOTE_ENCRYPTED_PASSWORD)
            hasPassword = false
        } else if (!newRemotePassword.isNullOrEmpty()) {
            editor.putString(KEY_REMOTE_ENCRYPTED_PASSWORD, secretBox.encrypt(newRemotePassword))
            hasPassword = true
        }
        editor.apply()

        val finalConfig = updated.copy(hasRemoteProxyPassword = hasPassword)
        _config.value = finalConfig
        return finalConfig
    }

    fun getDecryptedRemoteProxyPassword(): String? {
        val encoded = prefs.getString(KEY_REMOTE_ENCRYPTED_PASSWORD, null) ?: return null
        return runCatching { secretBox.decrypt(encoded) }.getOrNull()
    }

    companion object {
        private const val PREF_NAME = "multiclone_network_privacy_prefs"
        private const val KEYSTORE_ALIAS = "multiclone_remote_proxy_aes_key"
        private const val KEY_ENABLED = "np_enabled"
        private const val KEY_MODE = "np_mode"
        private const val KEY_DOH_URL = "np_doh_url"
        private const val KEY_SPLIT_STRATEGY = "np_split_strategy"
        private const val KEY_REMOTE_PROXY_TYPE = "np_remote_proxy_type"
        private const val KEY_REMOTE_HOST = "np_remote_host"
        private const val KEY_REMOTE_PORT = "np_remote_port"
        private const val KEY_REMOTE_USERNAME = "np_remote_username"
        private const val KEY_REMOTE_ENCRYPTED_PASSWORD = "np_remote_encrypted_password"
        private const val KEY_FALLBACK_DIRECT = "np_fallback_direct"
        private const val KEY_BLOCK_WEBRTC = "np_block_webrtc"
        private const val KEY_DEBUG_LOGGING = "np_debug_logging"
    }
}
