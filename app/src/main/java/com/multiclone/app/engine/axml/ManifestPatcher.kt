package com.multiclone.app.engine.axml

data class ManifestPatchRequest(
    val sourcePackageName: String,
    val targetPackageName: String,
    val cloneSuffix: String,
    /**
     * null이 아닌 경우에만 <application android:label>을 문자열로 덮어씁니다.
     * 원본 앱 이름을 그대로 유지하려면 null을 전달합니다.
     */
    val customAppLabel: String? = null,
    val spaceSource: SpaceSource? = null
)

data class SpaceSource(
    val packageName: String,
    val certificate: String,
    val usesInternet: Boolean,
    val activities: List<String>,
    val services: List<String> = emptyList(),
    val receivers: List<String> = emptyList(),
    val providers: Map<String, String> = emptyMap()
)

data class ManifestPatchSummary(
    val patchedPackage: Boolean,
    val normalizedClassCount: Int,
    val patchedAuthorityCount: Int,
    val patchedPermissionCount: Int,
    val patchedAppLabel: Boolean
)

data class ManifestPatchResult(
    val patchedBytes: ByteArray,
    val summary: ManifestPatchSummary
)

/**
 * APK 내부의 Binary AndroidManifest.xml을 복제 설치 가능하도록 패치합니다.
 */
class ManifestPatcher {

    private val componentTags = setOf(
        "application",
        "activity",
        "activity-alias",
        "service",
        "receiver",
        "provider"
    )

