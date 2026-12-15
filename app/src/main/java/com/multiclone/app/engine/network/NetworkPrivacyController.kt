package com.multiclone.app.engine.network

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.multiclone.app.engine.web.ActiveWebProfileWindowRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.ArrayDeque

/**
 * 로컬 루프백 프록시 서버와 AndroidX WebKit ProxyController의 생명주기를 조율합니다.
 * - 기능 OFF 상태에서는 프록시 서버를 기동하지 않고 ProxyController를 해제해 기존 직결 경로를 유지합니다.
 * - 모드 전환·오류 발생 시 기존 소켓과 포트를 안전하게 정리합니다.
 */
class NetworkPrivacyController(
    private val context: Context,
    val configStore: NetworkPrivacyConfigStore
) {
    private val dohResolver = DohResolver()
    private val debugLogLock = Any()
    private val debugRingBuffer = ArrayDeque<NetworkDebugEntry>(MAX_DEBUG_ENTRIES)

    private val proxyServer = LocalBypassProxyServer(
        dohResolver = dohResolver,
        configProvider = { configStore.config.value },
        remotePasswordProvider = { configStore.getDecryptedRemoteProxyPassword() },
        onDebugLog = ::appendDebugLog
    )

    @Volatile
    private var proxyOverrideApplied = false

    private val _uiState = MutableStateFlow(
        NetworkPrivacyUiState(
            config = configStore.config.value,
            isProxyOverrideSupported = isProxyOverrideSupported(),
            isProxyActive = false,
            localProxyPort = 0,
            statusMessage = buildStatusSummary(configStore.config.value, active = false, port = 0)
        )
    )
    val uiState: StateFlow<NetworkPrivacyUiState> = _uiState.asStateFlow()

    fun isProxyOverrideSupported(): Boolean {
        return WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
    }

    /**
     * 현재 저장된 설정을 프록시 서버와 WebView ProxyController에 반영합니다.
     */
    fun applyCurrentConfig(onComplete: (() -> Unit)? = null) {
        val config = configStore.config.value
        val supported = isProxyOverrideSupported()

        if (!config.enabled) {
            proxyServer.stop()
            dohResolver.clearCache()
            if (supported && proxyOverrideApplied) {
                runCatching {
                    ProxyController.getInstance().clearProxyOverride(
                        ContextCompat.getMainExecutor(context)
                    ) {
                        proxyOverrideApplied = false
                        onComplete?.invoke()
                    }
                }.onFailure {
                    proxyOverrideApplied = false
                    onComplete?.invoke()
                }
            } else {
                proxyOverrideApplied = false
                onComplete?.invoke()
            }
            _uiState.update {
                it.copy(
                    config = config,
                    isProxyOverrideSupported = supported,
                    isProxyActive = false,
                    localProxyPort = 0,
                    statusMessage = "비활성화됨 (직접 연결)",
                    lastError = null
                )
            }
            return
        }

        if (!supported) {
            proxyServer.stop()
            val err = "현재 기기의 Android System WebView가 PROXY_OVERRIDE를 지원하지 않습니다."
            _uiState.update {
                it.copy(
                    config = config,
                    isProxyOverrideSupported = false,
                    isProxyActive = false,
                    localProxyPort = 0,
                    statusMessage = "WebView 미지원",
                    lastError = err
                )
            }
            onComplete?.invoke()
            return
        }

        if (config.mode == NetworkPrivacyMode.REMOTE_PROXY && config.remoteProxyHost.isBlank()) {
            proxyServer.stop()
            val err = "원격 프록시 호스트 주소를 먼저 입력해 주세요."
            _uiState.update {
                it.copy(
                    config = config,
                    isProxyOverrideSupported = true,
                    isProxyActive = false,
                    localProxyPort = 0,
                    statusMessage = "원격 프록시 설정 필요",
                    lastError = err
                )
            }
            onComplete?.invoke()
            return
        }

        dohResolver.clearCache()
        val port = try {
            proxyServer.start()
        } catch (e: Throwable) {
            val err = "로컬 프록시 시작 실패: ${e.message}"
            _uiState.update {
                it.copy(
                    config = config,
                    isProxyActive = false,
                    localProxyPort = 0,
                    statusMessage = "프록시 시작 오류",
                    lastError = err
                )
            }
            onComplete?.invoke()
            return
        }

        val builder = ProxyConfig.Builder()
            .addProxyRule("http://127.0.0.1:$port")
            .addBypassRule("127.0.0.1")
            .addBypassRule("localhost")
        if (config.fallbackToDirectOnError && config.mode != NetworkPrivacyMode.REMOTE_PROXY) {
            builder.addDirect()
        }

        runCatching {
            ProxyController.getInstance().setProxyOverride(
                builder.build(),
                ContextCompat.getMainExecutor(context)
            ) {
                proxyOverrideApplied = true
                _uiState.update {
                    it.copy(
                        config = config,
                        isProxyOverrideSupported = true,
                        isProxyActive = true,
                        localProxyPort = port,
                        statusMessage = buildStatusSummary(config, active = true, port = port),
                        lastError = null
                    )
                }
                onComplete?.invoke()
            }
        }.onFailure { err ->
            proxyServer.stop()
            proxyOverrideApplied = false
            _uiState.update {
                it.copy(
                    config = config,
                    isProxyActive = false,
                    localProxyPort = 0,
                    statusMessage = "ProxyController 적용 실패",
                    lastError = err.message
                )
            }
            onComplete?.invoke()
        }
    }

    fun updateAndApply(
        transform: (NetworkPrivacyConfig) -> NetworkPrivacyConfig,
        newRemotePassword: String? = null,
        clearRemotePassword: Boolean = false
    ) {
        val previous = configStore.config.value
        val updated = configStore.updateConfig(
            transform = transform,
            newRemotePassword = newRemotePassword,
            clearRemotePassword = clearRemotePassword
        )
        // 모드 전환 시 기존 연결을 깔끔히 닫고 새 모드로 재적용
        if (previous.enabled != updated.enabled || previous.mode != updated.mode) {
            proxyServer.stop()
        }
        applyCurrentConfig()
    }

    fun ensureReadyForWebView(onReady: () -> Unit) {
        val config = configStore.config.value
        if (!config.enabled) {
            onReady()
            return
        }
        if (proxyOverrideApplied && proxyServer.isRunning) {
            onReady()
            return
        }
        applyCurrentConfig(onComplete = onReady)
    }

    /**
     * 원격 프록시 모드에서 WebRTC IP 노출 제한이 켜져 있을 때 페이지에 주입할 최선(Best-effort) 가드 스크립트입니다.
     */
    fun buildWebRtcGuardScriptIfNeeded(): String? {
        val config = configStore.config.value
        if (!config.enabled || config.mode != NetworkPrivacyMode.REMOTE_PROXY || !config.blockWebRtcInRemoteMode) {
            return null
        }
        return WEBRTC_BLOCK_SCRIPT
    }

    fun clearDebugLogs() {
        synchronized(debugLogLock) {
            debugRingBuffer.clear()
        }
        _uiState.update { it.copy(debugLogs = emptyList()) }
    }

    fun shutdown() {
        proxyServer.stop()
        dohResolver.clearCache()
    }

    private fun appendDebugLog(entry: NetworkDebugEntry) {
        // 숨김 프로필 창이 활성 상태일 때는 방문 도메인이 전역 디버그 로그에 남지 않도록 기록을 억제합니다.
        if (ActiveWebProfileWindowRegistry.hasActiveHiddenWindow()) {
            return
        }
        val snapshot = synchronized(debugLogLock) {
            if (debugRingBuffer.size >= MAX_DEBUG_ENTRIES) {
                debugRingBuffer.removeFirst()
            }
            debugRingBuffer.addLast(entry)
            debugRingBuffer.toList().asReversed()
        }
        _uiState.update { it.copy(debugLogs = snapshot) }
    }

    private fun buildStatusSummary(config: NetworkPrivacyConfig, active: Boolean, port: Int): String {
        if (!config.enabled || !active) return "비활성화됨 (직접 연결)"
        return when (config.mode) {
            NetworkPrivacyMode.DOH_SPLIT -> {
                val splitLabel = if (config.splitStrategy == TlsSplitStrategy.TLS_RECORD) {
                    "TLS 레코드 분할"
                } else {
                    "TCP SNI 분할"
                }
                "DoH + $splitLabel 활성 (127.0.0.1:$port)"
            }
            NetworkPrivacyMode.REMOTE_PROXY -> {
                val typeLabel = if (config.remoteProxyType == RemoteProxyType.SOCKS5) "SOCKS5" else "HTTP"
                "원격 $typeLabel 프록시 경유 (${config.remoteProxyHost}:${config.remoteProxyPort})"
            }
            NetworkPrivacyMode.OFF -> "비활성화됨 (직접 연결)"
        }
    }

    companion object {
        private const val MAX_DEBUG_ENTRIES = 80

        private val WEBRTC_BLOCK_SCRIPT = """
            (function(){
              try {
                if (window.__mcWebRtcGuard) return;
                window.__mcWebRtcGuard = true;
                var blocked = function() {
                  throw new DOMException('WebRTC is restricted by MultiClone proxy privacy mode.', 'SecurityError');
                };
                try { Object.defineProperty(window, 'RTCPeerConnection', { value: blocked, configurable: false }); } catch (e) {}
                try { Object.defineProperty(window, 'webkitRTCPeerConnection', { value: blocked, configurable: false }); } catch (e) {}
                try { Object.defineProperty(window, 'mozRTCPeerConnection', { value: blocked, configurable: false }); } catch (e) {}
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
