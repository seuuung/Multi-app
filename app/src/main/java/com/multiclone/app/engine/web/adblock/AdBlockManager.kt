package com.multiclone.app.engine.web.adblock

import android.content.Context
import android.webkit.WebResourceResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStreamReader
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL

data class AdBlockUiState(
    val enabled: Boolean = true,
    val allowlistedHosts: Set<String> = emptySet(),
    val builtInRuleCount: Int = 0,
    val remoteRuleCount: Int = 0,
    val totalRuleCount: Int = 0,
    val lastUpdatedMillis: Long = 0L,
    val isUpdating: Boolean = false,
    val statusMessage: String = ""
)

data class AdBlockUpdateResult(
    val success: Boolean,
    val remoteRuleCount: Int,
    val totalRuleCount: Int,
    val message: String
)

/**
 * 웹 컨테이너(WebView) 전용 광고 차단 엔진·필터 저장소·공개 필터 업데이터를 관리합니다.
 * - 오프라인 기본 경량 필터(assets/adblock_default_domains.txt)를 즉시 적용합니다.
 * - 설정에서 AdGuard DNS 및 List-KR 공개 필터를 HTTPS로 내려받아 규칙을 최신화할 수 있습니다.
 * - 전역 ON/OFF와 사이트별 예외 허용(Allowlist)을 실시간 반영합니다.
 */
class AdBlockManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val cacheDir = File(context.filesDir, "adblock").apply { mkdirs() }
    private val compiledRemoteFile = File(cacheDir, "compiled_remote_rules.txt")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val builtInRules: ParsedFilterRules = loadBuiltInAssetRules()

    @Volatile
    private var matcher: AdBlockRuleMatcher = AdBlockRuleMatcher(
        blockedDomains = builtInRules.blockedDomains,
        exceptionDomains = builtInRules.exceptionDomains
    )

    private val _state = MutableStateFlow(
        AdBlockUiState(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            allowlistedHosts = readAllowlistedHosts(),
            builtInRuleCount = builtInRules.blockedDomains.size,
            remoteRuleCount = 0,
            totalRuleCount = builtInRules.blockedDomains.size,
            lastUpdatedMillis = prefs.getLong(KEY_LAST_UPDATED_MILLIS, 0L)
        )
    )
    val state: StateFlow<AdBlockUiState> = _state.asStateFlow()

    init {
        ioScope.launch {
            loadCachedRemoteRulesIfExists()
        }
    }

    fun isEnabled(): Boolean = _state.value.enabled

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.update { it.copy(enabled = enabled) }
    }

    fun isSiteAllowlisted(urlOrHost: String?): Boolean {
        val host = AdBlockFilterParser.extractHost(urlOrHost)
            ?: AdBlockFilterParser.normalizeHost(urlOrHost)
            ?: return false
        return AdBlockRuleMatcher.matchesDomainOrParent(host, _state.value.allowlistedHosts)
    }

    fun setSiteAllowlisted(urlOrHost: String?, allowlisted: Boolean): String? {
        val host = AdBlockFilterParser.extractHost(urlOrHost)
            ?: AdBlockFilterParser.normalizeHost(urlOrHost)
            ?: return null
        val updated = _state.value.allowlistedHosts.toMutableSet()
        if (allowlisted) {
            updated.add(host)
        } else {
            updated.remove(host)
        }
        prefs.edit().putStringSet(KEY_ALLOWLISTED_HOSTS, updated).apply()
        _state.update { it.copy(allowlistedHosts = updated.toSortedSet()) }
        return host
    }

    fun removeAllowlistedHost(host: String) {
        setSiteAllowlisted(host, allowlisted = false)
    }

    fun shouldBlock(requestUrl: String, pageUrl: String?, isMainFrame: Boolean): Boolean {
        val currentState = _state.value
        return matcher.shouldBlockRequest(
            requestUrl = requestUrl,
            pageUrl = pageUrl,
            isMainFrame = isMainFrame,
            enabled = currentState.enabled,
            userAllowlistedHosts = currentState.allowlistedHosts
        )
    }

    fun shouldBlockNavigation(targetUrl: String, pageUrl: String?): Boolean {
        val currentState = _state.value
        return matcher.shouldBlockNavigation(
            targetUrl = targetUrl,
            pageUrl = pageUrl,
            enabled = currentState.enabled,
            userAllowlistedHosts = currentState.allowlistedHosts
        )
    }

    fun shouldBlockPopup(
        targetUrl: String,
        pageUrl: String?,
        isUserGesture: Boolean,
        isFromAnchorLink: Boolean
    ): Boolean {
        val currentState = _state.value
        return matcher.shouldBlockPopup(
            targetUrl = targetUrl,
            pageUrl = pageUrl,
            isUserGesture = isUserGesture,
            isFromAnchorLink = isFromAnchorLink,
            enabled = currentState.enabled,
            userAllowlistedHosts = currentState.allowlistedHosts
        )
    }

    fun createEmptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    suspend fun updateRemoteFilters(): AdBlockUpdateResult = withContext(Dispatchers.IO) {
        if (_state.value.isUpdating) {
            return@withContext AdBlockUpdateResult(
                success = false,
                remoteRuleCount = _state.value.remoteRuleCount,
                totalRuleCount = _state.value.totalRuleCount,
                message = "이미 필터 목록을 업데이트 중입니다."
            )
        }

        _state.update { it.copy(isUpdating = true, statusMessage = "공개 광고 필터 내려받는 중...") }

        val remoteBlocked = LinkedHashSet<String>()
        val remoteExceptions = LinkedHashSet<String>()
        val succeededSources = mutableListOf<String>()
        val failedSources = mutableListOf<String>()

        for (source in DEFAULT_REMOTE_SOURCES) {
            val result = runCatching {
                downloadAndParseSource(source.url, remoteBlocked, remoteExceptions)
            }
            if (result.isSuccess) {
                succeededSources.add(source.name)
            } else {
                failedSources.add(source.name)
            }
        }

        if (succeededSources.isEmpty() || remoteBlocked.isEmpty()) {
            val errMsg = "필터 목록을 불러오지 못했습니다. 네트워크 연결을 확인해 주세요."
            _state.update { it.copy(isUpdating = false, statusMessage = errMsg) }
            return@withContext AdBlockUpdateResult(
                success = false,
                remoteRuleCount = _state.value.remoteRuleCount,
                totalRuleCount = _state.value.totalRuleCount,
                message = errMsg
            )
        }

        saveCompiledRemoteRules(remoteBlocked, remoteExceptions)
        val mergedBlocked = LinkedHashSet<String>(builtInRules.blockedDomains.size + remoteBlocked.size).apply {
            addAll(builtInRules.blockedDomains)
            addAll(remoteBlocked)
        }
        val mergedExceptions = LinkedHashSet<String>(builtInRules.exceptionDomains.size + remoteExceptions.size).apply {
            addAll(builtInRules.exceptionDomains)
            addAll(remoteExceptions)
        }
        matcher = AdBlockRuleMatcher(
            blockedDomains = mergedBlocked,
            exceptionDomains = mergedExceptions
        )

        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_UPDATED_MILLIS, now).apply()

        val summary = if (failedSources.isEmpty()) {
            "${succeededSources.joinToString(" · ")} 업데이트 완료"
        } else {
            "${succeededSources.joinToString(", ")} 적용 (${failedSources.joinToString(", ")} 실패)"
        }

        _state.update {
            it.copy(
                remoteRuleCount = remoteBlocked.size,
                totalRuleCount = mergedBlocked.size,
                lastUpdatedMillis = now,
                isUpdating = false,
                statusMessage = summary
            )
        }

        AdBlockUpdateResult(
            success = true,
            remoteRuleCount = remoteBlocked.size,
            totalRuleCount = mergedBlocked.size,
            message = summary
        )
    }

    private fun downloadAndParseSource(
        sourceUrl: String,
        blockedOut: MutableSet<String>,
        exceptionsOut: MutableSet<String>
    ) {
        require(sourceUrl.startsWith("https://")) { "HTTPS 필터 주소만 허용됩니다." }
        val connection = (URL(sourceUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MultiClone-Android-AdBlock/1.0")
        }
        try {
            val code = connection.responseCode
            if (!connection.url.protocol.equals("https", ignoreCase = true)) {
                throw IllegalStateException("비보안 HTTP 리다이렉트가 차단되었습니다.")
            }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val boundedBytes = readBoundedStream(connection.inputStream, MAX_REMOTE_LIST_BYTES)
            InputStreamReader(ByteArrayInputStream(boundedBytes), Charsets.UTF_8).use { reader ->
                val parsed = AdBlockFilterParser.parse(reader)
                blockedOut.addAll(parsed.blockedDomains)
                exceptionsOut.addAll(parsed.exceptionDomains)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun readBoundedStream(input: java.io.InputStream, maxBytes: Int): ByteArray {
        BufferedInputStream(input).use { bis ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = bis.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("필터 파일 크기가 허용 한도를 초과했습니다.")
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun saveCompiledRemoteRules(blocked: Set<String>, exceptions: Set<String>) {
        val tempFile = File(cacheDir, "compiled_remote_rules.tmp")
        tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            exceptions.forEach { domain ->
                writer.write("@@||")
                writer.write(domain)
                writer.write("^")
                writer.newLine()
            }
            blocked.forEach { domain ->
                writer.write(domain)
                writer.newLine()
            }
        }
        if (compiledRemoteFile.exists()) {
            compiledRemoteFile.delete()
        }
        tempFile.renameTo(compiledRemoteFile)
    }

    private fun loadCachedRemoteRulesIfExists() {
        if (!compiledRemoteFile.exists()) return
        runCatching {
            compiledRemoteFile.bufferedReader(Charsets.UTF_8).use { reader ->
                val parsed = AdBlockFilterParser.parse(reader)
                if (parsed.blockedDomains.isNotEmpty()) {
                    val mergedBlocked = LinkedHashSet<String>(
                        builtInRules.blockedDomains.size + parsed.blockedDomains.size
                    ).apply {
                        addAll(builtInRules.blockedDomains)
                        addAll(parsed.blockedDomains)
                    }
                    val mergedExceptions = LinkedHashSet<String>(
                        builtInRules.exceptionDomains.size + parsed.exceptionDomains.size
                    ).apply {
                        addAll(builtInRules.exceptionDomains)
                        addAll(parsed.exceptionDomains)
                    }
                    matcher = AdBlockRuleMatcher(
                        blockedDomains = mergedBlocked,
                        exceptionDomains = mergedExceptions
                    )
                    _state.update {
                        it.copy(
                            remoteRuleCount = parsed.blockedDomains.size,
                            totalRuleCount = mergedBlocked.size
                        )
                    }
                }
            }
        }
    }

    private fun loadBuiltInAssetRules(): ParsedFilterRules {
        return runCatching {
            context.assets.open(DEFAULT_ASSET_FILE).use { input ->
                InputStreamReader(input, Charsets.UTF_8).use { reader ->
                    AdBlockFilterParser.parse(reader)
                }
            }
        }.getOrElse {
            AdBlockFilterParser.parse(StringReader(""))
        }
    }

    private fun readAllowlistedHosts(): Set<String> {
        val raw = prefs.getStringSet(KEY_ALLOWLISTED_HOSTS, emptySet()).orEmpty()
        return raw.mapNotNull { AdBlockFilterParser.normalizeHost(it) }.toSortedSet()
    }

    private data class RemoteFilterSource(
        val name: String,
        val url: String
    )

    companion object {
        private const val PREF_NAME = "multiclone_adblock_prefs"
        private const val KEY_ENABLED = "adblock_enabled"
        private const val KEY_ALLOWLISTED_HOSTS = "adblock_allowlisted_hosts"
        private const val KEY_LAST_UPDATED_MILLIS = "adblock_last_updated_millis"
        private const val DEFAULT_ASSET_FILE = "adblock_default_domains.txt"
        private const val MAX_REMOTE_LIST_BYTES = 15 * 1024 * 1024

        private val DEFAULT_REMOTE_SOURCES = listOf(
            RemoteFilterSource(
                name = "AdGuard DNS",
                url = "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"
            ),
            RemoteFilterSource(
                name = "List-KR",
                url = "https://cdn.jsdelivr.net/gh/List-KR/List-KR@latest/filter-AdGuard.txt"
            )
        )
    }
}