    fun patch(manifestBytes: ByteArray, request: ManifestPatchRequest): ManifestPatchResult {
        val doc = BinaryXmlDocument.parse(manifestBytes)
        val startElements = doc.chunks.filterIsInstance<StartElementChunk>()

        request.spaceSource?.let { source ->
            require(source.certificate.matches(Regex("sha256:[0-9a-f]{64}")))
            var replaced = 0
            for (element in startElements) {
                val tag = doc.getString(element.nameIndex)
                if (tag != "package" && tag != "meta-data") continue
                for (attr in element.attributes) {
                    val replacement = when (doc.getStringAttributeValue(attr)) {
                        "com.multiclone.placeholder" -> source.packageName
                        "sha256:placeholder" -> source.certificate
                        else -> continue
                    }
                    doc.setStringAttribute(attr, replacement)
                    replaced++
                }
            }
            check(replaced == 3) { "실행 패키지에서 원본 앱 연결 정보를 찾지 못했어요." }
            configureSpaceComponents(doc, source)
        }

        // 1차 스캔: 매니페스트에 선언된 커스텀 <permission> 수집
        val declaredPermissions = mutableSetOf<String>()
        for (element in startElements) {
            val tagName = doc.getString(element.nameIndex) ?: continue
            if (tagName == "permission") {
                val nameAttr = findAndroidAttribute(doc, element, "name", AxmlConstants.ATTR_ID_NAME)
                val permName = nameAttr?.let { doc.getStringAttributeValue(it) }
                if (!permName.isNullOrBlank()) {
                    declaredPermissions.add(permName)
                }
            }
        }

        val launcherComponentIndices = findLauncherComponentChunkIndices(doc)

        var patchedPackage = false
        var normalizedClassCount = 0
        var patchedAuthorityCount = 0
        var patchedPermissionCount = 0
        var patchedAppLabel = false

        // 2차 스캔: 실제 속성 패치
        doc.chunks.forEachIndexed { chunkIndex, chunk ->
            val element = chunk as? StartElementChunk ?: return@forEachIndexed
            val tagName = doc.getString(element.nameIndex) ?: return@forEachIndexed

            when (tagName) {
                "manifest" -> {
                    val pkgAttr = element.attributes.firstOrNull { attr ->
                        attr.namespaceIndex == -1 && doc.getString(attr.nameIndex) == "package"
                    }
                    if (pkgAttr != null) {
                        doc.setStringAttribute(pkgAttr, request.targetPackageName)
                        patchedPackage = true
                    }
                }

                "permission", "uses-permission" -> {
                    val nameAttr = findAndroidAttribute(doc, element, "name", AxmlConstants.ATTR_ID_NAME)
                    val permValue = nameAttr?.let { doc.getStringAttributeValue(it) }
                    if (nameAttr != null && !permValue.isNullOrBlank()) {
                        val rewritten = rewritePermissionIfNeeded(
                            permName = permValue,
                            declaredPermissions = declaredPermissions,
                            sourcePackage = request.sourcePackageName,
                            targetPackage = request.targetPackageName,
                            cloneSuffix = request.cloneSuffix
                        )
                        if (rewritten != null && rewritten != permValue) {
                            doc.setStringAttribute(nameAttr, rewritten)
                            patchedPermissionCount++
                        }
                    }
                }
            }

            if (tagName in componentTags) {
                // 상대 클래스명 -> 원본 패키지명 기준 절대 경로로 정규화
                val nameAttr = findAndroidAttribute(doc, element, "name", AxmlConstants.ATTR_ID_NAME)
                if (nameAttr != null) {
                    val rawClassName = doc.getStringAttributeValue(nameAttr)
                    if (!rawClassName.isNullOrBlank()) {
                        val normalized = normalizeClassName(rawClassName, request.sourcePackageName)
                        if (normalized != rawClassName) {
                            doc.setStringAttribute(nameAttr, normalized)
                            normalizedClassCount++
                        }
                    }
                }

                // activity-alias의 android:targetActivity 정규화
                if (tagName == "activity-alias") {
                    val targetAttr = findAndroidAttribute(
                        doc,
                        element,
                        "targetActivity",
                        AxmlConstants.ATTR_ID_TARGET_ACTIVITY
                    )
                    if (targetAttr != null) {
                        val rawTarget = doc.getStringAttributeValue(targetAttr)
                        if (!rawTarget.isNullOrBlank()) {
                            val normalized = normalizeClassName(rawTarget, request.sourcePackageName)
                            if (normalized != rawTarget) {
                                doc.setStringAttribute(targetAttr, normalized)
                                normalizedClassCount++
                            }
                        }
                    }
                }

                // 컴포넌트에 부착된 커스텀 android:permission 동기화
                val permAttr = findAndroidAttribute(doc, element, "permission", AxmlConstants.ATTR_ID_PERMISSION)
                if (permAttr != null) {
                    val permValue = doc.getStringAttributeValue(permAttr)
                    if (!permValue.isNullOrBlank()) {
                        val rewritten = rewritePermissionIfNeeded(
                            permName = permValue,
                            declaredPermissions = declaredPermissions,
                            sourcePackage = request.sourcePackageName,
                            targetPackage = request.targetPackageName,
                            cloneSuffix = request.cloneSuffix
                        )
                        if (rewritten != null && rewritten != permValue) {
                            doc.setStringAttribute(permAttr, rewritten)
                            patchedPermissionCount++
                        }
                    }
                }

                // ContentProvider authorities 충돌 방지
                if (tagName == "provider") {
                    val authAttr = findAndroidAttribute(doc, element, "authorities", AxmlConstants.ATTR_ID_AUTHORITIES)
                    if (authAttr != null) {
                        val rawAuthorities = doc.getStringAttributeValue(authAttr)
                        if (!rawAuthorities.isNullOrBlank()) {
                            val rewritten = rewriteAuthorities(
                                rawAuthorities = rawAuthorities,
                                sourcePackage = request.sourcePackageName,
                                targetPackage = request.targetPackageName,
                                cloneSuffix = request.cloneSuffix
                            )
                            if (rewritten != rawAuthorities) {
                                doc.setStringAttribute(authAttr, rewritten)
                                patchedAuthorityCount++
                            }
                        }
                    }
                }

                // 사용자 커스텀 앱 라벨 적용 (<application> 및 런처 activity/activity-alias)
                if (!request.customAppLabel.isNullOrBlank() &&
                    (tagName == "application" || chunkIndex in launcherComponentIndices)
                ) {
                    val labelAttr = findAndroidAttribute(doc, element, "label", AxmlConstants.ATTR_ID_LABEL)
                    if (labelAttr != null) {
                        doc.setStringAttribute(labelAttr, request.customAppLabel)
                        patchedAppLabel = true
                    }
                }
            }
        }

        return ManifestPatchResult(
            patchedBytes = doc.serialize(),
            summary = ManifestPatchSummary(
                patchedPackage = patchedPackage,
                normalizedClassCount = normalizedClassCount,
                patchedAuthorityCount = patchedAuthorityCount,
                patchedPermissionCount = patchedPermissionCount,
                patchedAppLabel = patchedAppLabel
            )
        )
    }

