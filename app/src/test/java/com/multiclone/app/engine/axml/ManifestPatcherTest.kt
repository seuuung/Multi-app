package com.multiclone.app.engine.axml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class ManifestPatcherTest {

    @Test
    fun patchUtf8Manifest_rewritesPackageClassesAuthoritiesPermissionsAndLabel() {
        val originalBytes = buildSampleManifestAxml(useUtf8 = true)
        val patcher = ManifestPatcher()

        val result = patcher.patch(
            manifestBytes = originalBytes,
            request = ManifestPatchRequest(
                sourcePackageName = "com.example.note",
                targetPackageName = "com.example.note.mc1",
                cloneSuffix = "mc1",
                customAppLabel = "내 메모 복제"
            )
        )

        assertTrue(result.summary.patchedPackage)
        assertEquals(3, result.summary.normalizedClassCount)
        assertEquals(1, result.summary.patchedAuthorityCount)
        assertEquals(2, result.summary.patchedPermissionCount)
        assertTrue(result.summary.patchedAppLabel)

        val reparsed = BinaryXmlDocument.parse(result.patchedBytes)
        val elements = reparsed.chunks.filterIsInstance<StartElementChunk>()

        val manifestEl = elements.first { reparsed.getString(it.nameIndex) == "manifest" }
        val pkgAttr = manifestEl.attributes.first { reparsed.getString(it.nameIndex) == "package" }
        assertEquals("com.example.note.mc1", reparsed.getStringAttributeValue(pkgAttr))

        val appEl = elements.first { reparsed.getString(it.nameIndex) == "application" }
        val appNameAttr = appEl.attributes.first { reparsed.getString(it.nameIndex) == "name" }
        val appLabelAttr = appEl.attributes.first { reparsed.getString(it.nameIndex) == "label" }
        assertEquals("com.example.note.NoteApp", reparsed.getStringAttributeValue(appNameAttr))
        assertEquals("내 메모 복제", reparsed.getStringAttributeValue(appLabelAttr))
        assertEquals(AxmlConstants.TYPE_STRING, appLabelAttr.valueType)

        val actEl = elements.first { reparsed.getString(it.nameIndex) == "activity" }
        val actNameAttr = actEl.attributes.first { reparsed.getString(it.nameIndex) == "name" }
        assertEquals("com.example.note.MainActivity", reparsed.getStringAttributeValue(actNameAttr))

        val aliasEl = elements.first { reparsed.getString(it.nameIndex) == "activity-alias" }
        val targetAttr = aliasEl.attributes.first { reparsed.getString(it.nameIndex) == "targetActivity" }
        assertEquals("com.example.note.MainActivity", reparsed.getStringAttributeValue(targetAttr))

        val providerEl = elements.first { reparsed.getString(it.nameIndex) == "provider" }
        val authAttr = providerEl.attributes.first { reparsed.getString(it.nameIndex) == "authorities" }
        assertEquals(
            "com.example.note.mc1.fileprovider;shared.auth.mc1",
            reparsed.getStringAttributeValue(authAttr)
        )

        val permEl = elements.first { reparsed.getString(it.nameIndex) == "permission" }
        val permNameAttr = permEl.attributes.first { reparsed.getString(it.nameIndex) == "name" }
        assertEquals("com.example.note.mc1.DYNAMIC_PERM", reparsed.getStringAttributeValue(permNameAttr))

        val usesPermElements = elements.filter { reparsed.getString(it.nameIndex) == "uses-permission" }
        val usesPermValues = usesPermElements.mapNotNull { el ->
            el.attributes.firstOrNull { reparsed.getString(it.nameIndex) == "name" }
                ?.let { reparsed.getStringAttributeValue(it) }
        }
        assertTrue(usesPermValues.contains("android.permission.INTERNET"))
        assertTrue(usesPermValues.contains("com.example.note.mc1.DYNAMIC_PERM"))
    }

    @Test
    fun patchUtf16Manifest_preservesOriginalLabelWhenCustomLabelIsNull() {
        val originalBytes = buildSampleManifestAxml(useUtf8 = false)
        val patcher = ManifestPatcher()

        val result = patcher.patch(
            manifestBytes = originalBytes,
            request = ManifestPatchRequest(
                sourcePackageName = "com.example.note",
                targetPackageName = "com.example.note.mc2",
                cloneSuffix = "mc2",
                customAppLabel = null
            )
        )

        assertTrue(result.summary.patchedPackage)
        assertEquals(false, result.summary.patchedAppLabel)

        val reparsed = BinaryXmlDocument.parse(result.patchedBytes)
        val appEl = reparsed.chunks.filterIsInstance<StartElementChunk>()
            .first { reparsed.getString(it.nameIndex) == "application" }
        val appLabelAttr = appEl.attributes.first { reparsed.getString(it.nameIndex) == "label" }
        assertEquals(AxmlConstants.TYPE_REFERENCE, appLabelAttr.valueType)
        assertEquals(0x7F0A0001, appLabelAttr.valueData)
    }

    @Test
    fun patchAppLabelOnly_updatesApplicationAndLauncherActivityOnlyWithoutTouchingPackageOrProviders() {
        val originalBytes = buildSampleManifestAxml(useUtf8 = true)
        val patcher = ManifestPatcher()

        // 1차 복제 후 이미 패치된 매니페스트 상태 생성
        val clonedBytes = patcher.patch(
            manifestBytes = originalBytes,
            request = ManifestPatchRequest(
                sourcePackageName = "com.example.note",
                targetPackageName = "com.example.note.mc1",
                cloneSuffix = "mc1",
                customAppLabel = null
            )
        ).patchedBytes

        // 2차 이름만 변경
        val renamed = patcher.patchAppLabelOnly(clonedBytes, "업무용 메모")
        assertTrue(renamed.summary.patchedAppLabel)
        assertEquals(false, renamed.summary.patchedPackage)
        assertEquals(0, renamed.summary.patchedAuthorityCount)

        val reparsed = BinaryXmlDocument.parse(renamed.patchedBytes)
        val elements = reparsed.chunks.filterIsInstance<StartElementChunk>()

        val manifestEl = elements.first { reparsed.getString(it.nameIndex) == "manifest" }
        val pkgAttr = manifestEl.attributes.first { reparsed.getString(it.nameIndex) == "package" }
        assertEquals("com.example.note.mc1", reparsed.getStringAttributeValue(pkgAttr))

        val providerEl = elements.first { reparsed.getString(it.nameIndex) == "provider" }
        val authAttr = providerEl.attributes.first { reparsed.getString(it.nameIndex) == "authorities" }
        assertEquals(
            "com.example.note.mc1.fileprovider;shared.auth.mc1",
            reparsed.getStringAttributeValue(authAttr)
        )

        val appEl = elements.first { reparsed.getString(it.nameIndex) == "application" }
        val appLabelAttr = appEl.attributes.first { reparsed.getString(it.nameIndex) == "label" }
        assertEquals("업무용 메모", reparsed.getStringAttributeValue(appLabelAttr))
    }

    @Test
    fun patchAdvancedManifest_stripsSharedUserIdRewritesRefProvidersPermissionsTaskAffinityAndProcess() {
        val originalBytes = buildAdvancedManifestAxml()
        val patcher = ManifestPatcher()

        // 사전 인스펙션 검증
        val inspected = patcher.inspectManifest(originalBytes)
        assertEquals("com.example.pro", inspected.packageName)
        assertTrue(inspected.hasSharedUserId)
        assertEquals(1, inspected.providerCount)
        assertEquals(1, inspected.referenceAuthorityProviderCount)
        assertEquals(1, inspected.customPermissionCount)
        assertTrue(inspected.usesGoogleServicesMeta)

        val result = patcher.patch(
            manifestBytes = originalBytes,
            request = ManifestPatchRequest(
                sourcePackageName = "com.example.pro",
                targetPackageName = "com.example.pro.mc3",
                cloneSuffix = "mc3",
                customAppLabel = null,
                sharedDeclaredPermissions = setOf("custom.base.READ_DATA")
            )
        )

        assertTrue(result.summary.patchedPackage)
        assertTrue(result.summary.removedSharedUserId)
        assertEquals(1, result.summary.patchedAuthorityCount)
        assertEquals(1, result.summary.patchedTaskAffinityCount)
        assertEquals(1, result.summary.patchedProcessCount)
        assertEquals(4, result.summary.normalizedClassCount)

        val reparsed = BinaryXmlDocument.parse(result.patchedBytes)
        val elements = reparsed.chunks.filterIsInstance<StartElementChunk>()

        val manifestEl = elements.first { reparsed.getString(it.nameIndex) == "manifest" }
        assertNull(manifestEl.attributes.firstOrNull { reparsed.getString(it.nameIndex) == "sharedUserId" })
        assertNull(manifestEl.attributes.firstOrNull { reparsed.getString(it.nameIndex) == "sharedUserLabel" })

        val appEl = elements.first { reparsed.getString(it.nameIndex) == "application" }
        assertEquals(
            "com.example.pro.ProFactory",
            reparsed.getStringAttributeValue(appEl.attributes.first { reparsed.getString(it.nameIndex) == "appComponentFactory" })
        )
        assertEquals(
            "com.example.pro.ProBackup",
            reparsed.getStringAttributeValue(appEl.attributes.first { reparsed.getString(it.nameIndex) == "backupAgent" })
        )
        assertEquals(
            "com.example.pro.ManageSpace",
            reparsed.getStringAttributeValue(appEl.attributes.first { reparsed.getString(it.nameIndex) == "manageSpaceActivity" })
        )
        assertEquals(
            "com.example.pro.mc3.task",
            reparsed.getStringAttributeValue(appEl.attributes.first { reparsed.getString(it.nameIndex) == "taskAffinity" })
        )

        val activities = elements.filter { reparsed.getString(it.nameIndex) == "activity" }
        assertEquals(
            "com.example.pro.mc3:worker",
            reparsed.getStringAttributeValue(activities[0].attributes.first { reparsed.getString(it.nameIndex) == "process" })
        )
        assertEquals(
            ":isolated",
            reparsed.getStringAttributeValue(activities[1].attributes.first { reparsed.getString(it.nameIndex) == "process" })
        )

        val providerEl = elements.first { reparsed.getString(it.nameIndex) == "provider" }
        val authAttr = providerEl.attributes.first { reparsed.getString(it.nameIndex) == "authorities" }
        assertEquals(AxmlConstants.TYPE_STRING, authAttr.valueType)
        assertEquals("com.example.pro.mc3.mcprovider.1", reparsed.getStringAttributeValue(authAttr))
        assertEquals(
            "custom.base.READ_DATA.mc3",
            reparsed.getStringAttributeValue(providerEl.attributes.first { reparsed.getString(it.nameIndex) == "readPermission" })
        )
        assertEquals(
            "com.example.pro.mc3.WRITE_DATA",
            reparsed.getStringAttributeValue(providerEl.attributes.first { reparsed.getString(it.nameIndex) == "writePermission" })
        )
    }

    private fun buildAdvancedManifestAxml(): ByteArray {
        val strings = mutableListOf(
            "sharedUserId",                     // 0
            "sharedUserLabel",                  // 1
            "name",                             // 2
            "appComponentFactory",              // 3
            "backupAgent",                      // 4
            "manageSpaceActivity",              // 5
            "taskAffinity",                     // 6
            "process",                          // 7
            "authorities",                      // 8
            "readPermission",                   // 9
            "writePermission",                  // 10
            AxmlConstants.ANDROID_NS_URI,       // 11
            "manifest",                         // 12
            "package",                          // 13
            "com.example.pro",                  // 14
            "com.example.shared",               // 15
            "permission-group",                 // 16
            "com.example.pro.GROUP",            // 17
            "application",                      // 18
            ".ProApp",                          // 19
            ".ProFactory",                      // 20
            ".ProBackup",                       // 21
            "ManageSpace",                      // 22
            "com.example.pro.task",             // 23
            "meta-data",                        // 24
            "com.google.android.gms.version",   // 25
            "activity",                         // 26
            "com.example.pro.WorkerActivity",   // 27
            "com.example.pro:worker",           // 28
            "com.example.pro.SecondActivity",   // 29
            ":isolated",                        // 30
            "provider",                         // 31
            "com.example.pro.RefProvider",      // 32
            "custom.base.READ_DATA",            // 33
            "com.example.pro.WRITE_DATA"        // 34
        )
        val pool = BinaryXmlStringPool(
            strings = strings,
            isUtf8 = true,
            flags = AxmlConstants.STRING_POOL_UTF8_FLAG,
            styleOffsets = IntArray(0),
            stylesRawData = ByteArray(0)
        )
        val resMap = ResourceMapChunk(
            intArrayOf(
                AxmlConstants.ATTR_ID_SHARED_USER_ID,
                AxmlConstants.ATTR_ID_SHARED_USER_LABEL,
                AxmlConstants.ATTR_ID_NAME,
                AxmlConstants.ATTR_ID_APP_COMPONENT_FACTORY,
                AxmlConstants.ATTR_ID_BACKUP_AGENT,
                AxmlConstants.ATTR_ID_MANAGE_SPACE_ACTIVITY,
                AxmlConstants.ATTR_ID_TASK_AFFINITY,
                AxmlConstants.ATTR_ID_PROCESS,
                AxmlConstants.ATTR_ID_AUTHORITIES,
                AxmlConstants.ATTR_ID_READ_PERMISSION,
                AxmlConstants.ATTR_ID_WRITE_PERMISSION
            )
        )
        fun strAttr(ns: Int, name: Int, strIdx: Int) = AxmlAttribute(
            ns, name, strIdx, 8, 0, AxmlConstants.TYPE_STRING, strIdx
        )
        fun refAttr(ns: Int, name: Int, resId: Int) = AxmlAttribute(
            ns, name, -1, 8, 0, AxmlConstants.TYPE_REFERENCE, resId
        )
        fun startEl(nameIdx: Int, attrs: List<AxmlAttribute>) = StartElementChunk(
            1, -1, -1, nameIdx, 20, 20, 0, 0, 0, attrs.toMutableList()
        )
        val ns = 11
        val chunks = mutableListOf<AxmlChunk>(
            pool,
            resMap,
            startEl(12, listOf(strAttr(-1, 13, 14), strAttr(ns, 0, 15), refAttr(ns, 1, 0x7F0A0009))),
            startEl(16, listOf(strAttr(ns, 2, 17))),
            startEl(
                18,
                listOf(
                    strAttr(ns, 2, 19),
                    strAttr(ns, 3, 20),
                    strAttr(ns, 4, 21),
                    strAttr(ns, 5, 22),
                    strAttr(ns, 6, 23)
                )
            ),
            startEl(24, listOf(strAttr(ns, 2, 25))),
            startEl(26, listOf(strAttr(ns, 2, 27), strAttr(ns, 7, 28))),
            startEl(26, listOf(strAttr(ns, 2, 29), strAttr(ns, 7, 30))),
            startEl(
                31,
                listOf(
                    strAttr(ns, 2, 32),
                    refAttr(ns, 8, 0x7F0A0055),
                    strAttr(ns, 9, 33),
                    strAttr(ns, 10, 34)
                )
            )
        )
        return BinaryXmlDocument(pool, resMap, chunks).serialize()
    }

    private fun buildSampleManifestAxml(useUtf8: Boolean): ByteArray {
        val strings = mutableListOf(
            "label",                                           // 0 -> ATTR_ID_LABEL
            "name",                                            // 1 -> ATTR_ID_NAME
            "authorities",                                     // 2 -> ATTR_ID_AUTHORITIES
            "targetActivity",                                  // 3 -> ATTR_ID_TARGET_ACTIVITY
            AxmlConstants.ANDROID_NS_URI,                      // 4
            "manifest",                                        // 5
            "package",                                         // 6
            "com.example.note",                                // 7
            "permission",                                      // 8
            "com.example.note.DYNAMIC_PERM",                   // 9
            "uses-permission",                                 // 10
            "android.permission.INTERNET",                     // 11
            "application",                                     // 12
            ".NoteApp",                                        // 13
            "activity",                                        // 14
            "MainActivity",                                    // 15
            "activity-alias",                                  // 16
            "com.example.note.LauncherAlias",                  // 17
            ".MainActivity",                                   // 18
            "provider",                                        // 19
            "androidx.core.content.FileProvider",              // 20
            "com.example.note.fileprovider;shared.auth"        // 21
        )

        val flags = if (useUtf8) AxmlConstants.STRING_POOL_UTF8_FLAG else 0
        val pool = BinaryXmlStringPool(
            strings = strings,
            isUtf8 = useUtf8,
            flags = flags,
            styleOffsets = IntArray(0),
            stylesRawData = ByteArray(0)
        )
        val resMap = ResourceMapChunk(
            intArrayOf(
                AxmlConstants.ATTR_ID_LABEL,
                AxmlConstants.ATTR_ID_NAME,
                AxmlConstants.ATTR_ID_AUTHORITIES,
                AxmlConstants.ATTR_ID_TARGET_ACTIVITY
            )
        )

        fun strAttr(ns: Int, name: Int, strIdx: Int) = AxmlAttribute(
            namespaceIndex = ns,
            nameIndex = name,
            rawValueIndex = strIdx,
            valueSize = 8,
            valueRes0 = 0,
            valueType = AxmlConstants.TYPE_STRING,
            valueData = strIdx
        )

        fun refAttr(ns: Int, name: Int, resId: Int) = AxmlAttribute(
            namespaceIndex = ns,
            nameIndex = name,
            rawValueIndex = -1,
            valueSize = 8,
            valueRes0 = 0,
            valueType = AxmlConstants.TYPE_REFERENCE,
            valueData = resId
        )

        fun startEl(nameIdx: Int, attrs: List<AxmlAttribute>) = StartElementChunk(
            lineNumber = 1,
            commentIndex = -1,
            namespaceIndex = -1,
            nameIndex = nameIdx,
            attributeStart = 20,
            attributeSize = 20,
            idIndex = 0,
            classIndex = 0,
            styleIndex = 0,
            attributes = attrs.toMutableList()
        )

        val androidNs = 4
        val chunks = mutableListOf<AxmlChunk>(
            pool,
            resMap,
            startEl(5, listOf(strAttr(-1, 6, 7))),
            startEl(8, listOf(strAttr(androidNs, 1, 9))),
            startEl(10, listOf(strAttr(androidNs, 1, 11))),
            startEl(10, listOf(strAttr(androidNs, 1, 9))),
            startEl(12, listOf(strAttr(androidNs, 1, 13), refAttr(androidNs, 0, 0x7F0A0001))),
            startEl(14, listOf(strAttr(androidNs, 1, 15))),
            startEl(16, listOf(strAttr(androidNs, 1, 17), strAttr(androidNs, 3, 18))),
            startEl(19, listOf(strAttr(androidNs, 1, 20), strAttr(androidNs, 2, 21)))
        )

        return BinaryXmlDocument(pool, resMap, chunks).serialize()
    }
}
