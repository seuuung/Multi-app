package com.multiclone.app.engine.axml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.ZipFile

class SpaceTemplateTest {
    private fun patched(internet: Boolean): Map<String, List<Map<String, String?>>> {
        val bytes = ZipFile(System.getProperty("multiclone.spaceTemplate")).use {
            it.getInputStream(it.getEntry("AndroidManifest.xml")).readBytes()
        }
        val source = SpaceSource("org.example.source", "sha256:" + "ab".repeat(32), internet,
            listOf("org.example.First", "org.example.Second"),
            listOf("org.example.Worker"), listOf("org.example.Listener"),
            mapOf("org.example.Store" to "org.example.source.store"))
        val patched = ManifestPatcher().patch(bytes, ManifestPatchRequest(
            "com.multiclone.space", "com.example.instance", "space", "내 공간", source
        ))
        val doc = BinaryXmlDocument.parse(patched.patchedBytes)
        return doc.chunks.filterIsInstance<StartElementChunk>().groupBy(
            { doc.getString(it.nameIndex).orEmpty() },
            { tag -> tag.attributes.associate { attr ->
                doc.getString(attr.nameIndex).orEmpty() to
                    (doc.getStringAttributeValue(attr) ?: attr.valueData.toString())
            } }
        )
    }

    @Test
    fun bindsOnlySelectedSourceAndKeepsInternalScreensPrivate() {
        val tags = patched(false)
        assertFalse(tags.containsKey("uses-permission"))
        assertEquals("org.example.source", tags.getValue("package").single()["name"])
        val meta = tags.getValue("meta-data").associate { it["name"] to it["value"] }
        assertEquals("org.example.source", meta["source"])
        assertEquals("sha256:" + "ab".repeat(32), meta["certificate"])
        val guest = tags.getValue("activity").filter { it["name"]!!.startsWith("org.example.") }
        assertEquals(2, guest.size)
        assertTrue(guest.all { it["exported"] == "0" })
    }

    @Test
    fun internalComponentsArePrivateAndProviderUsesInstanceAuthority() {
        val tags = patched(false)
        for (tag in listOf("service", "receiver", "provider")) {
            assertEquals("0", tags.getValue(tag).single()["exported"])
        }
        assertEquals("com.example.instance.store", tags.getValue("provider").single()["authorities"])
    }

    @Test
    fun retainsOnlyInternetForOnlineSource() {
        assertEquals("android.permission.INTERNET", patched(true).getValue("uses-permission").single()["name"])
    }
}
