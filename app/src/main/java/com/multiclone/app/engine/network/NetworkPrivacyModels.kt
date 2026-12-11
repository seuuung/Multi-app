package com.multiclone.app.engine.network

enum class NetworkPrivacyMode {
    OFF,
    DOH_SPLIT,
    REMOTE_PROXY
}

enum class TlsSplitStrategy {
    TCP_SEGMENT,
    TLS_RECORD
}

enum class RemoteProxyType {
    HTTP_CONNECT,
    SOCKS5
}

data class NetworkPrivacyConfig(
    val enabled: Boolean = false,
    val mode: NetworkPrivacyMode = NetworkPrivacyMode.DOH_SPLIT,
    val dohServerUrl: String = DEFAULT_DOH_SERVER_URL,
    val splitStrategy: TlsSplitStrategy = TlsSplitStrategy.TCP_SEGMENT,
    val remoteProxyType: RemoteProxyType = RemoteProxyType.HTTP_CONNECT,
    val remoteProxyHost: String = "",
    val remoteProxyPort: Int = 8080,
    val remoteProxyUsername: String = "",
    val hasRemoteProxyPassword: Boolean = false,
    val fallbackToDirectOnError: Boolean = false,
    val blockWebRtcInRemoteMode: Boolean = true,
    val debugLoggingEnabled: Boolean = false
) {
    val effectiveMode: NetworkPrivacyMode
        get() = if (!enabled) NetworkPrivacyMode.OFF else mode

    companion object {
        const val DEFAULT_DOH_SERVER_URL = "https://cloudflare-dns.com/dns-query"
        const val GOOGLE_DOH_SERVER_URL = "https://dns.google/dns-query"
        const val ADGUARD_DOH_SERVER_URL = "https://dns.adguard-dns.com/dns-query"
    }
}

data class NetworkDebugEntry(
    val timestampMillis: Long,
    val modeLabel: String,
    val targetHost: String,
    val detail: String,
    val isError: Boolean = false
)

data class NetworkPrivacyUiState(
    val config: NetworkPrivacyConfig = NetworkPrivacyConfig(),
    val isProxyOverrideSupported: Boolean = false,
    val isProxyActive: Boolean = false,
    val localProxyPort: Int = 0,
    val statusMessage: String = "비활성화됨 (직접 연결)",
    val lastError: String? = null,
    val debugLogs: List<NetworkDebugEntry> = emptyList()
)