    /**
     * 이미 복제 설치된 앱의 패키지명·권한·Provider를 유지한 채
     * <application> 및 런처 액티비티의 android:label만 새 이름으로 변경합니다.
     */
    fun patchAppLabelOnly(manifestBytes: ByteArray, newAppLabel: String): ManifestPatchResult {
        require(newAppLabel.isNotBlank()) { "변경할 앱 이름을 입력해 주세요." }
        val doc = BinaryXmlDocument.parse(manifestBytes)
        val launcherComponentIndices = findLauncherComponentChunkIndices(doc)
        var patchedAppLabel = false

        doc.chunks.forEachIndexed { chunkIndex, chunk ->
            val element = chunk as? StartElementChunk ?: return@forEachIndexed
            val tagName = doc.getString(element.nameIndex) ?: return@forEachIndexed
            if (tagName == "application" || chunkIndex in launcherComponentIndices) {
                val labelAttr = findAndroidAttribute(doc, element, "label", AxmlConstants.ATTR_ID_LABEL)
                if (labelAttr != null) {
                    doc.setStringAttribute(labelAttr, newAppLabel.trim())
                    patchedAppLabel = true
                }
            }
        }

        return ManifestPatchResult(
            patchedBytes = doc.serialize(),
            summary = ManifestPatchSummary(
                patchedPackage = false,
                normalizedClassCount = 0,
                patchedAuthorityCount = 0,
                patchedPermissionCount = 0,
                patchedAppLabel = patchedAppLabel
            )
        )
    }

    /**
     * MAIN + LAUNCHER 인텐트 필터를 가진 <activity> / <activity-alias> 청크 인덱스를 탐색합니다.
     */
    private fun findLauncherComponentChunkIndices(doc: BinaryXmlDocument): Set<Int> {
        val result = mutableSetOf<Int>()
        var activeComponentIndex: Int? = null
        var componentDepth = 0
        var hasMainAction = false
        var hasLauncherCategory = false

        doc.chunks.forEachIndexed { idx, chunk ->
            when (chunk) {
                is StartElementChunk -> {
                    val tagName = doc.getString(chunk.nameIndex)
                    if (activeComponentIndex == null && (tagName == "activity" || tagName == "activity-alias")) {
                        activeComponentIndex = idx
                        componentDepth = 1
                        hasMainAction = false
                        hasLauncherCategory = false
                    } else if (activeComponentIndex != null) {
                        componentDepth++
                        if (tagName == "action") {
                            val nameVal = findAndroidAttribute(doc, chunk, "name", AxmlConstants.ATTR_ID_NAME)
                                ?.let { doc.getStringAttributeValue(it) }
                            if (nameVal == "android.intent.action.MAIN") hasMainAction = true
                        } else if (tagName == "category") {
                            val nameVal = findAndroidAttribute(doc, chunk, "name", AxmlConstants.ATTR_ID_NAME)
                                ?.let { doc.getStringAttributeValue(it) }
                            if (nameVal == "android.intent.category.LAUNCHER") hasLauncherCategory = true
                        }
                    }
                }

                is RawChunk -> {
                    if (chunk.type == AxmlConstants.RES_XML_END_ELEMENT_TYPE && activeComponentIndex != null) {
                        componentDepth--
                        if (componentDepth <= 0) {
                            if (hasMainAction && hasLauncherCategory) {
                                result.add(activeComponentIndex!!)
                            }
                            activeComponentIndex = null
                            componentDepth = 0
                        }
                    }
                }

                else -> Unit
            }
        }
        return result
    }

