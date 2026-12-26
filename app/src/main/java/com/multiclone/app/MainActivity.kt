package com.multiclone.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.multiclone.app.engine.apk.InstallEvent
import com.multiclone.app.engine.apk.InstallEventBus
import com.multiclone.app.domain.model.UpdateStatus
import com.multiclone.app.domain.model.UpdateUiState
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.engine.security.BiometricAuthHelper
import com.multiclone.app.engine.security.PrivacyConfigStore
import com.multiclone.app.engine.workprofile.WorkProfileAdminReceiver
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.BiometricLockGateScreen
import com.multiclone.app.ui.components.BottomEdgeFadeScrim
import com.multiclone.app.ui.components.FrostedGlassCanvas
import com.multiclone.app.ui.components.TopEdgeFadeScrim
import com.multiclone.app.ui.components.TossPrimaryButton
import com.multiclone.app.ui.components.TossSecondaryButton
import com.multiclone.app.ui.components.frostedGlass
import com.multiclone.app.ui.components.glassDropShadow
import com.multiclone.app.ui.screens.appclone.AppCloneScreen
import com.multiclone.app.ui.screens.home.HomeScreen
import com.multiclone.app.ui.screens.settings.SettingsScreen
import com.multiclone.app.ui.screens.webcontainer.WebContainerScreen
import com.multiclone.app.ui.screens.webcontainer.WebProfileActivity
import com.multiclone.app.ui.theme.AppTheme
import com.multiclone.app.ui.theme.MultiCloneTheme
import com.multiclone.app.ui.viewmodel.MultiCloneViewModel

enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("홈", Icons.Rounded.Home),
    APP_CLONE("앱 복제", Icons.Rounded.Apps),
    WEB_CONTAINER("웹", Icons.Rounded.Language),
    SETTINGS("설정", Icons.Rounded.Settings)
}

class MainActivity : FragmentActivity() {

    private val viewModel: MultiCloneViewModel by viewModels {
        MultiCloneViewModel.Factory((application as MultiCloneApplication).container)
    }

    private val workProfileProvisionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshWorkProfile()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openWorkTab = intent.getBooleanExtra(WorkProfileAdminReceiver.EXTRA_OPEN_WORK_TAB, false) ||
            (application as MultiCloneApplication).container.workProfileManager.isProfileOwnerNow()

