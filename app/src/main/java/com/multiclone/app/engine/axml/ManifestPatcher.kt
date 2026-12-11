package com.multiclone.app.engine.axml

data class ManifestPatchRequest(
    val sourcePackageName: String,
    val targetPackageName: String,
    val cloneSuffix: String,
    /**
     * null이 아닌 경우에만 <application android:label>을 문자열로 덮어씁니다.
     * 원본 앱 이름을 그대로 유지하려면 null을 전달합니다.
     */
    val customAppLabel: String? = null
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

        var patchedPackage = false
        var normalizedClassCount = 0
        var patchedAuthorityCount = 0
        var patchedPermissionCount = 0
        var patchedAppLabel = false

        // 2차 스캔: 실제 속성 패치
        for (element in startElements) {
            val tagName = doc.getString(element.nameIndex) ?: continue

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

                // 사용자 커스텀 앱 라벨 적용 (지정된 경우에만)
                if (tagName == "application" && !request.customAppLabel.isNullOrBlank()) {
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
