package com.multiclone.app.domain.model

data class CloneConfig(
    val sourcePackageName: String,
    val targetPackageName: String,
    val targetAppName: String,
    val cloneIndex: Int
) {
    fun validate(): String? {
        if (targetPackageName.isBlank()) {
            return "복제 패키지명을 입력해 주세요."
        }
        if (targetPackageName == sourcePackageName) {
            return "복제 패키지명은 원본 패키지명과 달라야 합니다."
        }
        val packageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
        if (!packageRegex.matches(targetPackageName)) {
            return "올바른 Android 패키지명 형식이 아닙니다. (예: com.example.app.mc1)"
        }
        if (targetAppName.isBlank()) {
            return "복제 앱 이름을 입력해 주세요."
        }
        return null
    }
}
