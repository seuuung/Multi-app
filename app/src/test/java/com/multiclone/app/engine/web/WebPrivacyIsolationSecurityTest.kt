package com.multiclone.app.engine.web

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Base64

class WebPrivacyIsolationSecurityTest {

    private class FakeKeyValueStorage : NavigationKeyValueStorage {
        val map = linkedMapOf<String, String>()
        var syncRemoveCount: Int = 0

        override fun getString(key: String): String? = map[key]

        override fun putString(key: String, value: String) {
            map[key] = value
        }

        override fun remove(key: String) {
            map.remove(key)
        }

        override fun removeSync(key: String) {
            syncRemoveCount++
            map.remove(key)
        }

        override fun getAllKeys(): Set<String> = map.keys.toSet()
    }

    private class TestXorCipher(
        private val mask: Byte = 0x5A,
        var failEncrypt: Boolean = false
    ) : NavigationDataCipher {
        private fun xor(bytes: ByteArray): ByteArray =
            ByteArray(bytes.size) { i -> (bytes[i].toInt() xor mask.toInt()).toByte() }

        override fun encryptString(plainText: String): String? {
            if (failEncrypt) return null
            return Base64.getEncoder().encodeToString(xor(plainText.toByteArray(Charsets.UTF_8)))
        }

        override fun decryptString(cipherText: String): String? {
            return runCatching {
                String(xor(Base64.getDecoder().decode(cipherText)), Charsets.UTF_8)
            }.getOrNull()
        }

        override fun encryptBytes(plainBytes: ByteArray): ByteArray? {
            if (failEncrypt) return null
            return xor(plainBytes)
        }

        override fun decryptBytes(cipherBytes: ByteArray): ByteArray? = xor(cipherBytes)
    }

    private class FakeWindow(
        override val windowProfileKey: String,
        override val isHiddenWindow: Boolean
    ) : PurgeableWebWindow {
        var purgeCount: Int = 0
        override fun purgeAndCloseForDeletion() {
            purgeCount++
        }
    }

    @After
    fun tearDown() {
        ActiveWebProfileWindowRegistry.clearAllForTest()
    }

    @Test
    fun activeWindowRegistryPurgesOnlyTargetProfileAndTracksHiddenState() = runBlocking {
        val hiddenA1 = FakeWindow("mc_web_hidden_a", isHiddenWindow = true)
        val hiddenA2 = FakeWindow("mc_web_hidden_a", isHiddenWindow = true)
        val normalB = FakeWindow("mc_web_normal_b", isHiddenWindow = false)

        ActiveWebProfileWindowRegistry.register(hiddenA1)
        ActiveWebProfileWindowRegistry.register(hiddenA1) // 중복 등록 무시
        ActiveWebProfileWindowRegistry.register(hiddenA2)
        ActiveWebProfileWindowRegistry.register(normalB)

        assertTrue(ActiveWebProfileWindowRegistry.hasActiveHiddenWindow())

        val purged = ActiveWebProfileWindowRegistry.terminateAndPurge(
            profileKey = "mc_web_hidden_a",
            runOnMain = false
        )

        assertEquals(2, purged)
        assertEquals(1, hiddenA1.purgeCount)
        assertEquals(1, hiddenA2.purgeCount)
        assertEquals(0, normalB.purgeCount)
        assertFalse(ActiveWebProfileWindowRegistry.hasActiveHiddenWindow())
    }

