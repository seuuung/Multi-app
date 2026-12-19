package com.multiclone.app.engine.web

import android.content.Context
import android.os.Bundle
import com.multiclone.app.engine.security.KeystoreSecretBox
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

data class WebNavigationState(
    val lastUrl: String,
    val scrollX: Int = 0,
    val scrollY: Int = 0,
    val savedAtMillis: Long = 0L,
    val historyUrls: List<String> = emptyList(),
    val currentHistoryIndex: Int = -1
)

/**
 * 테스트 가능성을 위해 키-값 저장소를 추상화한 내부 백엔드 인터페이스입니다.
 */
interface NavigationKeyValueStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun removeSync(key: String) = remove(key)
    fun getAllKeys(): Set<String> = emptySet()
}

/**
 * WebView 바이너리 스냅샷 저장을 추상화한 내부 백엔드 인터페이스입니다.
 */
interface NavigationBlobStorage {
    fun readBytes(key: String): ByteArray?
    fun writeBytes(key: String, bytes: ByteArray): Boolean
    fun delete(key: String)
    fun listKeys(): Set<String> = emptySet()
}

/**
 * 탐색 기록(URL 목록 및 WebView 바이너리 스냅샷)을 디스크 저장 전 암호화하기 위한 추상화입니다.
 */
interface NavigationDataCipher {
    fun encryptString(plainText: String): String?
    fun decryptString(cipherText: String): String?
    fun encryptBytes(plainBytes: ByteArray): ByteArray?
    fun decryptBytes(cipherBytes: ByteArray): ByteArray?
}

private class KeystoreNavigationCipher : NavigationDataCipher {
    private val secretBox = KeystoreSecretBox(KEY_ALIAS)

    override fun encryptString(plainText: String): String? =
        runCatching { secretBox.encrypt(plainText) }.getOrNull()

    override fun decryptString(cipherText: String): String? =
        runCatching { secretBox.decrypt(cipherText) }.getOrNull()

    override fun encryptBytes(plainBytes: ByteArray): ByteArray? =
        runCatching { secretBox.encryptBytes(plainBytes) }.getOrNull()

    override fun decryptBytes(cipherBytes: ByteArray): ByteArray? =
        runCatching { secretBox.decryptBytes(cipherBytes) }.getOrNull()

    companion object {
        private const val KEY_ALIAS = "multiclone_web_nav_state_v1"
    }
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

    override fun removeSync(key: String) {
        prefs.edit().remove(key).commit()
    }

    override fun getAllKeys(): Set<String> = prefs.all.keys.toSet()

    companion object {
        private const val PREF_NAME = "multiclone_web_nav_state"
    }
}

internal class FileNavigationBlobStorage(private val rootDir: File) : NavigationBlobStorage {

    override fun readBytes(key: String): ByteArray? {
        val target = resolveFile(key, suffix = ".bin") ?: return null
        if (!target.isFile) return null
        val size = target.length()
        if (size <= 0L || size > MAX_STORED_BLOB_BYTES) return null
        return runCatching { target.readBytes() }.getOrNull()
    }

