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
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject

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
    private val compiledCosmeticFile = File(cacheDir, "compiled_remote_cosmetic.txt")
    private val compiledScopedFile = File(cacheDir, "compiled_remote_scoped.txt")
    private val compiledPathsFile = File(cacheDir, "compiled_remote_paths.txt")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val builtInRules: ParsedFilterRules = loadBuiltInAssetRules()
    private val prebuiltGenericCosmeticScript: String =
        buildCosmeticInjectionScript(builtInRules.genericCosmeticSelectors.toList())
    private val siteCosmeticScriptCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var matcher: AdBlockRuleMatcher = AdBlockRuleMatcher(
        blockedDomains = builtInRules.blockedDomains,
        exceptionDomains = builtInRules.exceptionDomains,
        genericCosmeticSelectors = builtInRules.genericCosmeticSelectors,
        siteCosmeticSelectors = builtInRules.siteCosmeticSelectors,
        siteScopedBlockedDomains = builtInRules.siteScopedBlockedDomains,
        domainPathRules = builtInRules.domainPathRules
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

    /**
     * 페이지 URL 변경 시 예외 허용 여부를 미리 계산해 둔 호출자용 고속 판정 메서드입니다.
     */
    fun shouldBlockFast(
        requestUrl: String,
        isPageAllowlisted: Boolean,
        isMainFrame: Boolean,
        pageHost: String? = null
    ): Boolean {
        if (!_state.value.enabled) return false
        return matcher.shouldBlockRequestFast(
            requestUrl = requestUrl,
            isPageAllowlisted = isPageAllowlisted,
            isMainFrame = isMainFrame,
            enabled = true,
            pageHost = pageHost
        )
    }

    fun shouldBlockNavigation(
        targetUrl: String,
        pageUrl: String?,
        isRedirect: Boolean = false
    ): Boolean {
        val currentState = _state.value
        return matcher.shouldBlockNavigation(
            targetUrl = targetUrl,
            pageUrl = pageUrl,
            enabled = currentState.enabled,
            userAllowlistedHosts = currentState.allowlistedHosts,
            isRedirect = isRedirect
        )
    }

    fun shouldBlockPopup(
        targetUrl: String,
        pageUrl: String?,
        isUserGesture: Boolean,
        isFromAnchorLink: Boolean,
        anchorExtraUrl: String? = null
    ): Boolean {
        val currentState = _state.value
        return matcher.shouldBlockPopup(
            targetUrl = targetUrl,
            pageUrl = pageUrl,
            isUserGesture = isUserGesture,
            isFromAnchorLink = isFromAnchorLink,
            enabled = currentState.enabled,
            userAllowlistedHosts = currentState.allowlistedHosts,
            anchorExtraUrl = anchorExtraUrl
        )
    }

    fun isVerifiedAnchorForMainLoad(
        targetUrl: String,
        pageUrl: String?,
        isFromAnchorLink: Boolean,
        anchorExtraUrl: String?
    ): Boolean {
        return matcher.isVerifiedAnchorForMainLoad(
            targetUrl = targetUrl,
            pageUrl = pageUrl,
            isFromAnchorLink = isFromAnchorLink,
            anchorExtraUrl = anchorExtraUrl
        )
    }

    /**
     * 광고 도메인 또는 타 도메인 iframe에서 띄우는 가짜 alert/confirm/beforeunload 팝업을 차단합니다.
     */
    fun shouldBlockJsDialog(dialogUrl: String?, pageUrl: String?): Boolean {
        val currentState = _state.value
        if (!currentState.enabled) return false
        val pageHost = AdBlockFilterParser.extractHost(pageUrl)
        if (pageHost != null &&
            AdBlockRuleMatcher.matchesDomainOrParent(pageHost, currentState.allowlistedHosts)
        ) {
            return false
        }
        val dialogHost = AdBlockFilterParser.extractHost(dialogUrl) ?: return false
        if (matcher.shouldBlockNavigation(dialogUrl.orEmpty(), pageUrl, true, currentState.allowlistedHosts)) {
            return true
        }
        if (pageHost != null && !AdBlockRuleMatcher.isSameSiteDomain(pageHost, dialogHost)) {
            return true
        }
        return false
    }

    /**
     * 현재 페이지에 적용할 팝업·배너 CSS 숨김 및 투명 클릭재킹 오버레이 무력화 JS를 생성합니다.
     * 광고 차단이 꺼져 있거나 예외 허용 사이트인 경우 null을 반환합니다.
     */
    fun buildCosmeticScriptForPage(pageUrl: String?): String? {
        val currentState = _state.value
        if (!currentState.enabled) return null
        val pageHost = AdBlockFilterParser.extractHost(pageUrl) ?: return null
        if (currentState.allowlistedHosts.isNotEmpty() &&
            AdBlockRuleMatcher.matchesDomainOrParent(pageHost, currentState.allowlistedHosts)
        ) {
            return null
        }
        val currentMatcher = matcher
        val siteSelectors = currentMatcher.getSiteOnlyCosmeticSelectors(pageHost)
        if (siteSelectors.isEmpty()) {
            return prebuiltGenericCosmeticScript
        }
        siteCosmeticScriptCache[pageHost]?.let { return it }
        val combined = ArrayList<String>(
            currentMatcher.genericCosmeticSelectors.size + siteSelectors.size
        ).apply {
            addAll(currentMatcher.genericCosmeticSelectors)
            addAll(siteSelectors)
        }
        val built = buildCosmeticInjectionScript(combined)
        if (siteCosmeticScriptCache.size >= MAX_COSMETIC_SCRIPT_CACHE_SIZE) {
            siteCosmeticScriptCache.clear()
        }
        siteCosmeticScriptCache[pageHost] = built
        return built
    }

    fun createEmptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "No Content",
            EMPTY_RESPONSE_HEADERS,
            ByteArrayInputStream(EMPTY_BODY)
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
        val remoteSiteCosmetics = LinkedHashMap<String, LinkedHashSet<String>>()
        val remoteScopedBlocked = LinkedHashMap<String, LinkedHashSet<String>>()
        val remotePathRules = LinkedHashMap<String, LinkedHashSet<String>>()
        val succeededSources = mutableListOf<String>()
        val failedSources = mutableListOf<String>()

        for (source in DEFAULT_REMOTE_SOURCES) {
            val result = runCatching {
                downloadAndParseSource(
                    sourceUrl = source.url,
                    blockedOut = remoteBlocked,
                    exceptionsOut = remoteExceptions,
                    siteCosmeticOut = remoteSiteCosmetics,
                    scopedBlockedOut = remoteScopedBlocked,
                    pathRulesOut = remotePathRules
                )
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
        saveCompiledCosmeticRules(remoteSiteCosmetics)
        saveCompiledMapRules(compiledScopedFile, remoteScopedBlocked, "||")
        saveCompiledMapRules(compiledPathsFile, remotePathRules, "||")

        val mergedBlocked = LinkedHashSet<String>(builtInRules.blockedDomains.size + remoteBlocked.size).apply {
            addAll(builtInRules.blockedDomains)
            addAll(remoteBlocked)
        }
        val mergedExceptions = LinkedHashSet<String>(builtInRules.exceptionDomains.size + remoteExceptions.size).apply {
            addAll(builtInRules.exceptionDomains)
            addAll(remoteExceptions)
        }
        val mergedSiteCosmetics = mergeSiteCosmetics(builtInRules.siteCosmeticSelectors, remoteSiteCosmetics)
        val mergedScoped = mergeSiteCosmetics(builtInRules.siteScopedBlockedDomains, remoteScopedBlocked)
        val mergedPaths = mergeSiteCosmetics(builtInRules.domainPathRules, remotePathRules)
        matcher = AdBlockRuleMatcher(
            blockedDomains = mergedBlocked,
            exceptionDomains = mergedExceptions,
            genericCosmeticSelectors = builtInRules.genericCosmeticSelectors,
            siteCosmeticSelectors = mergedSiteCosmetics,
            siteScopedBlockedDomains = mergedScoped,
            domainPathRules = mergedPaths
        )
        siteCosmeticScriptCache.clear()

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
        exceptionsOut: MutableSet<String>,
        siteCosmeticOut: MutableMap<String, LinkedHashSet<String>>,
        scopedBlockedOut: MutableMap<String, LinkedHashSet<String>>,
        pathRulesOut: MutableMap<String, LinkedHashSet<String>>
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
                val parsed = AdBlockFilterParser.parse(reader, includeGenericCosmetic = false)
                blockedOut.addAll(parsed.blockedDomains)
                exceptionsOut.addAll(parsed.exceptionDomains)
                parsed.siteCosmeticSelectors.forEach { (domain, selectors) ->
                    val bucket = siteCosmeticOut.getOrPut(domain) { LinkedHashSet() }
                    selectors.forEach { sel ->
                        if (bucket.size < 100) bucket.add(sel)
                    }
                }
                parsed.siteScopedBlockedDomains.forEach { (pageDomain, targets) ->
                    val bucket = scopedBlockedOut.getOrPut(pageDomain) { LinkedHashSet() }
                    targets.forEach { target ->
                        if (bucket.size < 100) bucket.add(target)
                    }
                }
                parsed.domainPathRules.forEach { (host, paths) ->
                    val bucket = pathRulesOut.getOrPut(host) { LinkedHashSet() }
                    paths.forEach { path ->
                        if (bucket.size < 40) bucket.add(path)
                    }
                }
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

    private fun saveCompiledCosmeticRules(siteCosmetics: Map<String, Set<String>>) {
        val tempFile = File(cacheDir, "compiled_remote_cosmetic.tmp")
        tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            siteCosmetics.forEach { (domain, selectors) ->
                selectors.forEach { selector ->
                    writer.write(domain)
                    writer.write("##")
                    writer.write(selector)
                    writer.newLine()
                }
            }
        }
        if (compiledCosmeticFile.exists()) {
            compiledCosmeticFile.delete()
        }
        tempFile.renameTo(compiledCosmeticFile)
    }

    private fun saveCompiledMapRules(
        targetFile: File,
        rules: Map<String, Set<String>>,
        separator: String
    ) {
        val tempFile = File(cacheDir, "${targetFile.name}.tmp")
        tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            rules.forEach { (key, values) ->
                values.forEach { value ->
                    writer.write(key)
                    writer.write(separator)
                    writer.write(value)
                    writer.newLine()
                }
            }
        }
        if (targetFile.exists()) {
            targetFile.delete()
        }
        tempFile.renameTo(targetFile)
    }

    private fun loadCompiledMapRules(
        sourceFile: File,
        separator: String
    ): LinkedHashMap<String, LinkedHashSet<String>> {
        val result = LinkedHashMap<String, LinkedHashSet<String>>()
        if (!sourceFile.exists()) return result
        sourceFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { line ->
                val sep = line.indexOf(separator)
                if (sep <= 0 || sep + separator.length >= line.length) return@forEach
                val key = line.substring(0, sep)
                val value = line.substring(sep + separator.length)
                result.getOrPut(key) { LinkedHashSet() }.add(value)
            }
        }
        return result
    }

    private fun mergeSiteCosmetics(
        base: Map<String, Set<String>>,
        extra: Map<String, Set<String>>
    ): Map<String, Set<String>> {
        val merged = LinkedHashMap<String, LinkedHashSet<String>>()
        base.forEach { (k, v) -> merged.getOrPut(k) { LinkedHashSet() }.addAll(v) }
        extra.forEach { (k, v) -> merged.getOrPut(k) { LinkedHashSet() }.addAll(v) }
        return merged
    }

    private fun loadCachedRemoteRulesIfExists() {
        if (!compiledRemoteFile.exists() && !compiledCosmeticFile.exists()) return
        runCatching {
            val remoteBlocked = LinkedHashSet<String>()
            val remoteExceptions = LinkedHashSet<String>()
            if (compiledRemoteFile.exists()) {
                compiledRemoteFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.isEmpty()) return@forEach
                        if (line.startsWith("@@||") && line.endsWith("^")) {
                            val domain = line.substring(4, line.length - 1)
                            if (domain.isNotEmpty()) remoteExceptions.add(domain)
                        } else {
                            remoteBlocked.add(line)
                        }
                    }
                }
            }

            val remoteSiteCosmetics = LinkedHashMap<String, LinkedHashSet<String>>()
            if (compiledCosmeticFile.exists()) {
                compiledCosmeticFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        val sep = line.indexOf("##")
                        if (sep <= 0 || sep + 2 >= line.length) return@forEach
                        val domain = line.substring(0, sep)
                        val selector = line.substring(sep + 2)
                        remoteSiteCosmetics.getOrPut(domain) { LinkedHashSet() }.add(selector)
                    }
                }
            }

            val remoteScopedBlocked = loadCompiledMapRules(compiledScopedFile, "||")
            val remotePathRules = loadCompiledMapRules(compiledPathsFile, "||")

            if (remoteBlocked.isNotEmpty() ||
                remoteSiteCosmetics.isNotEmpty() ||
                remoteScopedBlocked.isNotEmpty() ||
                remotePathRules.isNotEmpty()
            ) {
                val mergedBlocked = LinkedHashSet<String>(
                    builtInRules.blockedDomains.size + remoteBlocked.size
                ).apply {
                    addAll(builtInRules.blockedDomains)
                    addAll(remoteBlocked)
                }
                val mergedExceptions = LinkedHashSet<String>(
                    builtInRules.exceptionDomains.size + remoteExceptions.size
                ).apply {
                    addAll(builtInRules.exceptionDomains)
                    addAll(remoteExceptions)
                }
                val mergedSiteCosmetics = mergeSiteCosmetics(
                    builtInRules.siteCosmeticSelectors,
                    remoteSiteCosmetics
                )
                val mergedScoped = mergeSiteCosmetics(
                    builtInRules.siteScopedBlockedDomains,
                    remoteScopedBlocked
                )
                val mergedPaths = mergeSiteCosmetics(
                    builtInRules.domainPathRules,
                    remotePathRules
                )
                matcher = AdBlockRuleMatcher(
                    blockedDomains = mergedBlocked,
                    exceptionDomains = mergedExceptions,
                    genericCosmeticSelectors = builtInRules.genericCosmeticSelectors,
                    siteCosmeticSelectors = mergedSiteCosmetics,
                    siteScopedBlockedDomains = mergedScoped,
                    domainPathRules = mergedPaths
                )
                siteCosmeticScriptCache.clear()
                _state.update {
                    it.copy(
                        remoteRuleCount = remoteBlocked.size,
                        totalRuleCount = mergedBlocked.size
                    )
                }
            }
        }
    }

    private fun loadBuiltInAssetRules(): ParsedFilterRules {
        val domainRules = runCatching {
            context.assets.open(DEFAULT_ASSET_FILE).use { input ->
                InputStreamReader(input, Charsets.UTF_8).use { reader ->
                    AdBlockFilterParser.parse(reader, includeGenericCosmetic = false)
                }
            }
        }.getOrElse {
            AdBlockFilterParser.parse(StringReader(""))
        }
        val cosmeticRules = runCatching {
            context.assets.open(DEFAULT_COSMETIC_ASSET_FILE).use { input ->
                InputStreamReader(input, Charsets.UTF_8).use { reader ->
                    AdBlockFilterParser.parse(reader, includeGenericCosmetic = true)
                }
            }
        }.getOrElse {
            ParsedFilterRules(emptySet(), emptySet())
        }
        return ParsedFilterRules(
            blockedDomains = domainRules.blockedDomains,
            exceptionDomains = domainRules.exceptionDomains,
            genericCosmeticSelectors = cosmeticRules.genericCosmeticSelectors,
            siteCosmeticSelectors = cosmeticRules.siteCosmeticSelectors
        )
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
        private const val DEFAULT_COSMETIC_ASSET_FILE = "adblock_default_cosmetic.txt"
        private const val MAX_REMOTE_LIST_BYTES = 15 * 1024 * 1024
        private const val MAX_COSMETIC_SCRIPT_CACHE_SIZE = 32
        private val EMPTY_BODY = ByteArray(0)
        private val EMPTY_RESPONSE_HEADERS = mapOf("Access-Control-Allow-Origin" to "*")

        fun buildCosmeticInjectionScript(selectors: List<String>): String {
            val safeCss = selectors
                .asSequence()
                .filter { AdBlockFilterParser.isSafeCssSelector(it) }
                .distinct()
                .chunked(40)
                .joinToString("\n") { chunk ->
                    "${chunk.joinToString(",")}{display:none!important;visibility:hidden!important;pointer-events:none!important;}"
                }
            val quotedCss = JSONObject.quote(safeCss)
            return """
                (function(){
                  try {
                    var css = $quotedCss;
                    if (css) {
                      var style = document.getElementById('mc-adblock-style');
                      if (!style) {
                        style = document.createElement('style');
                        style.id = 'mc-adblock-style';
                        (document.head || document.documentElement).appendChild(style);
                      }
                      if (style.textContent !== css) {
                        style.textContent = css;
                      }
                    }
                    if (!window.__mcOverlayGuardInstalled) {
                      window.__mcOverlayGuardInstalled = true;
                      var seen = typeof WeakSet === 'function' ? new WeakSet() : null;
                      var curHost = (window.location && window.location.hostname || '').replace(/^www\./, '').toLowerCase();
                      var dismissWords = /오늘\s*하루\s*보지\s*않기|오늘\s*그만\s*보기|오늘\s*하루\s*열지|24시간\s*(동안\s*)?보지\s*않기|하루\s*동안\s*보지\s*않기|다시\s*보지\s*않기|일주일\s*동안\s*보지\s*않기/;
                      var adTokenRe = /(^|[-_])(ad|ads|adv|banner|popup|pop|floating|float|sticky|mobon|adfit|criteo|taboola|mgid|dable|tenping|coupang|sponsor)($|[-_0-9])/i;
                      var hasExternalLink = function(el) {
                        var anchors = el.tagName === 'A' ? [el] : el.querySelectorAll('a[href]');
                        for (var i = 0; i < anchors.length && i < 12; i++) {
                          var a = anchors[i];
                          var href = (a.getAttribute('href') || '').trim();
                          if (!href) continue;
                          var tgt = (a.getAttribute('target') || '').toLowerCase();
                          if (tgt === '_blank' && href.indexOf('http') === 0) return true;
                          if (href.indexOf('http') === 0 && curHost) {
                            var m = href.match(/^https?:\/\/([^\/:?#]+)/i);
                            if (m && m[1]) {
                              var h = m[1].replace(/^www\./, '').toLowerCase();
                              if (h !== curHost && !h.endsWith('.' + curHost) && !curHost.endsWith('.' + h)) {
                                return true;
                              }
                            }
                          }
                        }
                        return false;
                      };
                      var hideNode = function(el) {
                        el.style.setProperty('display', 'none', 'important');
                        el.style.setProperty('visibility', 'hidden', 'important');
                        el.style.setProperty('pointer-events', 'none', 'important');
                        if (document.body && window.getComputedStyle(document.body).overflow === 'hidden') {
                          document.body.style.setProperty('overflow', 'auto', 'important');
                        }
                      };
                      var inspectEl = function(el, vw, vh) {
                        if (!el || el.nodeType !== 1 || el.id === 'mc-adblock-style') return;
                        if (seen && seen.has(el)) return;
                        var tag = el.tagName;
                        if (tag !== 'DIV' && tag !== 'A' && tag !== 'SECTION' && tag !== 'ASIDE' && tag !== 'IFRAME') return;
                        if (seen) seen.add(el);
                        var st = window.getComputedStyle(el);
                        if (!st || st.display === 'none' || st.visibility === 'hidden') return;
                        var pos = st.position;
                        if (pos !== 'fixed' && pos !== 'absolute' && pos !== 'sticky') return;
                        var rect = el.getBoundingClientRect();
                        if (rect.width < 32 || rect.height < 32) return;
                        var z = parseInt(st.zIndex, 10);
                        var hasFormInput = !!el.querySelector('input[type="text"],input[type="password"],input[type="email"],input[type="search"],input[type="tel"],textarea,select');
                        var hasVideo = !!el.querySelector('video');
                        var rawText = (el.textContent || '').trim();

                        // 1) 투명 전체화면 클릭재킹 오버레이 제거
                        if (pos !== 'sticky' && !isNaN(z) && z >= 900 && el.childElementCount <= 2 && rawText.length === 0) {
                          if (el.childElementCount === 0 || !el.querySelector('input,textarea,button,video,img,canvas,svg,iframe')) {
                            var op = parseFloat(st.opacity);
                            var bg = st.backgroundColor || '';
                            if ((op === 0 || bg === 'rgba(0, 0, 0, 0)' || bg === 'transparent') &&
                                rect.width >= vw * 0.45 && rect.height >= vh * 0.45) {
                              hideNode(el);
                              return;
                            }
                          }
                        }

                        if (hasFormInput || hasVideo) return;

                        // 2) 한국형 '오늘 하루 보지 않기' 레이어 팝업 또는 이미지 중심 광고 모달 제거
                        var idClass = ((el.id || '') + ' ' + (typeof el.className === 'string' ? el.className : '')).toLowerCase();
                        var hasVisualAd = !!el.querySelector('img,iframe,picture,canvas,ins');
                        var extLink = hasExternalLink(el);
                        if (pos !== 'sticky' && rawText.length < 220 && dismissWords.test(rawText) && (hasVisualAd || extLink)) {
                          hideNode(el);
                          return;
                        }
                        if (pos === 'fixed' && !isNaN(z) && z >= 100 && rawText.length <= 40 && extLink && hasVisualAd) {
                          var mainImg = el.querySelector('img,iframe');
                          if (mainImg) {
                            var ir = mainImg.getBoundingClientRect();
                            if (ir.width * ir.height >= rect.width * rect.height * 0.4) {
                              hideNode(el);
                              return;
                            }
                          }
                        }

                        // 3) 상·하단 고정 플로팅 배너 광고 제거 (정상 헤더·내비게이션 제외)
                        var isEdgePinned = (rect.top <= 16) || (rect.bottom >= vh - 16);
                        if ((pos === 'fixed' || pos === 'sticky') && isEdgePinned &&
                            rect.height >= 36 && rect.height <= 185 && rect.width >= vw * 0.5) {
                          var role = (el.getAttribute('role') || '').toLowerCase();
                          if (role === 'navigation' || role === 'banner' || el.querySelector('nav,header')) return;
                          var navLinks = el.querySelectorAll('a');
                          if (navLinks.length >= 4 && !adTokenRe.test(idClass)) return;
                          if (rawText.length <= 45 && hasVisualAd && (extLink || adTokenRe.test(idClass))) {
                            hideNode(el);
                            return;
                          }
                        }
                      };
                      var sweepList = function(list) {
                        var vw = window.innerWidth || 0;
                        var vh = window.innerHeight || 0;
                        if (vw < 100 || vh < 100) return;
                        var maxCount = Math.min(list.length, 60);
                        for (var i = 0; i < maxCount; i++) {
                          inspectEl(list[i], vw, vh);
                        }
                      };
                      var sweepPopupCandidates = function() {
                        var vw = window.innerWidth || 0;
                        var vh = window.innerHeight || 0;
                        if (vw < 100 || vh < 100) return;
                        var candidates = document.querySelectorAll('[id*="pop"],[class*="pop"],[id*="banner"],[class*="banner"],[id*="float"],[class*="float"],[id*="layer"],[class*="layer"],[style*="fixed"]');
                        var maxCount = Math.min(candidates.length, 45);
                        for (var i = 0; i < maxCount; i++) {
                          inspectEl(candidates[i], vw, vh);
                        }
                      };
                      var sweepMediaOverlays = function() {
                        if (typeof document.elementsFromPoint !== 'function') return;
                        var mediaNodes = document.querySelectorAll('video, iframe');
                        if (!mediaNodes || mediaNodes.length === 0) return;
                        var limit = Math.min(mediaNodes.length, 12);
                        for (var i = 0; i < limit; i++) {
                          var m = mediaNodes[i];
                          var mr = m.getBoundingClientRect();
                          if (mr.width < 160 || mr.height < 90) continue;
                          var cx = mr.left + mr.width * 0.5;
                          var cy = mr.top + mr.height * 0.5;
                          if (cx < 0 || cy < 0 || cx > (window.innerWidth || 0) || cy > (window.innerHeight || 0)) continue;
                          var stack = document.elementsFromPoint(cx, cy);
                          for (var k = 0; k < stack.length; k++) {
                            var topEl = stack[k];
                            if (topEl === m || topEl.contains(m)) break;
                            if (topEl.id === 'mc-adblock-style') continue;
                            var tag = topEl.tagName;
                            if (tag !== 'A' && tag !== 'DIV' && tag !== 'SPAN' && tag !== 'SECTION') continue;
                            if ((topEl.textContent || '').trim().length > 0) continue;
                            if (topEl.childElementCount > 2) continue;
                            if (topEl.childElementCount > 0 && topEl.querySelector('button,input,textarea,video,img,svg,canvas,iframe')) continue;
                            var er = topEl.getBoundingClientRect();
                            if (er.width < mr.width * 0.6 || er.height < mr.height * 0.6) continue;
                            var st = window.getComputedStyle(topEl);
                            if (!st) continue;
                            var isPos = (st.position === 'fixed' || st.position === 'absolute');
                            var op = parseFloat(st.opacity);
                            var bg = st.backgroundColor || '';
                            var isTrans = (op === 0) || (bg === 'rgba(0, 0, 0, 0)' || bg === 'transparent');
                            var isExtBlankAnchor = false;
                            if (tag === 'A') {
                              var href = topEl.getAttribute('href') || '';
                              var tgt = (topEl.getAttribute('target') || '').toLowerCase();
                              if (href && (tgt === '_blank' || (href.indexOf('http') === 0 && curHost && href.indexOf(curHost) < 0))) {
                                isExtBlankAnchor = true;
                              }
                            }
                            var z = parseInt(st.zIndex, 10);
                            var isHighTransparentCover = isPos && isTrans && !isNaN(z) && z >= 900;
                            if (isExtBlankAnchor || isHighTransparentCover) {
                              hideNode(topEl);
                            }
                          }
                        }
                      };
                      var scheduleIdle = function(fn) {
                        if (typeof window.requestIdleCallback === 'function') {
                          window.requestIdleCallback(fn, { timeout: 800 });
                        } else {
                          window.setTimeout(fn, 400);
                        }
                      };
                      var runFullSweep = function() {
                        if (!document.body) return;
                        sweepList(document.body.children);
                        sweepPopupCandidates();
                        sweepMediaOverlays();
                      };
                      if (document.body) {
                        scheduleIdle(runFullSweep);
                        window.setTimeout(function() { scheduleIdle(runFullSweep); }, 950);
                      }
                      var pending = [];
                      var scheduled = false;
                      var observer = new MutationObserver(function(mutations) {
                        for (var m = 0; m < mutations.length; m++) {
                          var added = mutations[m].addedNodes;
                          for (var j = 0; j < added.length; j++) {
                            var n = added[j];
                            if (n && n.nodeType === 1 && pending.length < 40) {
                              pending.push(n);
                            }
                          }
                        }
                        if (pending.length === 0 || scheduled) return;
                        scheduled = true;
                        scheduleIdle(function() {
                          scheduled = false;
                          var batch = pending;
                          pending = [];
                          sweepList(batch);
                          sweepMediaOverlays();
                        });
                      });
                      if (document.body) {
                        observer.observe(document.body, { childList: true, subtree: false });
                      }
                    }
                  } catch (e) {}
                })();
            """.trimIndent()
        }

        private val DEFAULT_REMOTE_SOURCES = listOf(
            RemoteFilterSource(
                name = "AdGuard DNS",
                url = "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"
            ),
            RemoteFilterSource(
                name = "List-KR",
                url = "https://cdn.jsdelivr.net/gh/List-KR/List-KR@latest/filter-AdGuard.txt"
            ),
            RemoteFilterSource(
                name = "AdGuard Mobile",
                url = "https://filters.adtidy.org/extension/ublock/filters/11.txt"
            ),
            RemoteFilterSource(
                name = "AdGuard Popups",
                url = "https://filters.adtidy.org/extension/ublock/filters/19.txt"
            )
        )
    }
}
