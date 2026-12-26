package com.multiclone.app.domain.model

enum class CloneStage(val label: String) {
    IDLE("대기 중"),
    PREPARING("설치 준비 중"),
    EXTRACTING("APK 추출 중"),
    PATCHING_MANIFEST("매니페스트 패치 중"),
    REPACKAGING("APK 재패키징 및 정렬 중"),
    SIGNING("APK v2/v3 서명 중"),
    INSTALLING("시스템 설치 요청 중"),
    WAITING_FOR_SYSTEM("Android 설치 결과 대기 중"),
    COMPLETED("완료"),
    INTERRUPTED("설치 취소 또는 중단"),
    BLOCKED("설치 차단"),
    FAILED("실패");

    val isRunning: Boolean
        get() = when (this) {
            PREPARING, EXTRACTING, PATCHING_MANIFEST, REPACKAGING, SIGNING,
            INSTALLING, WAITING_FOR_SYSTEM -> true
            IDLE, COMPLETED, INTERRUPTED, BLOCKED, FAILED -> false
        }
}

data class CloneProgress(
    val stage: CloneStage = CloneStage.IDLE,
    val progressFraction: Float = 0f,
    val message: String = "",
    val errorDetail: String? = null
) {
    companion object {
        fun waitingForSystem() = CloneProgress(
            stage = CloneStage.WAITING_FOR_SYSTEM,
            message = "설치 확인이나 유해 앱 검사 화면이 나오면 안내를 따라 주세요. 결과가 오면 자동으로 표시돼요."
        )
    }
}