    override fun writeBytes(key: String, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > MAX_STORED_BLOB_BYTES) return false
        val target = resolveFile(key, suffix = ".bin") ?: return false
        val tmp = resolveFile(key, suffix = ".bin.tmp") ?: return false
        return runCatching {
            if (!rootDir.exists()) {
                rootDir.mkdirs()
            }
            tmp.writeBytes(bytes)
            if (tmp.renameTo(target)) {
                true
            } else {
                // 일부 파일시스템에서 대상 파일 존재 시 renameTo 실패 대응
                if (target.exists()) {
                    secureDeleteFile(target)
                }
                if (tmp.renameTo(target)) {
                    true
                } else {
                    target.writeBytes(bytes)
                    secureDeleteFile(tmp)
                    true
                }
            }
        }.onFailure {
            secureDeleteFile(tmp)
        }.getOrDefault(false)
    }

    override fun delete(key: String) {
        resolveFile(key, suffix = ".bin")?.let { secureDeleteFile(it) }
        resolveFile(key, suffix = ".bin.tmp")?.let { secureDeleteFile(it) }
    }

    override fun listKeys(): Set<String> {
        if (!rootDir.isDirectory) return emptySet()
        val files = rootDir.listFiles() ?: return emptySet()
        val keys = LinkedHashSet<String>()
        for (file in files) {
            if (!file.isFile) continue
            val name = file.name
            when {
                name.endsWith(".bin.tmp") -> keys.add(name.removeSuffix(".bin.tmp"))
                name.endsWith(".bin") -> keys.add(name.removeSuffix(".bin"))
            }
        }
        return keys
    }

    private fun secureDeleteFile(file: File) {
        runCatching {
            if (file.isFile) {
                val len = file.length()
                if (len in 1L..MAX_STORED_BLOB_BYTES) {
                    RandomAccessFile(file, "rw").use { raf ->
                        raf.seek(0L)
                        val zeroBuf = ByteArray(minOf(len.toInt(), 8192))
                        var remaining = len
                        while (remaining > 0L) {
                            val chunk = minOf(remaining, zeroBuf.size.toLong()).toInt()
                            raf.write(zeroBuf, 0, chunk)
                            remaining -= chunk
                        }
                        raf.fd.sync()
                    }
                }
            }
            file.delete()
        }.onFailure {
            runCatching { file.delete() }
        }
    }

    private fun resolveFile(key: String, suffix: String): File? {
        val safeName = sanitizeFileKey(key) ?: return null
        return runCatching {
            val rootCanonical = rootDir.canonicalFile
            val candidate = File(rootCanonical, "$safeName$suffix").canonicalFile
            val rootPrefix = rootCanonical.path.let { path ->
                if (path.endsWith(File.separator)) path else path + File.separator
            }
            if (candidate.path.startsWith(rootPrefix)) candidate else null
        }.getOrNull()
    }

    private fun sanitizeFileKey(rawKey: String): String? {
        if (rawKey.isBlank()) return null
        return if (SAFE_KEY_REGEX.matches(rawKey)) {
            rawKey
        } else {
            sha256Hex(rawKey.toByteArray(Charsets.UTF_8))
        }
    }

    companion object {
        private val SAFE_KEY_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
        // 암호화 헤더 + IV + GCM 태그 여유 포함 상한
        private const val MAX_STORED_BLOB_BYTES = WebViewStateBlobCodec.MAX_STATE_BYTES + 256
    }
}

/**
 * 웹 프로필별로 마지막 방문 페이지(URL), 스크롤 위치(scrollX, scrollY),
 * 정제된 탐색 히스토리(historyUrls/currentHistoryIndex),
 * 그리고 Chromium 네이티브 WebView 상태 바이너리 스냅샷을 암호화해 저장·복원합니다.
 * 보안상 http/https URL만 저장하며, 프로필 삭제 또는 시작 주소 변경 시 동기 덮어쓰기 삭제를 수행합니다.
 */
