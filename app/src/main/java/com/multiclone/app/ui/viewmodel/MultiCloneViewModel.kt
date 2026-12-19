package com.multiclone.app.ui.viewmodel

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.webkit.WebViewDatabase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.multiclone.app.AppContainer
import com.multiclone.app.BuildConfig
import com.multiclone.app.data.local.ClonedAppEntity
import com.multiclone.app.data.local.SpaceGroup
import com.multiclone.app.data.repository.WebProfileRepository
import com.multiclone.app.domain.model.CloneConfig
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import com.multiclone.app.domain.model.ClonedAppRuntimeStatus
import com.multiclone.app.domain.model.CompatibilityReport
import com.multiclone.app.domain.model.InstalledAppInfo
import com.multiclone.app.domain.model.VirtualSpace
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import com.multiclone.app.domain.model.UpdateStatus
import com.multiclone.app.domain.model.UpdateUiState
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.domain.model.WorkProfileAppInfo
import com.multiclone.app.domain.model.WorkProfileUiState
import com.multiclone.app.engine.apk.InstallEvent
import com.multiclone.app.engine.apk.InstallEventBus
import com.multiclone.app.engine.virtual.VirtualAppInspection
import com.multiclone.app.engine.security.PrivacyPreferences
import com.multiclone.app.engine.network.NetworkPrivacyConfig
import com.multiclone.app.engine.network.NetworkPrivacyUiState
import com.multiclone.app.engine.update.UpdateCheckResult
import com.multiclone.app.engine.web.ActiveWebProfileWindowRegistry
import com.multiclone.app.engine.web.adblock.AdBlockUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    val isAnalyzing: Boolean = true,
    val virtual: Boolean = false,
    val groupId: Long? = null,
    val pinAfterInstall: Boolean = false
)

data class RenameCloneDraft(
    val clonedApp: ClonedAppEntity,
    val newAppName: String
)