    @Test
    fun encryptsNavigationJsonAndBinarySnapshotAtRestWithoutPlaintextLeak() {
        val tempDir = Files.createTempDirectory("mc_nav_sec_enc").toFile()
        try {
            val kv = FakeKeyValueStorage()
            val blob = FileNavigationBlobStorage(tempDir)
            val cipher = TestXorCipher()
            val store = WebNavigationStateStore(kv, blob, cipher)

            val secretUrl = "https://secret.example.com/private/account?token=hidden123"
            assertTrue(
                store.saveState(
                    profileKey = "mc_web_p1",
                    url = secretUrl,
                    scrollX = 0,
                    scrollY = 420,
                    savedAtMillis = 1000L,
                    historyUrls = listOf("https://secret.example.com/login", secretUrl),
                    currentHistoryIndex = 1
                )
            )

            val rawJson = kv.map["nav_state_mc_web_p1"]
            assertNotNull(rawJson)
            assertTrue(rawJson!!.startsWith("enc:v1:"))
            assertFalse(rawJson.contains("secret.example.com"))
            assertFalse(rawJson.contains("hidden123"))

            val restoredState = store.loadState("mc_web_p1")
            assertNotNull(restoredState)
            assertEquals(secretUrl, restoredState!!.lastUrl)
            assertEquals(420, restoredState.scrollY)
            assertEquals(2, restoredState.historyUrls.size)

            val plainBlob = "MCWS_SENSITIVE_SESSION_PAYLOAD_999".toByteArray(Charsets.UTF_8)
            assertTrue(store.saveWebViewStateBytes("mc_web_p1", plainBlob))

            val rawFile = File(tempDir, "mc_web_p1.bin")
            assertTrue(rawFile.isFile)
            val onDiskBytes = rawFile.readBytes()
            assertEquals("MCE1", String(onDiskBytes, 0, 4, Charsets.US_ASCII))
            assertFalse(String(onDiskBytes, Charsets.UTF_8).contains("SENSITIVE_SESSION_PAYLOAD"))

            val restoredBlob = store.loadWebViewStateBytes("mc_web_p1")
            assertArrayEquals(plainBlob, restoredBlob)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun failsClosedWithoutWritingPlaintextWhenEncryptionFails() {
        val tempDir = Files.createTempDirectory("mc_nav_sec_failclosed").toFile()
        try {
            val kv = FakeKeyValueStorage()
            val blob = FileNavigationBlobStorage(tempDir)
            val cipher = TestXorCipher(failEncrypt = true)
            val store = WebNavigationStateStore(kv, blob, cipher)

            assertFalse(store.saveState("mc_web_fail", "https://private.example.com/inbox", 0, 100))
            assertTrue(kv.map.isEmpty())

            val payload = "RAW_WEBVIEW_STATE".toByteArray(Charsets.UTF_8)
            assertFalse(store.saveWebViewStateBytes("mc_web_fail", payload))
            assertFalse(File(tempDir, "mc_web_fail.bin").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun readsLegacyPlaintextEntriesForBackwardCompatibility() {
        val tempDir = Files.createTempDirectory("mc_nav_sec_legacy").toFile()
        try {
            val kv = FakeKeyValueStorage()
            kv.putString(
                "nav_state_mc_web_old",
                """{"url":"https://legacy.example.com/home","scrollX":5,"scrollY":250,"savedAt":500}"""
            )
            val legacyBytes = "LEGACY_MCWS_BYTES".toByteArray(Charsets.UTF_8)
            File(tempDir, "mc_web_old.bin").writeBytes(legacyBytes)

            val store = WebNavigationStateStore(kv, FileNavigationBlobStorage(tempDir), TestXorCipher())
            val state = store.loadState("mc_web_old")
            assertNotNull(state)
            assertEquals("https://legacy.example.com/home", state!!.lastUrl)
            assertEquals(250, state.scrollY)
            assertArrayEquals(legacyBytes, store.loadWebViewStateBytes("mc_web_old"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun clearStateAndPurgeOrphanedStatesRemoveDiskFilesAndKeepValidProfiles() {
        val tempDir = Files.createTempDirectory("mc_nav_sec_purge").toFile()
        try {
            val kv = FakeKeyValueStorage()
            val blob = FileNavigationBlobStorage(tempDir)
            val store = WebNavigationStateStore(kv, blob, TestXorCipher())

            store.saveState("mc_web_keep", "https://keep.example.com/page", 0, 50)
            store.saveWebViewStateBytes("mc_web_keep", "KEEP_BLOB".toByteArray())

            store.saveState("mc_web_orphan_1", "https://orphan1.example.com", 0, 10)
            store.saveWebViewStateBytes("mc_web_orphan_1", "ORPHAN1_BLOB".toByteArray())

            store.saveWebViewStateBytes("mc_web_orphan_blob_only", "ORPHAN2_BLOB".toByteArray())

            val purgedCount = store.purgeOrphanedStates(setOf("mc_web_keep"))
            assertTrue(purgedCount >= 2)

            assertNotNull(store.loadState("mc_web_keep"))
            assertNotNull(store.loadWebViewStateBytes("mc_web_keep"))
            assertTrue(File(tempDir, "mc_web_keep.bin").isFile)

            assertNull(store.loadState("mc_web_orphan_1"))
            assertFalse(File(tempDir, "mc_web_orphan_1.bin").exists())
            assertFalse(File(tempDir, "mc_web_orphan_blob_only.bin").exists())

            store.clearState("mc_web_keep")
            assertTrue(kv.syncRemoveCount >= 2)
            assertNull(store.loadState("mc_web_keep"))
            assertFalse(File(tempDir, "mc_web_keep.bin").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
