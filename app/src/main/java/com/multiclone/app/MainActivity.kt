package com.multiclone.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.multiclone.app.domain.model.UpdateStatus
import com.multiclone.app.domain.model.UpdateUiState
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.ui.screens.appclone.AppCloneScreen
import com.multiclone.app.ui.screens.home.HomeScreen
import com.multiclone.app.ui.screens.settings.SettingsScreen
import com.multiclone.app.ui.screens.webcontainer.WebContainerScreen
import com.multiclone.app.ui.screens.webcontainer.WebProfileActivity
import com.multiclone.app.ui.theme.MultiCloneTheme
import com.multiclone.app.ui.viewmodel.MultiCloneViewModel

enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("홈", Icons.Default.Home),
    APP_CLONE("앱 복제", Icons.Default.Apps),
    WEB_CONTAINER("웹 컨테이너", Icons.Default.Language),
    SETTINGS("설정", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MultiCloneViewModel by viewModels {
        MultiCloneViewModel.Factory((application as MultiCloneApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MultiCloneTheme {
                MultiCloneRoot(
                    viewModel = viewModel,
                    onLaunchInstalledPackage = { packageName -> launchInstalledApp(packageName) },
                    onUninstallPackage = { packageName -> requestUninstallApp(packageName) },
                    onOpenWebProfile = { profile -> openWebProfile(profile) },
                    onOpenInstallPermissionSettings = {
                        startActivity(viewModel.buildInstallPermissionIntent())
                    },
                    onStartConfirmInstall = { confirmIntent ->
                        runCatching { startActivity(confirmIntent) }
                            .onFailure {
                                Toast.makeText(
                                    this,
                                    "설치 확인 화면 실행 실패: ${it.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    },
                    onShowToast = { msg ->
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSettings()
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
    onLaunchInstalledPackage: (String) -> Unit,
    onUninstallPackage: (String) -> Unit,
    onOpenWebProfile: (WebProfile) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onStartConfirmInstall: (Intent) -> Unit,
    onShowToast: (String) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }

    val clonedApps by viewModel.clonedApps.collectAsStateWithLifecycle()
    val webProfiles by viewModel.webProfiles.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
    val includeSystemApps by viewModel.includeSystemApps.collectAsStateWithLifecycle()
    val selectedDraft by viewModel.selectedDraft.collectAsStateWithLifecycle()
    val cloneProgress by viewModel.cloneProgress.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { onShowToast(it) }
    }

    LaunchedEffect(Unit) {
        viewModel.installConfirmIntents.collect { onStartConfirmInstall(it) }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            MainTab.HOME -> HomeScreen(
                modifier = Modifier.padding(innerPadding),
                clonedApps = clonedApps,
                webProfiles = webProfiles,
                isMultiProfileSupported = settingsState.isMultiProfileSupported,
                isCloneInstalled = viewModel::isCloneInstalled,
                onLaunchClonedApp = onLaunchInstalledPackage,
                onUninstallClonedApp = onUninstallPackage,
                onRemoveClonedRecord = viewModel::deleteClonedRecord,
                onOpenWebProfile = onOpenWebProfile,
                onPinWebShortcut = viewModel::requestPinWebShortcut,
                onDeleteWebProfile = viewModel::deleteWebProfile,
                onNavigateToAppClone = { selectedTab = MainTab.APP_CLONE },
                onNavigateToWebContainer = { selectedTab = MainTab.WEB_CONTAINER }
            )

            MainTab.APP_CLONE -> AppCloneScreen(
                modifier = Modifier.padding(innerPadding),
                apps = installedApps,
                isLoading = isLoadingApps,
                includeSystemApps = includeSystemApps,
                canInstallPackages = settingsState.canInstallPackages,
                draft = selectedDraft,
                cloneProgress = cloneProgress,
                onRefresh = { viewModel.loadInstalledApps(includeSystemApps) },
                onToggleSystemApps = { viewModel.loadInstalledApps(it) },
                onSelectApp = viewModel::selectAppForClone,
                onUpdateTargetName = viewModel::updateDraftAppName,
                onUpdateTargetPackage = viewModel::updateDraftPackageName,
                onStartClone = viewModel::startClone,
                onDismissDraft = viewModel::dismissCloneDraft,
                onOpenInstallPermissionSettings = onOpenInstallPermissionSettings
            )

            MainTab.WEB_CONTAINER -> WebContainerScreen(
                modifier = Modifier.padding(innerPadding),
                profiles = webProfiles,
                isMultiProfileSupported = settingsState.isMultiProfileSupported,
                onCreateProfile = viewModel::createWebProfile,
                onOpenProfile = onOpenWebProfile,
                onPinShortcut = viewModel::requestPinWebShortcut,
                onDeleteProfile = viewModel::deleteWebProfile
            )

            MainTab.SETTINGS -> SettingsScreen(
                modifier = Modifier.padding(innerPadding),
                settingsState = settingsState,
                updateState = updateState,
                onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                onCheckForUpdates = { viewModel.checkForUpdates(silentIfUpToDateOrError = false) },
                onOpenUpdateDialog = viewModel::openUpdateDialog,
                onSaveRepoSlug = viewModel::saveUpdateRepoSlug,
                onSaveGitHubToken = viewModel::saveGitHubToken,
                onClearGitHubToken = viewModel::clearGitHubToken,
                onToggleAutoCheck = viewModel::setAutoCheckOnStartup,
                onRegenerateSigningKey = viewModel::regenerateSigningKey,
                onClearWorkCache = viewModel::clearWorkCache,
                onRefresh = viewModel::refreshSettings
            )
        }
    }

    if (updateState.showUpdateDialog && updateState.latestRelease != null) {
        AppUpdateDialog(
            updateState = updateState,
            canInstallPackages = settingsState.canInstallPackages,
            onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
            onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
            onDismiss = viewModel::dismissUpdateDialog
        )
    }
}

@Composable
private fun AppUpdateDialog(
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

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        title = {
            Text(
                text = "새 버전 업데이트 (${release.tagName})",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "현재 v${updateState.currentVersionName} → 최신 v${release.versionName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                if (apkAsset != null) {
                    val sizeMb = apkAsset.sizeBytes / (1024.0 * 1024.0)
                    Text(
                        text = "APK 파일: ${apkAsset.name} (%.1f MB)".format(sizeMb),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "이 릴리스에 첨부된 APK 파일이 없습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (release.body.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = release.body,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (isDownloading) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(updateState.statusMessage, style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(
                        progress = { updateState.downloadProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isInstalling) {
                    Text(
                        text = updateState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                if (!updateState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = updateState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            if (!canInstallPackages) {
                Button(onClick = onOpenInstallPermissionSettings) {
                    Text("설치 권한 허용")
                }
            } else {
                Button(
                    onClick = onDownloadAndInstall,
                    enabled = !isDownloading && !isInstalling && apkAsset != null
                ) {
                    Text(if (isDownloading) "다운로드 중..." else "지금 업데이트")
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(onClick = onDismiss) {
                    Text("나중에")
                }
            }
        }
    )
}