data class SyncCloneDraft(
    val clonedApp: ClonedAppEntity,
    val status: ClonedAppRuntimeStatus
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

    private val clones = container.clonedAppRepository
    val groups = clones.observeGroups().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun saveGroup(group: SpaceGroup) {
        val name = group.name.trim()
        if (name.isBlank() || groups.value.any { it.id != group.id && it.name.equals(name, true) }) {
            _toastMessages.tryEmit("비어 있지 않은 다른 이름을 입력해 주세요.")
            return
        }
        viewModelScope.launch { clones.saveGroup(group.copy(name = name)) }
    }

    fun removeGroup(group: SpaceGroup) {
        viewModelScope.launch { clones.removeGroup(group.id) }
    }

    fun moveToGroup(app: ClonedAppEntity, groupId: Long?) {
        if (VirtualSpace.isInstance(app.targetPackageName)) {
            viewModelScope.launch { clones.assignGroup(app.id, groupId) }
        }
    }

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

    private val _renameDraft = MutableStateFlow<RenameCloneDraft?>(null)
    val renameDraft: StateFlow<RenameCloneDraft?> = _renameDraft.asStateFlow()

    private val _renameProgress = MutableStateFlow(CloneProgress())
    val renameProgress: StateFlow<CloneProgress> = _renameProgress.asStateFlow()

    private val _clonedAppStatuses = MutableStateFlow<Map<String, ClonedAppRuntimeStatus>>(emptyMap())
    val clonedAppStatuses: StateFlow<Map<String, ClonedAppRuntimeStatus>> = _clonedAppStatuses.asStateFlow()

    private val _syncDraft = MutableStateFlow<SyncCloneDraft?>(null)
    val syncDraft: StateFlow<SyncCloneDraft?> = _syncDraft.asStateFlow()

    private val _syncProgress = MutableStateFlow(CloneProgress())
    val syncProgress: StateFlow<CloneProgress> = _syncProgress.asStateFlow()

    private val _settingsState = MutableStateFlow(SettingsState())
    val settingsState: StateFlow<SettingsState> = _settingsState.asStateFlow()

    private val _updateState = MutableStateFlow(loadInitialUpdateState())
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _workProfileState = MutableStateFlow(WorkProfileUiState())
    val workProfileState: StateFlow<WorkProfileUiState> = _workProfileState.asStateFlow()

    val privacyPreferences: StateFlow<PrivacyPreferences> = container.privacyConfigStore.preferences
    val isAppUnlocked: StateFlow<Boolean> = container.appLockSessionTracker.isUnlocked
    val isHiddenVaultUnlocked: StateFlow<Boolean> = container.hiddenVaultSessionTracker.isUnlocked
    val adBlockState: StateFlow<AdBlockUiState> = container.adBlockManager.state
    val networkPrivacyState: StateFlow<NetworkPrivacyUiState> = container.networkPrivacyController.uiState

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val _installConfirmIntents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val installConfirmIntents: SharedFlow<Intent> = _installConfirmIntents.asSharedFlow()

    private var pendingCloneMetadata: Pair<InstalledAppInfo, CloneConfig>? = null
    private var pendingRenameMetadata: Pair<ClonedAppEntity, String>? = null
    private var pendingSyncMetadata: Pair<ClonedAppEntity, InstalledAppInfo>? = null

    init {
        loadInstalledApps()
        refreshSettings()
        refreshWorkProfile()
        observeInstallEvents()
        observeClonedAppStatuses()
        reconcileOrphanedWebData()
        if (container.updateConfigStore.isAutoCheckEnabled()) {
            checkForUpdates(silentIfUpToDateOrError = true)
        }
    }

    private fun observeClonedAppStatuses() {
        viewModelScope.launch {
            clonedApps.collect { list ->
                refreshClonedAppStatuses(list)
            }
        }
    }

    fun refreshClonedAppStatuses(list: List<ClonedAppEntity> = clonedApps.value) {
        viewModelScope.launch {
            val map = buildMap {
                for (item in list) {
                    val cloneInfo = container.installedAppsRepository.getInstalledApp(item.targetPackageName)
                    val sourceInfo = container.installedAppsRepository.getInstalledApp(item.sourcePackageName)
                    if (cloneInfo == null && VirtualSpace.isInstance(item.targetPackageName)) {
                        runCatching {
                            ShortcutManagerCompat.disableShortcuts(
                                container.application, listOf(item.targetPackageName), "삭제된 가상 공간 앱이에요."
                            )
                        }
                    }
                    put(item.targetPackageName, ClonedAppRuntimeStatus.resolve(cloneInfo, sourceInfo))
                }
            }
            _clonedAppStatuses.value = map
        }
    }

    private fun loadInitialUpdateState(): UpdateUiState {
        val store = container.updateConfigStore
        return UpdateUiState(
            currentVersionName = BuildConfig.VERSION_NAME,
            repoSlug = store.getRepoSlug(),
            hasTokenConfigured = store.hasToken(),
            tokenPreview = store.getTokenPreview(),
            autoCheckOnStartup = store.isAutoCheckEnabled()
        )
    }

    private fun observeInstallEvents() {
        viewModelScope.launch {
            InstallEventBus.events.collect { event ->
                when (event) {
                    is InstallEvent.ConfirmationRequired -> {
                        _installConfirmIntents.tryEmit(event.confirmIntent)
                    }

                    is InstallEvent.Succeeded -> {
                        if (event.targetPackageName == container.selfPackageName) {
                            _updateState.update {
                                it.copy(
                                    status = UpdateStatus.UP_TO_DATE,
                                    statusMessage = "앱 업데이트 설치가 완료되었습니다.",
                                    errorMessage = null,
                                    showUpdateDialog = false
                                )
                            }
                            _toastMessages.tryEmit("MultiClone 업데이트가 완료되었습니다.")
                            return@collect
                        }

                        val pendingSync = pendingSyncMetadata
                        if (pendingSync != null && pendingSync.first.targetPackageName == event.targetPackageName) {
                            val (entity, latestSource) = pendingSync
                            clones.syncVersion(entity.id, latestSource.versionName, latestSource.isSplitApk)
                            pendingSyncMetadata = null
                            val message = if (VirtualSpace.isInstance(entity.targetPackageName)) {
                                "공간 엔진을 업데이트했어요."
                            } else "원본 최신 버전(v${latestSource.versionName})으로 업데이트되었습니다."
                            _syncProgress.value = CloneProgress(
                                stage = CloneStage.COMPLETED,
                                progressFraction = 1f,
                                message = message
                            )
                            refreshClonedAppStatuses()
                            _toastMessages.tryEmit(message)
                            return@collect
                        }

                        val pendingRename = pendingRenameMetadata
                        if (pendingRename != null && pendingRename.first.targetPackageName == event.targetPackageName) {
                            val (entity, newName) = pendingRename
                            clones.rename(entity.id, newName)
                            pendingRenameMetadata = null
                            _renameProgress.value = CloneProgress(
                                stage = CloneStage.COMPLETED,
                                progressFraction = 1f,
                                message = "앱 이름이 '$newName'(으)로 변경되었습니다."
                            )
                            _toastMessages.tryEmit("복제 앱 이름이 '$newName'(으)로 변경되었습니다.")
                            return@collect
                        }

                        val pending = pendingCloneMetadata
                        if (pending != null && pending.second.targetPackageName == event.targetPackageName) {
                            val (sourceApp, config) = pending
                            val record = ClonedAppEntity(
                                sourcePackageName = sourceApp.packageName,
                                sourceAppName = sourceApp.appName,
                                targetPackageName = config.targetPackageName,
                                targetAppName = config.targetAppName,
                                cloneIndex = config.cloneIndex,
                                versionName = sourceApp.versionName,
                                isSplitApk = sourceApp.isSplitApk,
                                groupId = config.groupId?.takeIf { id -> groups.value.any { it.id == id } }
                            )
                            clones.saveClonedApp(record)
                            if (config.virtual && config.pinAfterInstall) requestPinSpace(record)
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
                        if (event.targetPackageName == container.selfPackageName) {
                            _updateState.update {
                                it.copy(
                                    status = UpdateStatus.ERROR,
                                    statusMessage = "업데이트 설치 실패",
                                    errorMessage = event.message
                                )
                            }
                            return@collect
                        }

                        val pendingSync = pendingSyncMetadata
                        if (pendingSync != null && pendingSync.first.targetPackageName == event.targetPackageName) {
                            pendingSyncMetadata = null
                            _syncProgress.value = CloneProgress(
                                stage = CloneStage.FAILED,
                                progressFraction = 0f,
                                message = "복제 앱 업데이트 설치 실패",
                                errorDetail = event.message
                            )
                            return@collect
                        }

                        val pendingRename = pendingRenameMetadata
                        if (pendingRename != null && pendingRename.first.targetPackageName == event.targetPackageName) {
                            pendingRenameMetadata = null
                            _renameProgress.value = CloneProgress(
                                stage = CloneStage.FAILED,
                                progressFraction = 0f,
                                message = "앱 이름 변경 설치 실패",
                                errorDetail = event.message
                            )
                            return@collect
                        }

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

    fun checkForUpdates(silentIfUpToDateOrError: Boolean = false) {
        viewModelScope.launch {
            _updateState.update {
                it.copy(
                    status = UpdateStatus.CHECKING,
                    statusMessage = "GitHub 최신 릴리스 확인 중...",
                    errorMessage = null
                )
            }

            when (val result = container.appUpdateManager.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateState.update {
                        it.copy(
                            status = UpdateStatus.UPDATE_AVAILABLE,
                            latestRelease = result.release,
                            statusMessage = "새 버전 ${result.release.tagName} 사용 가능",
                            errorMessage = null,
                            showUpdateDialog = true
                        )
                    }
                }

                is UpdateCheckResult.UpToDate -> {
                    _updateState.update {
                        it.copy(
                            status = UpdateStatus.UP_TO_DATE,
                            statusMessage = "현재 최신 버전(v${BuildConfig.VERSION_NAME})입니다.",
                            errorMessage = null
                        )
                    }
                    if (!silentIfUpToDateOrError) {
                        _toastMessages.tryEmit("이미 최신 버전(v${BuildConfig.VERSION_NAME})입니다.")
                    }
                }

                is UpdateCheckResult.Failed -> {
                    _updateState.update {
                        it.copy(
                            status = if (silentIfUpToDateOrError) UpdateStatus.IDLE else UpdateStatus.ERROR,
                            statusMessage = if (silentIfUpToDateOrError) "" else "업데이트 확인 실패",
                            errorMessage = if (silentIfUpToDateOrError) null else result.message
                        )
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val release = _updateState.value.latestRelease ?: return
        viewModelScope.launch {
            _updateState.update {
                it.copy(
                    status = UpdateStatus.DOWNLOADING,
                    downloadProgress = 0f,
                    statusMessage = "${release.tagName} APK 다운로드 중...",
                    errorMessage = null
                )
            }

            runCatching {
                container.appUpdateManager.downloadAndInstallUpdate(
                    release = release,
                    onProgress = { progress ->
                        _updateState.update {
                            it.copy(
                                status = UpdateStatus.DOWNLOADING,
                                downloadProgress = progress,
                                statusMessage = "${release.tagName} 다운로드 중 (${(progress * 100).toInt()}%)"
                            )
                        }
                    }
                )
            }.onSuccess {
                _updateState.update {
                    it.copy(
                        status = UpdateStatus.INSTALLING,
                        downloadProgress = 1f,
                        statusMessage = "시스템 업데이트 확인 창에서 설치를 완료해 주세요."
                    )
                }
            }.onFailure { err ->
                _updateState.update {
                    it.copy(
                        status = UpdateStatus.ERROR,
                        statusMessage = "업데이트 다운로드/설치 실패",
                        errorMessage = err.message ?: err.javaClass.simpleName
                    )
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_updateState.value.latestRelease != null) {
            _updateState.update { it.copy(showUpdateDialog = true) }
        }
    }

    fun dismissUpdateDialog() {
        val current = _updateState.value.status
        if (current != UpdateStatus.DOWNLOADING) {
            _updateState.update { it.copy(showUpdateDialog = false) }
        }
    }

    fun saveUpdateRepoSlug(slug: String) {
        val trimmed = slug.trim()
        if (trimmed.isBlank()) {
            _toastMessages.tryEmit("저장소 경로(owner/repo)를 입력해 주세요.")
            return
        }
        container.updateConfigStore.setRepoSlug(trimmed)
        _updateState.update {
            it.copy(repoSlug = container.updateConfigStore.getRepoSlug())
        }
        _toastMessages.tryEmit("업데이트 저장소 경로가 저장되었습니다.")
    }

    fun saveGitHubToken(rawToken: String) {
        if (rawToken.isBlank()) {
            _toastMessages.tryEmit("저장할 토큰을 입력해 주세요.")
            return
        }
        runCatching {
            container.updateConfigStore.saveToken(rawToken)
        }.onSuccess {
            _updateState.update {
                it.copy(
                    hasTokenConfigured = container.updateConfigStore.hasToken(),
                    tokenPreview = container.updateConfigStore.getTokenPreview(),
                    errorMessage = null
                )
            }
            _toastMessages.tryEmit("GitHub 토큰이 Android Keystore로 암호화 저장되었습니다.")
        }.onFailure { err ->
            _toastMessages.tryEmit("토큰 암호화 저장 실패: ${err.message}")
        }
    }

    fun clearGitHubToken() {
        container.updateConfigStore.clearToken()
        _updateState.update {
            it.copy(
                hasTokenConfigured = false,
                tokenPreview = ""
            )
        }
        _toastMessages.tryEmit("저장된 GitHub 토큰을 삭제했습니다.")
    }

    fun setAutoCheckOnStartup(enabled: Boolean) {
        container.updateConfigStore.setAutoCheckEnabled(enabled)
        _updateState.update { it.copy(autoCheckOnStartup = enabled) }
    }

    fun setSecureWindowEnabled(enabled: Boolean) {
        container.privacyConfigStore.setSecureWindowEnabled(enabled)
        val msg = if (enabled) {
            "창 보호(최근 앱 미리보기 가림·캡처 차단)가 켜졌습니다."
        } else {
            "창 보호가 꺼졌습니다."
        }
        _toastMessages.tryEmit(msg)
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        container.privacyConfigStore.setBiometricLockEnabled(enabled)
        if (enabled) {
            container.appLockSessionTracker.markUnlocked()
            _toastMessages.tryEmit("지문·생체인증 앱 잠금이 켜졌습니다.")
        } else {
            _toastMessages.tryEmit("지문·생체인증 앱 잠금이 꺼졌습니다.")
        }
    }

    fun setBlockThirdPartyCookies(enabled: Boolean) {
        container.privacyConfigStore.setBlockThirdPartyCookies(enabled)
        val msg = if (enabled) {
            "웹 프로필 서드파티 쿠키 차단이 켜졌습니다."
        } else {
            "웹 프로필 서드파티 쿠키 차단이 꺼졌습니다."
        }
        _toastMessages.tryEmit(msg)
    }

    fun setBlockExternalWebDownloads(enabled: Boolean) {
        container.privacyConfigStore.setBlockExternalWebDownloads(enabled)
        val msg = if (enabled) {
            "웹 외부 시스템 다운로드 차단이 켜졌습니다."
        } else {
            "일반 웹 프로필의 외부 다운로드 차단이 꺼졌습니다. (숨김 프로필은 유지)"
        }
        _toastMessages.tryEmit(msg)
    }

    fun markAppUnlocked() {
        container.appLockSessionTracker.markUnlocked()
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

    @Suppress("DEPRECATION")
    suspend fun inspectVirtualApp(packageName: String): VirtualAppInspection = withContext(Dispatchers.IO) {
        try {
            val current = container.installedAppsRepository.getInstalledApp(packageName)
                ?: return@withContext VirtualAppInspection.Unavailable("앱이 삭제됐어요. 목록을 새로고침해 주세요.")
            val pm = container.application.packageManager
            val entry = pm.getLaunchIntentForPackage(packageName)?.component?.className
            val info = pm.getPackageInfo(packageName, PackageManager.GET_PROVIDERS or
                PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or
                PackageManager.GET_META_DATA)
            val result = VirtualAppInspection.inspect(current, entry, info.providers.orEmpty().any { !it.exported })
            if (result !is VirtualAppInspection.Details) return@withContext result
            // Android 15 검증기에서 서로 다른 컴포넌트 배열을 합치면 원소의 타입 정보가 유실될 수 있다.
            val all = mutableListOf<android.content.pm.ComponentInfo>()
            info.activities?.let { all.addAll(it) }
            info.services?.let { all.addAll(it) }
            info.receivers?.let { all.addAll(it) }
            info.providers?.let { all.addAll(it) }
            result.copy(components = VirtualAppInspection.Components(
                application = info.applicationInfo?.className,
                activities = info.activities.orEmpty().size,
                aliases = info.activities.orEmpty().count { it.targetActivity != null },
                services = info.services.orEmpty().size,
                receivers = info.receivers.orEmpty().size,
                providers = info.providers.orEmpty().size,
                multiProcess = all.any { it.processName != info.applicationInfo?.processName },
                google = info.applicationInfo?.metaData?.containsKey("com.google.android.gms.version") == true ||
                    all.any { it.name.startsWith("com.google.android.gms.") || it.name.startsWith("com.google.firebase.") },
                supportedAbis = android.os.Build.SUPPORTED_ABIS.toList()
            ))
        } catch (_: PackageManager.NameNotFoundException) {
            VirtualAppInspection.Unavailable("앱이 삭제됐어요. 목록을 새로고침해 주세요.")
        } catch (_: SecurityException) {
            VirtualAppInspection.Unavailable("이 앱의 설치 정보를 읽을 권한이 없어요.")
        }
    }

    fun selectAppForClone(app: InstalledAppInfo, virtual: Boolean, group: SpaceGroup?) {
        viewModelScope.launch {
            val nextIdx = container.clonedAppRepository.suggestNextCloneIndex(app.packageName)
            _selectedDraft.value = SelectedCloneDraft(
                sourceApp = app,
                suggestedIndex = nextIdx,
                // 기본 표시 이름은 원본 앱 이름 그대로 설정하며 사용자가 자유롭게 수정 가능
                targetAppName = if (virtual) "${app.appName} · ${group?.name ?: nextIdx}" else app.appName,
                targetPackageName = if (virtual) VirtualSpace.newPackage() else "${app.packageName}.mc$nextIdx",
                compatibilityReport = null,
                isAnalyzing = !virtual,
                virtual = virtual,
                groupId = if (virtual) group?.id else null
            )
            _cloneProgress.value = CloneProgress()

            if (virtual) return@launch
            val report = container.compatibilityAnalyzer.analyze(app)
            _selectedDraft.update { current ->
                if (current?.sourceApp?.packageName == app.packageName && !current.virtual) {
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

    fun pinAfterInstall(pin: Boolean) {
        _selectedDraft.update { it?.copy(pinAfterInstall = pin) }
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
            cloneIndex = draft.suggestedIndex,
            virtual = draft.virtual,
            groupId = draft.groupId,
            pinAfterInstall = draft.pinAfterInstall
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

    fun openSyncClonedApp(cloned: ClonedAppEntity) {
        val status = _clonedAppStatuses.value[cloned.targetPackageName]
            ?: ClonedAppRuntimeStatus(isCloneInstalled = true, isSourceInstalled = false)
        _syncDraft.value = SyncCloneDraft(clonedApp = cloned, status = status)
        _syncProgress.value = CloneProgress()
    }

    fun dismissSyncDraft() {
        _syncDraft.value = null
        _syncProgress.value = CloneProgress()
    }

    fun startSyncClonedApp() {
        val draft = _syncDraft.value ?: return
        viewModelScope.launch {
            val latestSource = container.installedAppsRepository.getInstalledApp(draft.clonedApp.sourcePackageName)
            val installedClone = container.installedAppsRepository.getInstalledApp(draft.clonedApp.targetPackageName)

            if (latestSource == null) {
                _syncProgress.value = CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = "기기에 원본 앱이 설치되어 있지 않습니다.",
                    errorDetail = "Play Store에서 원본 앱(${draft.clonedApp.sourcePackageName})을 먼저 설치·업데이트해 주세요."
                )
                return@launch
            }
            if (installedClone == null) {
                _syncProgress.value = CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = "복제된 앱을 기기에서 찾을 수 없습니다.",
                    errorDetail = "${draft.clonedApp.targetPackageName} 패키지가 설치되어 있지 않습니다."
                )
                return@launch
            }

            pendingSyncMetadata = draft.clonedApp to latestSource
            container.apkClonerEngine.updateCloneFromLatestSource(
                latestSourceApp = latestSource,
                installedCloneApp = installedClone,
                targetAppName = draft.clonedApp.targetAppName,
                cloneIndex = draft.clonedApp.cloneIndex
            ).collect { progress ->
                _syncProgress.value = progress
                if (progress.stage == CloneStage.FAILED) {
                    pendingSyncMetadata = null
                }
            }
        }
    }

    fun openRenameClonedApp(cloned: ClonedAppEntity) {
        _renameDraft.value = RenameCloneDraft(
            clonedApp = cloned,
            newAppName = cloned.targetAppName
        )
        _renameProgress.value = CloneProgress()
    }

    fun updateRenameDraftName(newName: String) {
        _renameDraft.update { it?.copy(newAppName = newName) }
    }

    fun dismissRenameDraft() {
        _renameDraft.value = null
        _renameProgress.value = CloneProgress()
    }

    fun startRenameClonedApp() {
        val draft = _renameDraft.value ?: return
        val newName = draft.newAppName.trim()
        if (newName.isEmpty()) {
            _toastMessages.tryEmit("변경할 앱 이름을 입력해 주세요.")
            return
        }

        viewModelScope.launch {
            val installedClone = container.installedAppsRepository.getInstalledApp(draft.clonedApp.targetPackageName)
            if (installedClone == null) {
                _renameProgress.value = CloneProgress(
                    stage = CloneStage.FAILED,
                    progressFraction = 0f,
                    message = "설치된 복제 앱을 찾을 수 없습니다.",
                    errorDetail = "기기에 ${draft.clonedApp.targetPackageName} 패키지가 설치되어 있지 않습니다."
                )
                return@launch
            }

            pendingRenameMetadata = draft.clonedApp to newName
            container.apkClonerEngine.renameInstalledClone(installedClone, newName)
                .collect { progress ->
                    _renameProgress.value = progress
                    if (progress.stage == CloneStage.FAILED) {
                        pendingRenameMetadata = null
                    }
                }
        }
    }

    fun updateWebProfile(
        profile: WebProfile,
        newDisplayName: String,
        newUrl: String,
        newUseDesktopMode: Boolean
    ) {
        if (newDisplayName.isBlank()) {
            _toastMessages.tryEmit("프로필 이름을 입력해 주세요.")
            return
        }
        viewModelScope.launch {
            runCatching {
                val previousNormalizedUrl = WebProfileRepository.normalizeUrl(profile.url)
                val updatedNormalizedUrl = WebProfileRepository.normalizeUrl(newUrl)
                container.webProfileRepository.updateProfile(
                    profile.copy(
                        displayName = newDisplayName.trim(),
                        url = newUrl.trim(),
                        useDesktopMode = newUseDesktopMode
                    )
                )
                if (previousNormalizedUrl != updatedNormalizedUrl) {
                    container.webNavigationStateStore.clearState(profile.profileKey)
                }
            }.onSuccess {
                _toastMessages.tryEmit("'${newDisplayName.trim()}' 프로필이 수정되었습니다.")
            }.onFailure { err ->
                _toastMessages.tryEmit("프로필 수정 실패: ${err.message}")
            }
        }
    }

    fun unlockHiddenVault() {
        container.hiddenVaultSessionTracker.markUnlocked()
    }

    fun lockHiddenVault() {
        container.hiddenVaultSessionTracker.lockNow()
    }

    fun setWebProfileHidden(profile: WebProfile, hidden: Boolean) {
        viewModelScope.launch {
            runCatching {
                container.webProfileRepository.setProfileHidden(profile.id, hidden)
            }.onSuccess {
                _toastMessages.tryEmit(
                    if (hidden) {
                        "'${profile.displayName}' 프로필을 숨김 공간으로 이동했습니다."
                    } else {
                        "'${profile.displayName}' 프로필의 숨김을 해제했습니다."
                    }
                )
            }.onFailure { err ->
                _toastMessages.tryEmit("숨김 상태 변경 실패: ${err.message}")
            }
        }
    }

    fun createWebProfile(
        displayName: String,
        url: String,
        presetId: String? = null,
        useDesktopMode: Boolean = false,
        accentColorHex: Long = 0xFF1A56DB,
        isHidden: Boolean = false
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
                    accentColorHex = accentColorHex,
                    isHidden = isHidden
                )
            }.onSuccess {
                refreshSettings()
                val suffix = if (isHidden) " (숨김 공간에 저장)" else ""
                _toastMessages.tryEmit("웹 프로필 '${it.displayName}'이 생성되었습니다.$suffix")
            }.onFailure { err ->
                _toastMessages.tryEmit("웹 프로필 생성 실패: ${err.message}")
            }
        }
    }

    private fun reconcileOrphanedWebData() {
        viewModelScope.launch {
            runCatching {
                val validKeys = container.webProfileRepository
                    .observeWebProfiles()
                    .first()
                    .map { it.profileKey }
                    .toSet()
                val purgedProfiles = container.webProfileManager.purgeOrphanedProfiles(validKeys)
                val purgedStates = withContext(Dispatchers.IO) {
                    container.webNavigationStateStore.purgeOrphanedStates(validKeys)
                }
                if (purgedProfiles > 0 || purgedStates > 0) {
                    refreshSettings()
                }
            }
        }
    }

    fun deleteWebProfile(profile: WebProfile) {
        viewModelScope.launch {
            // 1. 실행 중인 웹 창과 WebView 인스턴스를 먼저 파기해 재저장 레이스 차단
            ActiveWebProfileWindowRegistry.terminateAndPurge(profile.profileKey)
            // 2. ProfileStore·쿠키·WebStorage·위치 권한 데이터 삭제 (재시도 포함)
            val profileDeleted = container.webProfileManager.deleteProfileData(profile.profileKey)
            // 3. 암호화된 탐색 기록 JSON 및 바이너리 스냅샷 0바이트 덮어쓰기 후 삭제
            withContext(Dispatchers.IO) {
                container.webNavigationStateStore.clearState(profile.profileKey)
            }
            // 4. 고정/동적 홈 화면 바로가기 비활성화
            container.webShortcutManager.disableShortcut(profile.profileKey)
            // 5. 공유 네트워크 디버그 로그 및 레거시 WebViewDatabase 폼/인증 흔적 정리
            container.networkPrivacyController.clearDebugLogs()
            runCatching {
                WebViewDatabase.getInstance(container.application).apply {
                    clearFormData()
                    clearHttpAuthUsernamePassword()
                }
            }
            // 6. Room DB 프로필 레코드 삭제
            container.webProfileRepository.deleteProfile(profile.id)
            container.webNavigationStateStore.clearToolbarMode(profile.profileKey)
            refreshSettings()
            val message = if (profileDeleted) {
                "'${profile.displayName}' 프로필과 모든 세션·탐색 기록이 삭제되었습니다."
            } else {
                "'${profile.displayName}' 프로필이 삭제되었습니다. (사용 중이던 WebView 세션은 다음 실행 시 자동 정리됩니다.)"
            }
            _toastMessages.tryEmit(message)
        }
    }

    fun requestPinSpace(app: ClonedAppEntity) {
        if (!VirtualSpace.isInstance(app.targetPackageName)) return
        val context = container.application
        val pm = context.packageManager
        val requested = runCatching {
            val intent = pm.getLaunchIntentForPackage(app.targetPackageName) ?: return@runCatching false
            val icon = pm.getApplicationIcon(app.sourcePackageName).toBitmap(144, 144)
                .copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(icon)
            val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = groups.value.firstOrNull { it.id == app.groupId }?.color ?: 0xff3478f6.toInt()
            }
            canvas.drawCircle(113f, 113f, 30f, badge)
            badge.color = android.graphics.Color.WHITE
            badge.textAlign = Paint.Align.CENTER
            badge.isFakeBoldText = true
            val number = app.cloneIndex.toString()
            badge.textSize = minOf(34f, 76f / number.length)
            canvas.drawText(number, 113f, 113f - (badge.ascent() + badge.descent()) / 2f, badge)
            val shortcut = ShortcutInfoCompat.Builder(context, app.targetPackageName)
                .setShortLabel(app.targetAppName)
                .setIcon(IconCompat.createWithBitmap(icon))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        }.getOrDefault(false)
        if (!requested) _toastMessages.tryEmit("홈 바로가기를 요청할 수 없어요. 원본 앱과 런처를 확인해 주세요.")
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

    fun refreshWorkProfile() {
        viewModelScope.launch {
            _workProfileState.update { it.copy(isLoading = true) }
            val state = runCatching { container.workProfileManager.inspectState() }
                .getOrElse { err ->
                    WorkProfileUiState(
                        isLoading = false,
                        statusMessage = "직장 공간 상태를 확인하지 못했습니다: ${err.message}"
                    )
                }
            _workProfileState.value = state
        }
    }

    fun buildProvisionWorkProfileIntent(): Intent {
        return container.workProfileManager.buildProvisionWorkProfileIntent()
    }

    fun buildWorkProfileSettingsIntent(): Intent {
        return container.workProfileManager.buildWorkProfileSettingsIntent()
    }

    fun launchWorkApp(app: WorkProfileAppInfo) {
        val launched = container.workProfileManager.launchWorkApp(app)
        if (!launched) {
            _toastMessages.tryEmit("'${app.appName}' 앱을 실행할 수 없습니다.")
        }
    }

    fun openMultiCloneInWorkProfile() {
        val opened = container.workProfileManager.openMultiCloneInWorkProfile()
        if (!opened) {
            _toastMessages.tryEmit("직장 공간의 MultiClone을 열 수 없습니다.")
        }
    }

    fun openWorkPlayStore(targetPackageName: String? = null) {
        val opened = container.workProfileManager.openWorkPlayStore(targetPackageName)
        if (!opened) {
            _toastMessages.tryEmit("직장 공간에 Play Store가 없거나 열 수 없습니다.")
        }
    }

    fun installOriginalApkIntoWorkProfile(app: InstalledAppInfo) {
        viewModelScope.launch {
            runCatching {
                container.workProfileManager.installOriginalApkIntoWorkProfile(app)
            }.onSuccess {
                _toastMessages.tryEmit("'${app.appName}' 설치 확인 창을 열어 주세요.")
            }.onFailure { err ->
                _toastMessages.tryEmit(err.message ?: "직장 공간 APK 설치 요청 실패")
            }
        }
    }

    fun removeManagedWorkProfile() {
        val removed = container.workProfileManager.removeManagedWorkProfile()
        if (removed) {
            _toastMessages.tryEmit("MultiClone 직장 공간 삭제를 요청했습니다.")
            refreshWorkProfile()
        } else {
            _toastMessages.tryEmit("직장 공간 내부의 MultiClone에서만 삭제할 수 있습니다.")
        }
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
                container.apkClonerEngine.clearAllWorkCache() +
                    container.appUpdateManager.clearDownloadedUpdates()
            }
            val mb = bytes / (1024.0 * 1024.0)
            _toastMessages.tryEmit("임시 캐시 %.2f MB를 정리했습니다.".format(mb))
        }
    }

    fun setAdBlockEnabled(enabled: Boolean) {
        container.adBlockManager.setEnabled(enabled)
        _toastMessages.tryEmit(
            if (enabled) "웹 컨테이너 광고 차단을 켰습니다." else "웹 컨테이너 광고 차단을 껐습니다."
        )
    }

    fun updateAdBlockFilters() {
        viewModelScope.launch {
            val result = container.adBlockManager.updateRemoteFilters()
            _toastMessages.tryEmit(result.message)
        }
    }

    fun removeAdBlockAllowlistedHost(host: String) {
        container.adBlockManager.removeAllowlistedHost(host)
        _toastMessages.tryEmit("'$host' 사이트 예외를 해제했습니다.")
    }

    fun setNetworkPrivacyEnabled(enabled: Boolean) {
        container.networkPrivacyController.updateAndApply({ it.copy(enabled = enabled) })
        val state = container.networkPrivacyController.uiState.value
        val msg = state.lastError ?: if (enabled) {
            "네트워크 프라이버시 모드를 켰습니다."
        } else {
            "네트워크 프라이버시 모드를 껐습니다. (직접 연결)"
        }
        _toastMessages.tryEmit(msg)
    }

    fun saveNetworkPrivacyConfig(
        updatedConfig: NetworkPrivacyConfig,
        newRemotePassword: String? = null,
        clearRemotePassword: Boolean = false
    ) {
        container.networkPrivacyController.updateAndApply(
            transform = { updatedConfig },
            newRemotePassword = newRemotePassword,
            clearRemotePassword = clearRemotePassword
        )
        val err = container.networkPrivacyController.uiState.value.lastError
        _toastMessages.tryEmit(err ?: "네트워크 프라이버시 설정을 저장했습니다.")
    }

    fun clearNetworkPrivacyDebugLogs() {
        container.networkPrivacyController.clearDebugLogs()
        _toastMessages.tryEmit("네트워크 디버그 로그를 비웠습니다.")
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MultiCloneViewModel(container) as T
        }
    }
}
