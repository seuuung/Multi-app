package com.multiclone.app.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.multiclone.app.AppContainer
import com.multiclone.app.data.local.ClonedAppEntity
import com.multiclone.app.domain.model.CloneConfig
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import com.multiclone.app.domain.model.CompatibilityReport
import com.multiclone.app.domain.model.InstalledAppInfo
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.engine.apk.InstallEvent
import com.multiclone.app.engine.apk.InstallEventBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SelectedCloneDraft(
    val sourceApp: InstalledAppInfo,
    val suggestedIndex: Int,
    val targetAppName: String,
    val targetPackageName: String,
    val compatibilityReport: CompatibilityReport? = null,
    val isAnalyzing: Boolean = true
)

data class SettingsState(
    val canInstallPackages: Boolean = false,
    val isMultiProfileSupported: Boolean = false,
    val activeWebProfileCount: Int = 0,
    val signingFingerprint: String = "불러오는 중..."
)

class MultiCloneViewModel(
    private val container: AppContainer
) : ViewModel() {

    val clonedApps: StateFlow<List<ClonedAppEntity>> = container.clonedAppRepository
        .observeClonedApps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val webProfiles: StateFlow<List<WebProfile>> = container.webProfileRepository
        .observeWebProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val _includeSystemApps = MutableStateFlow(false)
    val includeSystemApps: StateFlow<Boolean> = _includeSystemApps.asStateFlow()

    private val _selectedDraft = MutableStateFlow<SelectedCloneDraft?>(null)
    val selectedDraft: StateFlow<SelectedCloneDraft?> = _selectedDraft.asStateFlow()

    private val _cloneProgress = MutableStateFlow(CloneProgress())
    val cloneProgress: StateFlow<CloneProgress> = _cloneProgress.asStateFlow()

    private val _settingsState = MutableStateFlow(SettingsState())
    val settingsState: StateFlow<SettingsState> = _settingsState.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val _installConfirmIntents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val installConfirmIntents: SharedFlow<Intent> = _installConfirmIntents.asSharedFlow()

    private var pendingCloneMetadata: Pair<InstalledAppInfo, CloneConfig>? = null

    init {
        loadInstalledApps()
        refreshSettings()
        observeInstallEvents()
    }

    private fun observeInstallEvents() {
        viewModelScope.launch {
            InstallEventBus.events.collect { event ->
                when (event) {
                    is InstallEvent.ConfirmationRequired -> {
                        _installConfirmIntents.tryEmit(event.confirmIntent)
                    }

                    is InstallEvent.Succeeded -> {
                        val pending = pendingCloneMetadata
                        if (pending != null && pending.second.targetPackageName == event.targetPackageName) {
                            val (sourceApp, config) = pending
                            container.clonedAppRepository.saveClonedApp(
                                ClonedAppEntity(
                                    sourcePackageName = sourceApp.packageName,
                                    sourceAppName = sourceApp.appName,
                                    targetPackageName = config.targetPackageName,
                                    targetAppName = config.targetAppName,
                                    cloneIndex = config.cloneIndex,
                                    versionName = sourceApp.versionName,
                                    isSplitApk = sourceApp.isSplitApk
                                )
                            )
                            pendingCloneMetadata = null
                        }
                        _cloneProgress.value = CloneProgress(
                            stage = CloneStage.COMPLETED,
                            progressFraction = 1f,
                            message = "복제 앱 설치가 완료되었습니다: ${event.targetPackageName}"
                        )
                        _toastMessages.tryEmit("복제 앱이 설치되었습니다.")
                    }

                    is InstallEvent.Failed -> {
                        pendingCloneMetadata = null
                        _cloneProgress.value = CloneProgress(
                            stage = CloneStage.FAILED,
                            progressFraction = 0f,
                            message = "앱 설치 실패",
                            errorDetail = event.message
                        )
                    }
                }
            }
        }
    }

    fun loadInstalledApps(includeSystem: Boolean = _includeSystemApps.value) {
        _includeSystemApps.value = includeSystem
        viewModelScope.launch {
            _isLoadingApps.value = true
            runCatching {
                container.installedAppsRepository.getInstalledApps(includeSystem)
            }.onSuccess { apps ->
                _installedApps.value = apps
            }.onFailure { err ->
                _toastMessages.tryEmit("앱 목록을 불러오지 못했습니다: ${err.message}")
            }
            _isLoadingApps.value = false
        }
    }

    fun selectAppForClone(app: InstalledAppInfo) {
        viewModelScope.launch {
            val nextIdx = container.clonedAppRepository.suggestNextCloneIndex(app.packageName)
            _selectedDraft.value = SelectedCloneDraft(
                sourceApp = app,
                suggestedIndex = nextIdx,
                // 기본 표시 이름은 원본 앱 이름 그대로 설정하며 사용자가 자유롭게 수정 가능
                targetAppName = app.appName,
                targetPackageName = "${app.packageName}.mc$nextIdx",
                compatibilityReport = null,
                isAnalyzing = true
            )
            _cloneProgress.value = CloneProgress()

            val report = container.compatibilityAnalyzer.analyze(app)
            _selectedDraft.update { current ->
                if (current?.sourceApp?.packageName == app.packageName) {
                    current.copy(compatibilityReport = report, isAnalyzing = false)
                } else {
                    current
                }
            }
        }
    }

    fun updateDraftAppName(newName: String) {
        _selectedDraft.update { it?.copy(targetAppName = newName) }
    }

    fun updateDraftPackageName(newPackageName: String) {
        _selectedDraft.update { it?.copy(targetPackageName = newPackageName) }
    }

    fun dismissCloneDraft() {
        _selectedDraft.value = null
        _cloneProgress.value = CloneProgress()
    }

    fun startClone() {
        val draft = _selectedDraft.value ?: return
        val config = CloneConfig(
            sourcePackageName = draft.sourceApp.packageName,
            targetPackageName = draft.targetPackageName.trim(),
            targetAppName = draft.targetAppName.trim(),
            cloneIndex = draft.suggestedIndex
        )
        pendingCloneMetadata = draft.sourceApp to config

        viewModelScope.launch {
            container.apkClonerEngine.cloneAndInstall(draft.sourceApp, config)
                .collect { progress ->
                    _cloneProgress.value = progress
                    if (progress.stage == CloneStage.FAILED) {
                        pendingCloneMetadata = null
                    }
                }
        }
    }

    fun isCloneInstalled(targetPackageName: String): Boolean {
        return container.clonedAppRepository.isCloneInstalled(targetPackageName)
    }

    fun deleteClonedRecord(id: Long) {
        viewModelScope.launch {
            container.clonedAppRepository.removeRecord(id)
        }
    }

    fun createWebProfile(
        displayName: String,
        url: String,
        presetId: String? = null,
        useDesktopMode: Boolean = false,
        accentColorHex: Long = 0xFF1A56DB
    ) {
        if (displayName.isBlank()) {
            _toastMessages.tryEmit("프로필 이름을 입력해 주세요.")
            return
        }
        viewModelScope.launch {
            runCatching {
                container.webProfileRepository.createProfile(
                    displayName = displayName,
                    url = url,
                    presetId = presetId,
                    useDesktopMode = useDesktopMode,
                    accentColorHex = accentColorHex
                )
            }.onSuccess {
                refreshSettings()
                _toastMessages.tryEmit("웹 프로필 '${it.displayName}'이 생성되었습니다.")
            }.onFailure { err ->
                _toastMessages.tryEmit("웹 프로필 생성 실패: ${err.message}")
            }
        }
    }

    fun deleteWebProfile(profile: WebProfile) {
        viewModelScope.launch {
            container.webProfileManager.deleteProfileData(profile.profileKey)
            container.webProfileRepository.deleteProfile(profile.id)
            refreshSettings()
            _toastMessages.tryEmit("'${profile.displayName}' 프로필 및 세션 데이터가 삭제되었습니다.")
        }
    }

    fun requestPinWebShortcut(profile: WebProfile) {
        val requested = container.webShortcutManager.requestPinShortcut(profile)
        val msg = if (requested) {
            "홈 화면 바로가기 추가를 요청했습니다."
        } else {
            "현재 런처에서 홈 화면 바로가기 추가를 지원하지 않습니다."
        }
        _toastMessages.tryEmit(msg)
    }

    fun buildInstallPermissionIntent(): Intent {
        return container.splitApkInstaller.buildInstallPermissionSettingsIntent()
    }

    fun refreshSettings() {
        viewModelScope.launch {
            val canInstall = container.splitApkInstaller.canRequestPackageInstalls()
            val multiProfile = container.webProfileManager.isMultiProfileSupported()
            val activeCount = container.webProfileManager.listActiveProfileNames().size
            val fingerprint = withContext(Dispatchers.IO) {
                runCatching {
                    container.signerManager.getOrCreateKeyMaterial().sha256Fingerprint
                }.getOrElse { "키 로드 오류: ${it.message}" }
            }
            _settingsState.value = SettingsState(
                canInstallPackages = canInstall,
                isMultiProfileSupported = multiProfile,
                activeWebProfileCount = activeCount,
                signingFingerprint = fingerprint
            )
        }
    }

    fun regenerateSigningKey() {
        viewModelScope.launch {
            val fingerprint = withContext(Dispatchers.IO) {
                container.signerManager.regenerateKeyMaterial().sha256Fingerprint
            }
            _settingsState.update { it.copy(signingFingerprint = fingerprint) }
            _toastMessages.tryEmit("새 로컬 서명 키가 생성되었습니다.")
        }
    }

    fun clearWorkCache() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                container.apkClonerEngine.clearAllWorkCache()
            }
            val mb = bytes / (1024.0 * 1024.0)
            _toastMessages.tryEmit("임시 캐시 %.2f MB를 정리했습니다.".format(mb))
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MultiCloneViewModel(container) as T
        }
    }
}
