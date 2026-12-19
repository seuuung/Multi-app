package com.multiclone.app.domain.model

data class CloneConfig(
    val sourcePackageName: String,
    val targetPackageName: String,
    val targetAppName: String,
    val cloneIndex: Int,
    val virtual: Boolean = false,
    val groupId: Long? = null,
    val pinAfterInstall: Boolean = false
) {
    fun validate(): String? {
        if (virtual != VirtualSpace.isInstance(targetPackageName)) {
            return "가상 공간 전용 패키지명을 확인해 주세요."
        }
        if (virtual && VirtualSpace.isInstance(sourcePackageName)) {
            return "가상 공간 대신 원본 앱을 선택해 주세요."
        }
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
