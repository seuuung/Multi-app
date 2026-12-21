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
    /**
     * Split APK 패치 시 Base APK에 선언된 커스텀 권한 집합을 공유해 권한 이름 재작성을 일치시킵니다.
     */
    val sharedDeclaredPermissions: Set<String> = emptySet()
)

data class ManifestPatchSummary(
    val patchedPackage: Boolean,
    val normalizedClassCount: Int,
    val patchedAuthorityCount: Int,
    val patchedPermissionCount: Int,
    val patchedAppLabel: Boolean,
    val removedSharedUserId: Boolean = false,
    val patchedTaskAffinityCount: Int = 0,
    val patchedProcessCount: Int = 0
)

data class ManifestPatchResult(
    val patchedBytes: ByteArray,
    val summary: ManifestPatchSummary
)

data class ManifestInspectionResult(
    val packageName: String?,
    val hasSharedUserId: Boolean,
    val providerCount: Int,
    val referenceAuthorityProviderCount: Int,
    val customPermissionCount: Int,
    val usesGoogleServicesMeta: Boolean,
    val usesStaticLibraries: List<String>
)

/**
 * APK 내부의 Binary AndroidManifest.xml을 복제 설치·독립 실행 가능하도록 패치합니다.
 * - 패키지명 치환, sharedUserId 제거, 커스텀 권한·permission-group·read/writePermission 동기화
 * - ContentProvider authorities(문자열 및 리소스 참조) 충돌 해소
 * - 컴포넌트·appComponentFactory·backupAgent·manageSpaceActivity 상대 클래스명 정규화
 * - taskAffinity 및 절대 process 명칭 분리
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

    private val permissionDeclarationTags = setOf(
        "permission",
        "permission-tree",
        "permission-group"
    )

    private val permissionUseTags = setOf(
        "uses-permission",
        "uses-permission-sdk-23"
    )

    fun extractDeclaredPermissions(manifestBytes: ByteArray): Set<String> {
        val doc = BinaryXmlDocument.parse(manifestBytes)
        return collectDeclaredPermissions(doc)
    }

    fun inspectManifest(manifestBytes: ByteArray): ManifestInspectionResult {
        val doc = BinaryXmlDocument.parse(manifestBytes)
        val startElements = doc.chunks.filterIsInstance<StartElementChunk>()

        var packageName: String? = null
        var hasSharedUserId = false
        var providerCount = 0
        var refAuthorityCount = 0
        var customPermCount = 0
        var usesGoogleServicesMeta = false
        val staticLibs = LinkedHashSet<String>()

        for (element in startElements) {
            when (doc.getString(element.nameIndex)) {
                "manifest" -> {
                    val pkgAttr = element.attributes.firstOrNull { attr ->
                        attr.namespaceIndex == -1 && doc.getString(attr.nameIndex) == "package"
                    }
                    packageName = pkgAttr?.let { doc.getStringAttributeValue(it) }
                    if (findAndroidAttribute(doc, element, "sharedUserId", AxmlConstants.ATTR_ID_SHARED_USER_ID) != null) {
                        hasSharedUserId = true
                    }
                }

                "provider" -> {
                    providerCount++
                    val authAttr = findAndroidAttribute(doc, element, "authorities", AxmlConstants.ATTR_ID_AUTHORITIES)
                    if (authAttr != null && authAttr.valueType == AxmlConstants.TYPE_REFERENCE) {
                        refAuthorityCount++
                    }
                }

                "permission", "permission-tree", "permission-group" -> {
                    customPermCount++
                }

                "meta-data" -> {
                    val metaName = findAndroidAttribute(doc, element, "name", AxmlConstants.ATTR_ID_NAME)
                        ?.let { doc.getStringAttributeValue(it) }
                        .orEmpty()
                    if (metaName == "com.google.android.gms.version" ||
                        metaName.startsWith("com.google.firebase.")
                    ) {
                        usesGoogleServicesMeta = true
                    }
                }

                "uses-static-library" -> {
                    findAndroidAttribute(doc, element, "name", AxmlConstants.ATTR_ID_NAME)
                        ?.let { doc.getStringAttributeValue(it) }
                        ?.takeIf { it.isNotBlank() }
                        ?.let { staticLibs.add(it) }
                }
            }
        }

        return ManifestInspectionResult(
            packageName = packageName,
            hasSharedUserId = hasSharedUserId,
            providerCount = providerCount,
            referenceAuthorityProviderCount = refAuthorityCount,
            customPermissionCount = customPermCount,
            usesGoogleServicesMeta = usesGoogleServicesMeta,
            usesStaticLibraries = staticLibs.toList()
        )
    }

    fun patch(manifestBytes: ByteArray, request: ManifestPatchRequest): ManifestPatchResult {
        val doc = BinaryXmlDocument.parse(manifestBytes)

        // 1차 스캔: 매니페스트에 선언된 커스텀 권한 + Base APK 공유 권한 수집
        val declaredPermissions = LinkedHashSet<String>(request.sharedDeclaredPermissions)
        declaredPermissions.addAll(collectDeclaredPermissions(doc))

        val launcherComponentIndices = findLauncherComponentChunkIndices(doc)

        var patchedPackage = false
        var removedSharedUserId = false
        var normalizedClassCount = 0
        var patchedAuthorityCount = 0
        var patchedPermissionCount = 0
        var patchedAppLabel = false
        var patchedTaskAffinityCount = 0
        var patchedProcessCount = 0
        var refProviderCounter = 0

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
                    // 재서명 복제 시 INSTALL_FAILED_SHARED_USER_INCOMPATIBLE 방지를 위해 sharedUserId 제거
                    val removed = element.attributes.removeAll { attr ->
                        isAndroidAttribute(doc, attr, "sharedUserId", AxmlConstants.ATTR_ID_SHARED_USER_ID) ||
                            isAndroidAttribute(doc, attr, "sharedUserLabel", AxmlConstants.ATTR_ID_SHARED_USER_LABEL)
                    }
                    if (removed) {
                        removedSharedUserId = true
                    }
                }

                in permissionDeclarationTags, in permissionUseTags -> {
                    val nameAttr = findAndroidAttribute(doc, element, "name", AxmlConstants.ATTR_ID_NAME)
                    if (rewritePermissionAttr(doc, nameAttr, declaredPermissions, request)) {
                        patchedPermissionCount++
                    }
                    if (tagName == "permission") {
                        val groupAttr = findAndroidAttribute(
                            doc,
                            element,
                            "permissionGroup",
                            AxmlConstants.ATTR_ID_PERMISSION_GROUP
                        )
                        if (rewritePermissionAttr(doc, groupAttr, declaredPermissions, request)) {
                            patchedPermissionCount++
                        }
                    }
                }
            }

            if (tagName in componentTags) {
                // 상대 클래스명 -> 원본 패키지명 기준 절대 경로로 정규화
                if (normalizeClassAttr(doc, element, "name", AxmlConstants.ATTR_ID_NAME, request.sourcePackageName)) {
                    normalizedClassCount++
                }

                // <application> 보조 클래스 속성 정규화
                if (tagName == "application") {
                    if (normalizeClassAttr(
                            doc,
                            element,
                            "appComponentFactory",
                            AxmlConstants.ATTR_ID_APP_COMPONENT_FACTORY,
                            request.sourcePackageName
                        )
                    ) {
                        normalizedClassCount++
                    }
                    if (normalizeClassAttr(
                            doc,
                            element,
                            "backupAgent",
                            AxmlConstants.ATTR_ID_BACKUP_AGENT,
                            request.sourcePackageName
                        )
                    ) {
                        normalizedClassCount++
                    }
                    if (normalizeClassAttr(
                            doc,
                            element,
                            "manageSpaceActivity",
                            AxmlConstants.ATTR_ID_MANAGE_SPACE_ACTIVITY,
                            request.sourcePackageName
                        )
                    ) {
                        normalizedClassCount++
                    }
                }

                // activity-alias의 android:targetActivity 정규화
                if (tagName == "activity-alias") {
                    if (normalizeClassAttr(
                            doc,
                            element,
                            "targetActivity",
                            AxmlConstants.ATTR_ID_TARGET_ACTIVITY,
                            request.sourcePackageName
                        )
                    ) {
                        normalizedClassCount++
                    }
                }

                // 컴포넌트에 부착된 커스텀 android:permission / readPermission / writePermission 동기화
                val permAttr = findAndroidAttribute(doc, element, "permission", AxmlConstants.ATTR_ID_PERMISSION)
                if (rewritePermissionAttr(doc, permAttr, declaredPermissions, request)) {
                    patchedPermissionCount++
                }
                if (tagName == "provider") {
                    val readPermAttr = findAndroidAttribute(
                        doc,
                        element,
                        "readPermission",
                        AxmlConstants.ATTR_ID_READ_PERMISSION
                    )
                    if (rewritePermissionAttr(doc, readPermAttr, declaredPermissions, request)) {
                        patchedPermissionCount++
                    }
                    val writePermAttr = findAndroidAttribute(
                        doc,
                        element,
                        "writePermission",
                        AxmlConstants.ATTR_ID_WRITE_PERMISSION
                    )
                    if (rewritePermissionAttr(doc, writePermAttr, declaredPermissions, request)) {
                        patchedPermissionCount++
                    }
                }

                // 원본 앱과 최근 앱 태스크가 합쳐지지 않도록 명시된 taskAffinity 분리
                if (tagName == "application" || tagName == "activity" || tagName == "activity-alias") {
                    val affinityAttr = findAndroidAttribute(
                        doc,
                        element,
                        "taskAffinity",
                        AxmlConstants.ATTR_ID_TASK_AFFINITY
                    )
                    val rawAffinity = affinityAttr?.let { doc.getStringAttributeValue(it) }
                    if (affinityAttr != null && !rawAffinity.isNullOrBlank()) {
                        val rewritten = rewritePackagePrefixedName(
                            rawValue = rawAffinity,
                            sourcePackage = request.sourcePackageName,
                            targetPackage = request.targetPackageName
                        )
                        if (rewritten != null && rewritten != rawAffinity) {
                            doc.setStringAttribute(affinityAttr, rewritten)
                            patchedTaskAffinityCount++
                        }
                    }
                }

                // 절대 패키지명으로 지정된 android:process 분리 (':remote' 상대 프로세스명은 자동 분리되므로 유지)
                val processAttr = findAndroidAttribute(doc, element, "process", AxmlConstants.ATTR_ID_PROCESS)
                val rawProcess = processAttr?.let { doc.getStringAttributeValue(it) }
                if (processAttr != null && !rawProcess.isNullOrBlank() && !rawProcess.startsWith(":")) {
                    val rewritten = rewriteProcessName(
                        rawProcess = rawProcess,
                        sourcePackage = request.sourcePackageName,
                        targetPackage = request.targetPackageName
                    )
                    if (rewritten != null && rewritten != rawProcess) {
                        doc.setStringAttribute(processAttr, rewritten)
                        patchedProcessCount++
                    }
                }

                // ContentProvider authorities 충돌 방지 (문자열 및 @string 리소스 참조 모두 대응)
                if (tagName == "provider") {
                    val authAttr = findAndroidAttribute(doc, element, "authorities", AxmlConstants.ATTR_ID_AUTHORITIES)
                    if (authAttr != null) {
                        if (authAttr.valueType == AxmlConstants.TYPE_REFERENCE) {
                            refProviderCounter++
                            val uniqueAuthority = "${request.targetPackageName}.mcprovider.$refProviderCounter"
                            doc.setStringAttribute(authAttr, uniqueAuthority)
                            patchedAuthorityCount++
                        } else {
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
                patchedAppLabel = patchedAppLabel,
                removedSharedUserId = removedSharedUserId,
                patchedTaskAffinityCount = patchedTaskAffinityCount,
                patchedProcessCount = patchedProcessCount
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

    private fun collectDeclaredPermissions(doc: BinaryXmlDocument): Set<String> {
        val result = LinkedHashSet<String>()
        for (chunk in doc.chunks) {
            val element = chunk as? StartElementChunk ?: continue
            val tagName = doc.getString(element.nameIndex) ?: continue
            if (tagName in permissionDeclarationTags) {
                val nameAttr = findAndroidAttribute(doc, element, "name", AxmlConstants.ATTR_ID_NAME)
                val permName = nameAttr?.let { doc.getStringAttributeValue(it) }
                if (!permName.isNullOrBlank()) {
                    result.add(permName)
                }
            }
        }
        return result
    }

    private fun normalizeClassAttr(
        doc: BinaryXmlDocument,
        element: StartElementChunk,
        attrName: String,
        resourceId: Int,
        sourcePackage: String
    ): Boolean {
        val attr = findAndroidAttribute(doc, element, attrName, resourceId) ?: return false
        val rawClassName = doc.getStringAttributeValue(attr)
        if (rawClassName.isNullOrBlank()) return false
        val normalized = normalizeClassName(rawClassName, sourcePackage)
        if (normalized == rawClassName) return false
        doc.setStringAttribute(attr, normalized)
        return true
    }

    private fun rewritePermissionAttr(
        doc: BinaryXmlDocument,
        attr: AxmlAttribute?,
        declaredPermissions: Set<String>,
        request: ManifestPatchRequest
    ): Boolean {
        if (attr == null) return false
        val permValue = doc.getStringAttributeValue(attr)
        if (permValue.isNullOrBlank()) return false
        val rewritten = rewritePermissionIfNeeded(
            permName = permValue,
            declaredPermissions = declaredPermissions,
            sourcePackage = request.sourcePackageName,
            targetPackage = request.targetPackageName,
            cloneSuffix = request.cloneSuffix
        )
        if (rewritten == null || rewritten == permValue) return false
        doc.setStringAttribute(attr, rewritten)
        return true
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

    private fun isAndroidAttribute(
        doc: BinaryXmlDocument,
        attr: AxmlAttribute,
        attrName: String,
        resourceId: Int
    ): Boolean {
        val matchesResId = doc.getResourceIdForStringIndex(attr.nameIndex) == resourceId
        val matchesName = doc.getString(attr.nameIndex) == attrName &&
            (attr.namespaceIndex == -1 || doc.getString(attr.namespaceIndex) == AxmlConstants.ANDROID_NS_URI)
        return matchesResId || matchesName
    }

    private fun findAndroidAttribute(
        doc: BinaryXmlDocument,
        element: StartElementChunk,
        attrName: String,
        resourceId: Int
    ): AxmlAttribute? {
        return element.attributes.firstOrNull { attr ->
            isAndroidAttribute(doc, attr, attrName, resourceId)
        }
    }

    internal fun normalizeClassName(rawName: String, sourcePackage: String): String {
        return when {
            rawName.startsWith(".") -> "$sourcePackage$rawName"
            !rawName.contains(".") -> "$sourcePackage.$rawName"
            else -> rawName
        }
    }

    internal fun rewritePackagePrefixedName(
        rawValue: String,
        sourcePackage: String,
        targetPackage: String
    ): String? {
        return when {
            rawValue == sourcePackage -> targetPackage
            rawValue.startsWith("$sourcePackage.") -> targetPackage + rawValue.removePrefix(sourcePackage)
            else -> null
        }
    }

    internal fun rewriteProcessName(
        rawProcess: String,
        sourcePackage: String,
        targetPackage: String
    ): String? {
        return when {
            rawProcess == sourcePackage -> targetPackage
            rawProcess.startsWith("$sourcePackage:") -> targetPackage + rawProcess.removePrefix(sourcePackage)
            rawProcess.startsWith("$sourcePackage.") -> targetPackage + rawProcess.removePrefix(sourcePackage)
            else -> null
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
