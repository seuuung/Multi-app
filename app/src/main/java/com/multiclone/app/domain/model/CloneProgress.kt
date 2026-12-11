package com.multiclone.app.domain.model

enum class CloneStage(val label: String) {
    IDLE("대기 중"),
    EXTRACTING("APK 추출 중"),
    PATCHING_MANIFEST("매니페스트 패치 중"),
    REPACKAGING("APK 재패키징 및 정렬 중"),
    SIGNING("APK v2/v3 서명 중"),
    INSTALLING("시스템 설치 요청 중"),
    COMPLETED("완료"),
    FAILED("실패")
}

data class CloneProgress(
    val stage: CloneStage = CloneStage.IDLE,
    val progressFraction: Float = 0f,
    val message: String = "",
    val errorDetail: String? = null
)
