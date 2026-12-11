package com.multiclone.app.domain.model

enum class WorkProfileMode {
    /** 기기에 직장 프로필이 아직 없음 (MultiClone으로 새로 생성 가능) */
    NONE,
    /** MultiClone이 Profile Owner로 동작 중인 직장 프로필(직장 공간 내부 컨텍스트) */
    OWNED_BY_MULTICLONE_INSIDE_WORK,
    /** 개인 프로필에서 실행 중이며, MultiClone이 소유한 직장 프로필이 존재함 */
    OWNED_BY_MULTICLONE_FROM_PERSONAL,
    /** Island, Shelter 또는 회사 MDM 등 외부 앱이 관리하는 직장 프로필이 이미 존재함 */
    EXTERNAL_WORK_PROFILE
}

data class WorkProfileAppInfo(
    val packageName: String,
    val activityClassName: String,
    val appName: String
)

data class WorkProfileUiState(
    val mode: WorkProfileMode = WorkProfileMode.NONE,
    val isSupportedByDevice: Boolean = true,
    val isInsideWorkProfile: Boolean = false,
    val workApps: List<WorkProfileAppInfo> = emptyList(),
    val isLoading: Boolean = false,
    val hasWorkPlayStore: Boolean = false,
    val statusMessage: String = ""
) {
    companion object {
        fun resolveMode(
            isProfileOwnerNow: Boolean,
            hasSecondaryWorkProfile: Boolean,
            isWorkProfileOwnedBySelf: Boolean
        ): WorkProfileMode {
            return when {
                isProfileOwnerNow -> WorkProfileMode.OWNED_BY_MULTICLONE_INSIDE_WORK
                !hasSecondaryWorkProfile -> WorkProfileMode.NONE
                isWorkProfileOwnedBySelf -> WorkProfileMode.OWNED_BY_MULTICLONE_FROM_PERSONAL
                else -> WorkProfileMode.EXTERNAL_WORK_PROFILE
            }
        }
    }
}
