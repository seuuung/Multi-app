package com.multiclone.app.engine.security

import android.content.Context
import android.view.Window
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PrivacyPreferences(
    val secureWindowEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val blockThirdPartyCookies: Boolean = true,
    val blockExternalWebDownloads: Boolean = false
)

/**
 * 창 보호(FLAG_SECURE) 및 지문·생체인증 앱 잠금 옵션을 저장하고
 * 앱 포그라운드/백그라운드 전환에 따른 잠금 세션 상태를 관리합니다.
 */
class PrivacyConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val _preferences = MutableStateFlow(readPreferences())
    val preferences: StateFlow<PrivacyPreferences> = _preferences.asStateFlow()

    private fun readPreferences(): PrivacyPreferences {
        return PrivacyPreferences(
            secureWindowEnabled = prefs.getBoolean(KEY_SECURE_WINDOW, false),
            biometricLockEnabled = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false),
            blockThirdPartyCookies = prefs.getBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, true),
            blockExternalWebDownloads = prefs.getBoolean(KEY_BLOCK_EXTERNAL_WEB_DOWNLOADS, false)
        )
    }

    fun isSecureWindowEnabled(): Boolean = _preferences.value.secureWindowEnabled

    fun isBiometricLockEnabled(): Boolean = _preferences.value.biometricLockEnabled

    fun setSecureWindowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SECURE_WINDOW, enabled).apply()
        _preferences.value = _preferences.value.copy(secureWindowEnabled = enabled)
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, enabled).apply()
        _preferences.value = _preferences.value.copy(biometricLockEnabled = enabled)
    }

    fun setBlockThirdPartyCookies(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, enabled).apply()
        _preferences.value = _preferences.value.copy(blockThirdPartyCookies = enabled)
    }

    fun setBlockExternalWebDownloads(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_EXTERNAL_WEB_DOWNLOADS, enabled).apply()
        _preferences.value = _preferences.value.copy(blockExternalWebDownloads = enabled)
    }

    companion object {
        private const val PREF_NAME = "multiclone_privacy_prefs"
        private const val KEY_SECURE_WINDOW = "secure_window_flag_enabled"
        private const val KEY_BIOMETRIC_LOCK = "biometric_app_lock_enabled"
        private const val KEY_BLOCK_THIRD_PARTY_COOKIES = "web_block_third_party_cookies"
        private const val KEY_BLOCK_EXTERNAL_WEB_DOWNLOADS = "web_block_external_downloads"

        fun applyWindowSecurity(window: Window, enabled: Boolean) {
            if (enabled) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

/**
 * 프로세스 내 앱 잠금 해제 상태를 관리하는 순수 상태 머신입니다.
 * 앱 내 Activity 전환(MainActivity <-> WebProfileActivity) 중에는 해제 상태를 유지하고,
 * 앱의 모든 Activity가 백그라운드로 내려가면 자동으로 다시 잠급니다.
 */
class AppLockSessionTracker {
    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private var startedActivityCount = 0

    fun isAuthenticationRequired(lockEnabled: Boolean): Boolean {
        return lockEnabled && !_isUnlocked.value
    }

    fun markUnlocked() {
        _isUnlocked.value = true
    }

    fun lockNow() {
        _isUnlocked.value = false
    }

    fun onActivityStarted() {
        startedActivityCount++
    }

    fun onActivityStopped(isChangingConfigurations: Boolean) {
        startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
        if (startedActivityCount == 0 && !isChangingConfigurations) {
            _isUnlocked.value = false
        }
    }
}

object BiometricAuthHelper {
    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun canAuthenticate(context: Context): Boolean {
        val result = BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS)
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onError(errString.toString())
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()
        prompt.authenticate(promptInfo)
    }
}
