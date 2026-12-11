package com.multiclone.app.domain.model

enum class CompatibilityLevel(val label: String) {
    GOOD("복제 적합"),
    CAUTION("주의 필요"),
    LIMITED("제한 가능성 높음")
}

data class CompatibilityNote(
    val title: String,
    val description: String,
    val isWarning: Boolean
)

data class CompatibilityReport(
    val packageName: String,
    val level: CompatibilityLevel,
    val isSplitApk: Boolean,
    val splitCount: Int,
    val hasGmsOrFirebaseHint: Boolean,
    val hasNativeLibraries: Boolean,
    val notes: List<CompatibilityNote>
)