    private fun configureSpaceComponents(doc: BinaryXmlDocument, source: SpaceSource) {
        fun indexOf(tag: String, name: String) = doc.chunks.indexOfFirst {
            it is StartElementChunk && doc.getString(it.nameIndex) == tag &&
                findAndroidAttribute(doc, it, "name", AxmlConstants.ATTR_ID_NAME)
                    ?.let(doc::getStringAttributeValue) == name
        }.also { index ->
            check(index >= 0 && doc.chunks.getOrNull(index + 1)?.type == AxmlConstants.RES_XML_END_ELEMENT_TYPE)
        }

        if (!source.usesInternet) {
            val i = indexOf("uses-permission", "android.permission.INTERNET")
            doc.chunks.subList(i, i + 2).clear()
        }

        // 앱 내부의 명시적 화면 이동만 지원한다. 원본의 외부 인텐트 필터는 복사하지 않는다.
        val index = indexOf("activity", "com.multiclone.space.GuestActivity")
        val template = doc.chunks[index] as StartElementChunk
        check(template.attributes.any { doc.getString(it.nameIndex) == "exported" && it.valueData == 0 })
        val end = doc.chunks[index + 1]
        val screens = source.activities.flatMap { className ->
            val screen = template.copy(attributes = template.attributes.map { it.copy() }.toMutableList())
            val name = checkNotNull(findAndroidAttribute(doc, screen, "name", AxmlConstants.ATTR_ID_NAME))
            doc.setStringAttribute(name, className)
            listOf(screen, end)
        }
        doc.chunks.addAll(index + 2, screens)
        val closing = end as RawChunk
        val extra = mutableListOf<AxmlChunk>()
        val authorityIndex by lazy {
            val attr = doc.stringPool.appendString("authorities")
            val map = checkNotNull(doc.resourceMap)
            val ids = map.resourceIds.copyOf(attr + 1)
            ids[attr] = AxmlConstants.ATTR_ID_AUTHORITIES
            doc.chunks[doc.chunks.indexOf(map)] = ResourceMapChunk(ids)
            attr
        }

        // 기존 비공개 화면의 name/exported를 재사용하고 시작·종료 태그에 같은 문자열 인덱스를 쓴다.
        fun appendInternal(tag: String, classes: List<String>) {
            if (classes.isEmpty()) return
            val tagIndex = doc.stringPool.appendString(tag)
            val bytes = closing.fullBytes.copyOf()
            java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .putInt(closing.headerSize.toInt() + 4, tagIndex)
            val close = closing.copy(fullBytes = bytes)
            for (className in classes) {
                val node = template.copy(nameIndex = tagIndex, attributes = template.attributes.map { it.copy() }.toMutableList())
                val name = checkNotNull(findAndroidAttribute(doc, node, "name", AxmlConstants.ATTR_ID_NAME))
                doc.setStringAttribute(name, className)
                if (tag == "provider") {
                    val authority = source.providers.getValue(className)
                    require(authority.startsWith(source.packageName + ".") && ';' !in authority)
                    val attr = name.copy(nameIndex = authorityIndex)
                    doc.setStringAttribute(attr, "com.multiclone.space" + authority.removePrefix(source.packageName))
                    node.attributes.add(attr)
                }
                extra.add(node)
                extra.add(close)
            }
        }
        appendInternal("service", source.services)
        appendInternal("receiver", source.receivers)
        appendInternal("provider", source.providers.keys.toList())
        doc.chunks.addAll(index + 2, extra)
    }

    private fun findAndroidAttribute(
        doc: BinaryXmlDocument,
        element: StartElementChunk,
        attrName: String,
        resourceId: Int
    ): AxmlAttribute? {
        return element.attributes.firstOrNull { attr ->
            val matchesResId = doc.getResourceIdForStringIndex(attr.nameIndex) == resourceId
            val matchesName = doc.getString(attr.nameIndex) == attrName &&
                (attr.namespaceIndex == -1 || doc.getString(attr.namespaceIndex) == AxmlConstants.ANDROID_NS_URI)
            matchesResId || matchesName
        }
    }

    internal fun normalizeClassName(rawName: String, sourcePackage: String): String {
        return when {
            rawName.startsWith(".") -> "$sourcePackage$rawName"
            !rawName.contains(".") -> "$sourcePackage.$rawName"
            else -> rawName
        }
    }

    internal fun rewriteAuthorities(
        rawAuthorities: String,
        sourcePackage: String,
        targetPackage: String,
        cloneSuffix: String
    ): String {
        return rawAuthorities.split(";").joinToString(";") { token ->
            val trimmed = token.trim()
            when {
                trimmed.isEmpty() -> trimmed
                trimmed == sourcePackage -> targetPackage
                trimmed.startsWith("$sourcePackage.") ->
                    targetPackage + trimmed.removePrefix(sourcePackage)
                else -> "$trimmed.$cloneSuffix"
            }
        }
    }

    internal fun rewritePermissionIfNeeded(
        permName: String,
        declaredPermissions: Set<String>,
        sourcePackage: String,
        targetPackage: String,
        cloneSuffix: String
    ): String? {
        // Android / Google 표준 권한은 변경하지 않음
        if (permName.startsWith("android.permission.") ||
            permName.startsWith("com.android.") ||
            permName.startsWith("com.google.android.")
        ) {
            return null
        }
        return when {
            permName == sourcePackage -> targetPackage
            permName.startsWith("$sourcePackage.") -> targetPackage + permName.removePrefix(sourcePackage)
            permName in declaredPermissions -> "$permName.$cloneSuffix"
            else -> null
        }
    }
}