class WebNavigationStateStore internal constructor(
    private val storage: NavigationKeyValueStorage,
    private val blobStorage: NavigationBlobStorage? = null,
    private val cipher: NavigationDataCipher? = null
) {
    constructor(context: Context) : this(
        storage = SharedPrefsNavigationStorage(context.applicationContext),
        blobStorage = FileNavigationBlobStorage(
            File(context.applicationContext.filesDir, BLOB_DIR_NAME)
        ),
        cipher = KeystoreNavigationCipher()
    )

    private data class SavedSignature(
        val url: String,
        val scrollX: Int,
        val scrollY: Int,
        val historyUrls: List<String>,
        val currentHistoryIndex: Int
    )

    private val lastSavedByProfile = ConcurrentHashMap<String, SavedSignature>()
    private val lastSavedBlobDigestByProfile = ConcurrentHashMap<String, String>()
    private val blobGenerationByProfile = ConcurrentHashMap<String, AtomicLong>()
    private val blobLock = Any()
    private val blobWriteExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "mc-web-nav-blob").apply { isDaemon = true }
    }

    fun saveState(
        profileKey: String,
        url: String?,
        scrollX: Int,
        scrollY: Int,
        savedAtMillis: Long = System.currentTimeMillis(),
        historyUrls: List<String>? = null,
        currentHistoryIndex: Int = -1
    ): Boolean {
        if (profileKey.isBlank()) return false
        val baseSanitized = sanitizeState(url, scrollX, scrollY, savedAtMillis) ?: return false

        val (resolvedHistory, resolvedIndex) = if (historyUrls != null) {
            sanitizeHistory(
                urls = historyUrls,
                currentIndex = currentHistoryIndex,
                fallbackLastUrl = baseSanitized.lastUrl
            )
        } else {
            val existing = loadState(profileKey)
            if (existing != null && existing.historyUrls.isNotEmpty()) {
                existing.historyUrls to existing.currentHistoryIndex
            } else {
                listOf(baseSanitized.lastUrl) to 0
            }
        }

        val signature = SavedSignature(
            url = baseSanitized.lastUrl,
            scrollX = baseSanitized.scrollX,
            scrollY = baseSanitized.scrollY,
            historyUrls = resolvedHistory,
            currentHistoryIndex = resolvedIndex
        )
        if (lastSavedByProfile[profileKey] == signature) {
            return true
        }

        val json = JSONObject().apply {
            put(FIELD_URL, baseSanitized.lastUrl)
            put(FIELD_SCROLL_X, baseSanitized.scrollX)
            put(FIELD_SCROLL_Y, baseSanitized.scrollY)
            put(FIELD_SAVED_AT, baseSanitized.savedAtMillis)
            put(FIELD_HISTORY_URLS, JSONArray(resolvedHistory))
            put(FIELD_HISTORY_INDEX, resolvedIndex)
        }.toString()

        val payloadToStore = if (cipher != null) {
            // 암호화 실패 시 평문으로 폴백하지 않음(Fail-Closed)
            val encrypted = cipher.encryptString(json) ?: return false
            "$ENCRYPTED_JSON_PREFIX$encrypted"
        } else {
            json
        }
        storage.putString(storageKey(profileKey), payloadToStore)
        lastSavedByProfile[profileKey] = signature
        return true
    }

    fun loadState(profileKey: String): WebNavigationState? {
        if (profileKey.isBlank()) return null
        val stored = storage.getString(storageKey(profileKey)) ?: return null
        val rawJson = if (stored.startsWith(ENCRYPTED_JSON_PREFIX)) {
            val activeCipher = cipher ?: return null
            activeCipher.decryptString(stored.removePrefix(ENCRYPTED_JSON_PREFIX)) ?: return null
        } else {
            // 이전 버전 평문 데이터 하위 호환 읽기 (다음 저장 시 암호화 전환)
            stored
        }
        return runCatching {
            val json = JSONObject(rawJson)
            val base = sanitizeState(
                url = json.optString(FIELD_URL, ""),
                scrollX = json.optInt(FIELD_SCROLL_X, 0),
                scrollY = json.optInt(FIELD_SCROLL_Y, 0),
                savedAtMillis = json.optLong(FIELD_SAVED_AT, 0L)
            ) ?: return null

            val historyArray = json.optJSONArray(FIELD_HISTORY_URLS)
            if (historyArray == null || historyArray.length() == 0) {
                base.copy(
                    historyUrls = listOf(base.lastUrl),
                    currentHistoryIndex = 0
                )
            } else {
                val rawHistory = ArrayList<String>(historyArray.length())
                for (i in 0 until historyArray.length()) {
                    val item = historyArray.optString(i, "")
                    if (item.isNotBlank()) {
                        rawHistory.add(item)
                    }
                }
                val rawIndex = json.optInt(FIELD_HISTORY_INDEX, rawHistory.lastIndex)
                val (sanitizedHistory, sanitizedIndex) = sanitizeHistory(
                    urls = rawHistory,
                    currentIndex = rawIndex,
                    fallbackLastUrl = base.lastUrl
                )
                base.copy(
                    historyUrls = sanitizedHistory,
                    currentHistoryIndex = sanitizedIndex
                )
            }
        }.getOrNull()
    }

    /**
     * 백그라운드 I/O 스레드에서 초기 복원용 JSON 상태와 WebView 바이너리 번들을 한 번에 프리로드합니다.
     */
    fun loadInitialSnapshot(profileKey: String): Pair<WebNavigationState?, Bundle?> {
        if (profileKey.isBlank()) return null to null
        return loadState(profileKey) to loadWebViewStateBundle(profileKey)
    }

    fun saveWebViewStateBundle(
        profileKey: String,
        bundle: Bundle,
        async: Boolean = false
    ): Boolean {
        if (profileKey.isBlank() || blobStorage == null) return false
        val entries = WebViewStateBlobCodec.extractBundleEntries(bundle) ?: return false
        return if (async) {
            val generation = nextBlobGeneration(profileKey)
            val store = blobStorage
            blobWriteExecutor.execute {
                val encoded = WebViewStateBlobCodec.encodeEntries(entries) ?: return@execute
                writeBlobIfCurrent(store, profileKey, encoded, generation)
            }
            true
        } else {
            val encoded = WebViewStateBlobCodec.encodeEntries(entries) ?: return false
            saveWebViewStateBytes(profileKey, encoded)
        }
    }

    fun loadWebViewStateBundle(profileKey: String): Bundle? {
        val raw = loadWebViewStateBytes(profileKey) ?: return null
        return WebViewStateBlobCodec.decodeBundle(raw)
    }

    internal fun saveWebViewStateBytes(profileKey: String, bytes: ByteArray): Boolean {
        val store = blobStorage ?: return false
        if (profileKey.isBlank() || bytes.isEmpty() || bytes.size > WebViewStateBlobCodec.MAX_STATE_BYTES) {
            return false
        }
        val generation = nextBlobGeneration(profileKey)
        return writeBlobIfCurrent(store, profileKey, bytes, generation)
    }

    internal fun saveWebViewStateBytesAsync(profileKey: String, bytes: ByteArray) {
        val store = blobStorage ?: return
        if (profileKey.isBlank() || bytes.isEmpty() || bytes.size > WebViewStateBlobCodec.MAX_STATE_BYTES) {
            return
        }
        val generation = nextBlobGeneration(profileKey)
        blobWriteExecutor.execute {
            writeBlobIfCurrent(store, profileKey, bytes, generation)
        }
    }

    internal fun loadWebViewStateBytes(profileKey: String): ByteArray? {
        val store = blobStorage ?: return null
        if (profileKey.isBlank()) return null
        val stored = synchronized(blobLock) {
            store.readBytes(profileKey)
        } ?: return null

        return if (hasEncryptedBlobHeader(stored)) {
            val activeCipher = cipher ?: return null
            val cipherBody = stored.copyOfRange(ENCRYPTED_BLOB_MAGIC.size, stored.size)
            activeCipher.decryptBytes(cipherBody)
        } else {
            // 이전 버전 평문 MCWS 스냅샷 하위 호환 읽기
            stored
        }
    }

    fun clearWebViewStateBlob(profileKey: String) {
        if (profileKey.isBlank()) return
        nextBlobGeneration(profileKey)
        synchronized(blobLock) {
            lastSavedBlobDigestByProfile.remove(profileKey)
            blobStorage?.delete(profileKey)
        }
    }

    fun toolbarMode(profileKey: String): WebToolbarMode? {
        val value = storage.getString(TOOLBAR_PREFIX + profileKey)
        if (value == "session") return null
        return WebToolbarMode.entries.find { it.name == value } ?: WebToolbarMode.AUTO
    }

    fun saveToolbarMode(profileKey: String, mode: WebToolbarMode?) {
        storage.putString(TOOLBAR_PREFIX + profileKey, mode?.name ?: "session")
    }

    fun clearToolbarMode(profileKey: String) {
        storage.remove(TOOLBAR_PREFIX + profileKey)
    }

    fun clearState(profileKey: String) {
        if (profileKey.isBlank()) return
        lastSavedByProfile.remove(profileKey)
        storage.removeSync(storageKey(profileKey))
        clearWebViewStateBlob(profileKey)
    }

    /**
     * Room DB에 등록되지 않은 고아(Orphan) 탐색 기록 키 및 스냅샷 파일을 모두 안전 삭제합니다.
     */
    fun purgeOrphanedStates(validProfileKeys: Set<String>): Int {
        var purged = 0
        for (rawKey in storage.getAllKeys()) {
            if (rawKey.startsWith(TOOLBAR_PREFIX)) {
                val key = rawKey.removePrefix(TOOLBAR_PREFIX)
                if (key !in validProfileKeys) {
                    clearToolbarMode(key)
                    purged++
                }
                continue
            }
            if (!rawKey.startsWith(KEY_PREFIX)) continue
            val profileKey = rawKey.removePrefix(KEY_PREFIX)
            if (profileKey !in validProfileKeys) {
                clearState(profileKey)
                purged++
            }
        }
        val blobKeys = synchronized(blobLock) {
            blobStorage?.listKeys().orEmpty()
        }
        for (blobKey in blobKeys) {
            if (blobKey !in validProfileKeys) {
                clearWebViewStateBlob(blobKey)
                purged++
            }
        }
        return purged
    }

    private fun writeBlobIfCurrent(
        store: NavigationBlobStorage,
        profileKey: String,
        plainBytes: ByteArray,
        expectedGeneration: Long
    ): Boolean {
        val digest = sha256Hex(plainBytes)
        val payloadToWrite = if (cipher != null) {
            val encrypted = cipher.encryptBytes(plainBytes) ?: return false
            ByteArray(ENCRYPTED_BLOB_MAGIC.size + encrypted.size).apply {
                System.arraycopy(ENCRYPTED_BLOB_MAGIC, 0, this, 0, ENCRYPTED_BLOB_MAGIC.size)
                System.arraycopy(encrypted, 0, this, ENCRYPTED_BLOB_MAGIC.size, encrypted.size)
            }
        } else {
            plainBytes
        }

        synchronized(blobLock) {
            if (currentBlobGeneration(profileKey) != expectedGeneration) {
                return false
            }
            if (lastSavedBlobDigestByProfile[profileKey] == digest) {
                return true
            }
            val written = store.writeBytes(profileKey, payloadToWrite)
            if (written) {
                lastSavedBlobDigestByProfile[profileKey] = digest
            }
            return written
        }
    }

    private fun hasEncryptedBlobHeader(bytes: ByteArray): Boolean {
        if (bytes.size <= ENCRYPTED_BLOB_MAGIC.size) return false
        for (i in ENCRYPTED_BLOB_MAGIC.indices) {
            if (bytes[i] != ENCRYPTED_BLOB_MAGIC[i]) return false
        }
        return true
    }

    private fun nextBlobGeneration(profileKey: String): Long =
        blobGenerationByProfile.computeIfAbsent(profileKey) { AtomicLong(0L) }.incrementAndGet()

    private fun currentBlobGeneration(profileKey: String): Long =
        blobGenerationByProfile[profileKey]?.get() ?: 0L

    companion object {
        private const val TOOLBAR_PREFIX = "toolbar_mode_"
        private const val KEY_PREFIX = "nav_state_"
        private const val BLOB_DIR_NAME = "web_nav_state"
        private const val ENCRYPTED_JSON_PREFIX = "enc:v1:"
        private val ENCRYPTED_BLOB_MAGIC = byteArrayOf(
            'M'.code.toByte(),
            'C'.code.toByte(),
            'E'.code.toByte(),
            '1'.code.toByte()
        )
        private const val FIELD_URL = "url"
        private const val FIELD_SCROLL_X = "scrollX"
        private const val FIELD_SCROLL_Y = "scrollY"
        private const val FIELD_SAVED_AT = "savedAt"
        private const val FIELD_HISTORY_URLS = "historyUrls"
        private const val FIELD_HISTORY_INDEX = "historyIndex"
        const val MAX_HISTORY_ENTRIES = 50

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

        fun sanitizeHistory(
            urls: List<String>,
            currentIndex: Int,
            fallbackLastUrl: String,
            maxEntries: Int = MAX_HISTORY_ENTRIES
        ): Pair<List<String>, Int> {
            val safeMax = maxEntries.coerceAtLeast(1)
            val filtered = ArrayList<String>(urls.size)
            var mappedIndex = -1

            for (i in urls.indices) {
                val trimmed = urls[i].trim()
                val lower = trimmed.lowercase()
                val isValid = trimmed.isNotEmpty() &&
                    (lower.startsWith("https://") || lower.startsWith("http://")) &&
                    !isTransientInterstitialUrl(trimmed)

                if (isValid) {
                    if (filtered.isEmpty() || filtered.last() != trimmed) {
                        filtered.add(trimmed)
                    }
                    if (i == currentIndex) {
                        mappedIndex = filtered.lastIndex
                    }
                } else if (i == currentIndex) {
                    mappedIndex = filtered.lastIndex
                }
            }

            if (filtered.isEmpty()) {
                return listOf(fallbackLastUrl) to 0
            }

            if (mappedIndex < 0) {
                mappedIndex = if (currentIndex in urls.indices) {
                    0
                } else {
                    filtered.lastIndex
                }
            }
            mappedIndex = mappedIndex.coerceIn(0, filtered.lastIndex)

            if (filtered.size <= safeMax) {
                return filtered to mappedIndex
            }

            val maxForward = minOf(filtered.lastIndex - mappedIndex, safeMax / 3)
            var windowEnd = (mappedIndex + maxForward).coerceAtMost(filtered.lastIndex)
            val windowStart = (windowEnd - safeMax + 1).coerceAtLeast(0)
            windowEnd = (windowStart + safeMax - 1).coerceAtMost(filtered.lastIndex)

            val sliced = filtered.subList(windowStart, windowEnd + 1).toList()
            val slicedIndex = (mappedIndex - windowStart).coerceIn(0, sliced.lastIndex)
            return sliced to slicedIndex
        }
    }
}

private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val chars = CharArray(digest.size * 2)
    val hex = "0123456789abcdef"
    for (i in digest.indices) {
        val v = digest[i].toInt() and 0xFF
        chars[i * 2] = hex[v ushr 4]
        chars[i * 2 + 1] = hex[v and 0x0F]
    }
    return String(chars)
}