        setContent {
            MultiCloneTheme {
                val privacyPrefs by viewModel.privacyPreferences.collectAsStateWithLifecycle()
                val isAppUnlocked by viewModel.isAppUnlocked.collectAsStateWithLifecycle()
                var lockErrorMessage by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(privacyPrefs.secureWindowEnabled) {
                    PrivacyConfigStore.applyWindowSecurity(window, privacyPrefs.secureWindowEnabled)
                }

                val requiresLock = privacyPrefs.biometricLockEnabled && !isAppUnlocked

                val triggerUnlock: () -> Unit = {
                    lockErrorMessage = null
                    if (!BiometricAuthHelper.canAuthenticate(this)) {
                        viewModel.markAppUnlocked()
                    } else {
                        BiometricAuthHelper.authenticate(
                            activity = this,
                            title = "MultiClone 잠금 해제",
                            subtitle = "지문 또는 기기 잠금으로 본인 확인해 주세요.",
                            onSuccess = {
                                lockErrorMessage = null
                                viewModel.markAppUnlocked()
                            },
                            onError = { err ->
                                lockErrorMessage = err
                            }
                        )
                    }
                }

                LaunchedEffect(requiresLock) {
                    if (requiresLock) {
                        triggerUnlock()
                    }
                }

                if (requiresLock) {
                    BiometricLockGateScreen(
                        errorMessage = lockErrorMessage,
                        onRequestAuthenticate = triggerUnlock
                    )
                } else {
                    MultiCloneRoot(
                        viewModel = viewModel,
                        openWorkTabInitially = openWorkTab,
                        onLaunchInstalledPackage = { packageName -> launchInstalledApp(packageName) },
                        onUninstallPackage = { packageName -> requestUninstallApp(packageName) },
                        onOpenWebProfile = { profile -> openWebProfile(profile) },
                        onOpenInstallPermissionSettings = {
                            startActivity(viewModel.buildInstallPermissionIntent())
                        },
                        onToggleBiometricLock = { desiredEnabled ->
                            handleToggleBiometricLock(desiredEnabled)
                        },
                        onToggleHiddenVault = {
                            handleToggleHiddenVault()
                        },
                        onSetWebProfileHidden = { profile, hidden ->
                            handleSetWebProfileHidden(profile, hidden)
                        },
                        onCreateWebProfile = { displayName, url, presetId, useDesktopMode, accentColorHex, isHidden ->
                            handleCreateWebProfile(
                                displayName = displayName,
                                url = url,
                                presetId = presetId,
                                useDesktopMode = useDesktopMode,
                                accentColorHex = accentColorHex,
                                isHidden = isHidden
                            )
                        },
                        onProvisionWorkProfile = {
                            runCatching {
                                workProfileProvisionLauncher.launch(viewModel.buildProvisionWorkProfileIntent())
                            }.onFailure { err ->
                                Toast.makeText(
                                    this,
                                    "직장 공간 생성 화면을 열 수 없습니다: ${err.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        onOpenWorkProfileSettings = {
                            runCatching { startActivity(viewModel.buildWorkProfileSettingsIntent()) }
                                .onFailure {
                                    Toast.makeText(this, "설정 화면을 열 수 없습니다.", Toast.LENGTH_SHORT).show()
                                }
                        },
                        onStartConfirmInstall = { request ->
                            runCatching { startActivity(request.confirmIntent) }
                                .onFailure {
                                    InstallEventBus.emit(
                                        InstallEvent.Failed(
                                            sessionId = request.sessionId,
                                            targetPackageName = request.targetPackageName,
                                            statusCode = android.content.pm.PackageInstaller.STATUS_FAILURE,
                                            message = "설치 확인 화면을 열 수 없어요. 기기의 설치 관리자 상태를 확인해 주세요."
                                        )
                                    )
                                }
                        },
                        onShowToast = { msg ->
                            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    private fun handleToggleBiometricLock(desiredEnabled: Boolean) {
        if (!BiometricAuthHelper.canAuthenticate(this)) {
            if (!desiredEnabled) {
                viewModel.setBiometricLockEnabled(false)
            } else {
                Toast.makeText(
                    this,
                    "기기에 지문 또는 화면 잠금이 등록되어 있어야 켤 수 있습니다.",
                    Toast.LENGTH_LONG
                ).show()
            }
            return
        }
        BiometricAuthHelper.authenticate(
            activity = this,
            title = if (desiredEnabled) "지문 잠금 켜기" else "지문 잠금 끄기",
            subtitle = "설정을 변경하려면 본인 확인이 필요해요.",
            onSuccess = {
                viewModel.setBiometricLockEnabled(desiredEnabled)
            },
            onError = { err ->
                Toast.makeText(this, "인증이 취소되었습니다: $err", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun handleToggleHiddenVault() {
        if (viewModel.isHiddenVaultUnlocked.value) {
            viewModel.lockHiddenVault()
            return
        }
        if (!BiometricAuthHelper.canAuthenticate(this)) {
            Toast.makeText(
                this,
                "숨김 공간을 사용하려면 기기에 지문 또는 화면 잠금을 먼저 설정해 주세요.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        BiometricAuthHelper.authenticate(
            activity = this,
            title = "숨김 공간 열기",
            subtitle = "지문 또는 기기 잠금으로 본인 확인 후 열 수 있어요.",
            onSuccess = {
                viewModel.unlockHiddenVault()
            },
            onError = { err ->
                Toast.makeText(this, "인증이 취소되었습니다: $err", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun handleSetWebProfileHidden(profile: WebProfile, hidden: Boolean) {
        if (hidden && !BiometricAuthHelper.canAuthenticate(this)) {
            Toast.makeText(
                this,
                "숨김 기능을 사용하려면 기기에 지문 또는 화면 잠금을 먼저 설정해 주세요.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        viewModel.setWebProfileHidden(profile, hidden)
    }

    private fun handleCreateWebProfile(
        displayName: String,
        url: String,
        presetId: String?,
        useDesktopMode: Boolean,
        accentColorHex: Long,
        isHidden: Boolean
    ) {
        if (isHidden && !BiometricAuthHelper.canAuthenticate(this)) {
            Toast.makeText(
                this,
                "숨겨진 프로필을 만들려면 기기에 지문 또는 화면 잠금을 먼저 설정해 주세요.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        viewModel.createWebProfile(
            displayName = displayName,
            url = url,
            presetId = presetId,
            useDesktopMode = useDesktopMode,
            accentColorHex = accentColorHex,
            isHidden = isHidden
        )
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSettings()
        viewModel.refreshClonedAppStatuses()
        viewModel.refreshWorkProfile()
    }

    private fun launchInstalledApp(packageName: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        } else {
            Toast.makeText(
                this,
                "설치되어 있지 않거나 실행 가능한 런처 액티비티가 없습니다.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun requestUninstallApp(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun openWebProfile(profile: WebProfile) {
        startActivity(WebProfileActivity.createLaunchIntent(this, profile))
    }
}

@Composable
private fun MultiCloneRoot(
    viewModel: MultiCloneViewModel,
    openWorkTabInitially: Boolean,
    onLaunchInstalledPackage: (String) -> Unit,
    onUninstallPackage: (String) -> Unit,
    onOpenWebProfile: (WebProfile) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleHiddenVault: () -> Unit,
    onSetWebProfileHidden: (WebProfile, Boolean) -> Unit,
    onCreateWebProfile: (String, String, String?, Boolean, Long, Boolean) -> Unit,
    onProvisionWorkProfile: () -> Unit,
    onOpenWorkProfileSettings: () -> Unit,
    onStartConfirmInstall: (InstallEvent.ConfirmationRequired) -> Unit,
    onShowToast: (String) -> Unit
) {
    var selectedTab by rememberSaveable {
        mutableStateOf(if (openWorkTabInitially) MainTab.APP_CLONE else MainTab.HOME)
    }

    val clonedApps by viewModel.clonedApps.collectAsStateWithLifecycle()
    val webProfiles by viewModel.webProfiles.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
    val includeSystemApps by viewModel.includeSystemApps.collectAsStateWithLifecycle()
    val selectedDraft by viewModel.selectedDraft.collectAsStateWithLifecycle()
    val cloneProgress by viewModel.cloneProgress.collectAsStateWithLifecycle()
    val renameDraft by viewModel.renameDraft.collectAsStateWithLifecycle()
    val renameProgress by viewModel.renameProgress.collectAsStateWithLifecycle()
    val clonedAppStatuses by viewModel.clonedAppStatuses.collectAsStateWithLifecycle()
    val syncDraft by viewModel.syncDraft.collectAsStateWithLifecycle()
    val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val workProfileState by viewModel.workProfileState.collectAsStateWithLifecycle()
    val privacyPreferences by viewModel.privacyPreferences.collectAsStateWithLifecycle()
    val isHiddenVaultUnlocked by viewModel.isHiddenVaultUnlocked.collectAsStateWithLifecycle()
    val adBlockState by viewModel.adBlockState.collectAsStateWithLifecycle()
    val networkPrivacyState by viewModel.networkPrivacyState.collectAsStateWithLifecycle()

    val visibleWebProfiles = remember(webProfiles) { webProfiles.filterNot { it.isHidden } }
    val hiddenWebProfiles = remember(webProfiles) { webProfiles.filter { it.isHidden } }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { onShowToast(it) }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.installConfirmations.collect { onStartConfirmInstall(it) }
        }
    }

    FrostedGlassCanvas {
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(
                targetState = selectedTab,
                animationSpec = tween(180),
                label = "tabCrossfade"
            ) { tab ->
                when (tab) {
                    MainTab.HOME -> HomeScreen(
                        modifier = Modifier.fillMaxSize(),
                        clonedApps = clonedApps,
                        clonedAppStatuses = clonedAppStatuses,
                        webProfiles = visibleWebProfiles,
                        isMultiProfileSupported = settingsState.isMultiProfileSupported,
                        canInstallPackages = settingsState.canInstallPackages,
                        renameDraft = renameDraft,
                        renameProgress = renameProgress,
                        syncDraft = syncDraft,
                        syncProgress = syncProgress,
                        isCloneInstalled = viewModel::isCloneInstalled,
                        onLaunchClonedApp = onLaunchInstalledPackage,
                        onOpenSyncClonedApp = viewModel::openSyncClonedApp,
                        onConfirmSyncClonedApp = viewModel::startSyncClonedApp,
                        onDismissSyncDraft = viewModel::dismissSyncDraft,
                        onOpenRenameClonedApp = viewModel::openRenameClonedApp,
                        onUpdateRenameName = viewModel::updateRenameDraftName,
                        onConfirmRenameClonedApp = viewModel::startRenameClonedApp,
                        onDismissRenameDraft = viewModel::dismissRenameDraft,
                        onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                        onUninstallClonedApp = onUninstallPackage,
                        onRemoveClonedRecord = viewModel::deleteClonedRecord,
                        onOpenWebProfile = onOpenWebProfile,
                        onUpdateWebProfile = viewModel::updateWebProfile,
                        onHideWebProfile = { profile -> onSetWebProfileHidden(profile, true) },
                        onPinWebShortcut = viewModel::requestPinWebShortcut,
                        onDeleteWebProfile = viewModel::deleteWebProfile,
                        onNavigateToAppClone = { selectedTab = MainTab.APP_CLONE },
                        onNavigateToWebContainer = { selectedTab = MainTab.WEB_CONTAINER }
                    )

                    MainTab.APP_CLONE -> AppCloneScreen(
                        modifier = Modifier.fillMaxSize(),
                        apps = installedApps,
                        isLoading = isLoadingApps,
                        includeSystemApps = includeSystemApps,
                        canInstallPackages = settingsState.canInstallPackages,
                        draft = selectedDraft,
                        cloneProgress = cloneProgress,
                        workProfileState = workProfileState,
                        initialSubTabIndex = if (openWorkTabInitially) 1 else 0,
                        onRefresh = { viewModel.loadInstalledApps(includeSystemApps) },
                        onRefreshWorkProfile = viewModel::refreshWorkProfile,
                        onToggleSystemApps = { viewModel.loadInstalledApps(it) },
                        onSelectApp = viewModel::selectAppForClone,
                        onUpdateTargetName = viewModel::updateDraftAppName,
                        onUpdateTargetPackage = viewModel::updateDraftPackageName,
                        onStartClone = viewModel::startClone,
                        onDismissDraft = viewModel::dismissCloneDraft,
                        onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                        onProvisionWorkProfile = onProvisionWorkProfile,
                        onOpenWorkProfileSettings = onOpenWorkProfileSettings,
                        onOpenMultiCloneInWorkProfile = viewModel::openMultiCloneInWorkProfile,
                        onOpenWorkPlayStore = viewModel::openWorkPlayStore,
                        onLaunchWorkApp = viewModel::launchWorkApp,
                        onInstallOriginalApkIntoWork = viewModel::installOriginalApkIntoWorkProfile,
                        onRemoveWorkProfile = viewModel::removeManagedWorkProfile
                    )

                    MainTab.WEB_CONTAINER -> WebContainerScreen(
                        modifier = Modifier.fillMaxSize(),
                        profiles = visibleWebProfiles,
                        hiddenProfiles = hiddenWebProfiles,
                        isHiddenVaultUnlocked = isHiddenVaultUnlocked,
                        isMultiProfileSupported = settingsState.isMultiProfileSupported,
                        onToggleHiddenVault = onToggleHiddenVault,
                        onCreateProfile = onCreateWebProfile,
                        onUpdateProfile = viewModel::updateWebProfile,
                        onToggleProfileHidden = onSetWebProfileHidden,
                        onOpenProfile = onOpenWebProfile,
                        onPinShortcut = viewModel::requestPinWebShortcut,
                        onDeleteProfile = viewModel::deleteWebProfile
                    )

                    MainTab.SETTINGS -> SettingsScreen(
                        modifier = Modifier.fillMaxSize(),
                        settingsState = settingsState,
                        updateState = updateState,
                        privacyPreferences = privacyPreferences,
                        adBlockState = adBlockState,
                        networkPrivacyState = networkPrivacyState,
                        onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                        onCheckForUpdates = { viewModel.checkForUpdates(silentIfUpToDateOrError = false) },
                        onOpenUpdateDialog = viewModel::openUpdateDialog,
                        onSaveRepoSlug = viewModel::saveUpdateRepoSlug,
                        onSaveGitHubToken = viewModel::saveGitHubToken,
                        onClearGitHubToken = viewModel::clearGitHubToken,
                        onToggleAutoCheck = viewModel::setAutoCheckOnStartup,
                        onToggleSecureWindow = viewModel::setSecureWindowEnabled,
                        onToggleBiometricLock = onToggleBiometricLock,
                        onToggleBlockThirdPartyCookies = viewModel::setBlockThirdPartyCookies,
                        onToggleBlockExternalWebDownloads = viewModel::setBlockExternalWebDownloads,
                        onToggleAdBlock = viewModel::setAdBlockEnabled,
                        onUpdateAdBlockFilters = viewModel::updateAdBlockFilters,
                        onRemoveAdBlockAllowlistHost = viewModel::removeAdBlockAllowlistedHost,
                        onToggleNetworkPrivacy = viewModel::setNetworkPrivacyEnabled,
                        onSaveNetworkPrivacyConfig = viewModel::saveNetworkPrivacyConfig,
                        onClearNetworkPrivacyLogs = viewModel::clearNetworkPrivacyDebugLogs,
                        onRegenerateSigningKey = viewModel::regenerateSigningKey,
                        onClearWorkCache = viewModel::clearWorkCache,
                        onRefresh = viewModel::refreshSettings
                    )
                }
            }

            // 상단·하단 비선형 멀티스톱 엣지 페이드 스크림 (Scroll-Under 시 콘텐츠를 부드럽게 녹여냄)
            TopEdgeFadeScrim(modifier = Modifier.align(Alignment.TopCenter))
            BottomEdgeFadeScrim(modifier = Modifier.align(Alignment.BottomCenter))

            // 슬라이딩 스프링 프로스트 글래스 플로팅 독
            AppleTossBottomBar(
                modifier = Modifier.align(Alignment.BottomCenter),
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it }
            )
        }
    }

    if (updateState.showUpdateDialog && updateState.latestRelease != null) {
        AppUpdateBottomSheet(
            updateState = updateState,
            canInstallPackages = settingsState.canInstallPackages,
            onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
            onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
            onDismiss = viewModel::dismissUpdateDialog
        )
    }
}

/**
 * 스프링 슬라이딩 활성 필을 갖춘 미니멀 프로스트 클리어 플로팅 알약 글래스 독
 */
@Composable
private fun AppleTossBottomBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val activePillBg = if (AppTheme.colors.isDark) {
        Color(0x2BFFFFFF)
    } else {
        Color(0xD9FFFFFF)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .glassDropShadow(
                    shape = CircleShape,
                    blurRadius = 22.dp,
                    offsetY = 8.dp
                )
                .frostedGlass(
                    shape = CircleShape,
                    containerColor = AppTheme.colors.glassSurfaceElevated,
                    borderWidth = 0.75.dp
                )
                .padding(5.dp)
        ) {
            val tabCount = MainTab.entries.size
            val tabWidth = maxWidth / tabCount
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedTab.ordinal,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = 440f
                ),
                label = "dockPillOffset"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .frostedGlass(
                        shape = CircleShape,
                        containerColor = activePillBg,
                        borderWidth = 0.6.dp
                    )
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) {
                            AppTheme.colors.textPrimary
                        } else {
                            AppTheme.colors.textSecondary.copy(alpha = 0.78f)
                        },
                        animationSpec = tween(180),
                        label = "tabColor"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectTab(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            letterSpacing = (-0.1).sp,
                            color = contentColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppUpdateBottomSheet(
    updateState: UpdateUiState,
    canInstallPackages: Boolean,
    onDownloadAndInstall: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val release = updateState.latestRelease ?: return
    val isDownloading = updateState.status == UpdateStatus.DOWNLOADING
    val isInstalling = updateState.status == UpdateStatus.INSTALLING
    val apkAsset = release.apkAsset

    ModalBottomSheet(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppTheme.colors.glassSheet,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { AppleSheetHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "새로운 버전이 있어요",
                style = MaterialTheme.typography.headlineMedium,
                color = AppTheme.colors.textPrimary
            )
            Text(
                text = "현재 v${updateState.currentVersionName} → 최신 v${release.versionName}",
                style = MaterialTheme.typography.titleMedium,
                color = AppTheme.colors.accent
            )

            if (apkAsset != null) {
                val sizeMb = apkAsset.sizeBytes / (1024.0 * 1024.0)
                Text(
                    text = "${apkAsset.name} · %.1f MB".format(sizeMb),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
            } else {
                Text(
                    text = "이 릴리스에 첨부된 APK 파일이 없어요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.danger
                )
            }

            if (release.body.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppTheme.colors.inputBackground)
                        .padding(14.dp)
                ) {
                    Text(
                        text = release.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textPrimary
                    )
                }
            }

            if (isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = updateState.statusMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = AppTheme.colors.accent
                    )
                    LinearProgressIndicator(
                        progress = { updateState.downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = AppTheme.colors.accent,
                        trackColor = AppTheme.colors.inputBackground,
                        strokeCap = StrokeCap.Round
                    )
                }
            }

            if (isInstalling) {
                Text(
                    text = updateState.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.success
                )
            }

            if (!updateState.errorMessage.isNullOrBlank()) {
                Text(
                    text = updateState.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.danger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppTheme.colors.dangerTint)
                        .padding(12.dp)
                )
            }

            if (!canInstallPackages) {
                TossPrimaryButton(
                    text = "설치 권한 허용하러 가기",
                    onClick = onOpenInstallPermissionSettings
                )
            } else {
                TossPrimaryButton(
                    text = if (isDownloading) "다운로드 중..." else "지금 업데이트",
                    enabled = !isDownloading && !isInstalling && apkAsset != null,
                    onClick = onDownloadAndInstall
                )
            }

            if (!isDownloading) {
                TossSecondaryButton(
                    text = "나중에 하기",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
