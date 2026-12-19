package com.multiclone.app.ui.screens.appclone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import com.multiclone.app.domain.model.CompatibilityLevel
import com.multiclone.app.domain.model.CompatibilityReport
import com.multiclone.app.domain.model.InstalledAppInfo
import com.multiclone.app.domain.model.WorkProfileAppInfo
import com.multiclone.app.domain.model.WorkProfileUiState
import com.multiclone.app.engine.virtual.VirtualAppInspection
import com.multiclone.app.domain.model.VirtualSpace
import com.multiclone.app.data.local.ClonedAppEntity
import com.multiclone.app.data.local.SpaceGroup
import com.multiclone.app.ui.components.AppleChevron
import com.multiclone.app.ui.components.AppleLargeHeader
import com.multiclone.app.ui.components.AppleSearchBar
import com.multiclone.app.ui.components.AppleSegmentedControl
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.InstalledAppIcon
import com.multiclone.app.ui.components.TossHairlineDivider
import com.multiclone.app.ui.components.TossPrimaryButton
import com.multiclone.app.ui.components.TossSecondaryButton
import com.multiclone.app.ui.components.TossTextField
import com.multiclone.app.ui.theme.AppTheme
import com.multiclone.app.ui.viewmodel.SelectedCloneDraft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppCloneScreen(
    modifier: Modifier = Modifier,
    apps: List<InstalledAppInfo>,
    isLoading: Boolean,
    includeSystemApps: Boolean,
    canInstallPackages: Boolean,
    draft: SelectedCloneDraft?,
    cloneProgress: CloneProgress,
    workProfileState: WorkProfileUiState,
    initialSubTabIndex: Int = 0,
    onRefresh: () -> Unit,
    onRefreshWorkProfile: () -> Unit,
    onToggleSystemApps: (Boolean) -> Unit,
    onSelectApp: (InstalledAppInfo, Boolean, SpaceGroup?) -> Unit,
    groups: List<SpaceGroup>,
    clones: List<ClonedAppEntity>,
    onSaveGroup: (SpaceGroup) -> Unit,
    onRemoveGroup: (SpaceGroup) -> Unit,
    onMove: (ClonedAppEntity, Long?) -> Unit,
    onLaunchSpace: (String) -> Unit,
    onPinAfterInstall: (Boolean) -> Unit,
    onInspectVirtualApp: suspend (String) -> VirtualAppInspection,
    onUpdateTargetName: (String) -> Unit,
    onUpdateTargetPackage: (String) -> Unit,
    onStartClone: () -> Unit,
    onDismissDraft: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onProvisionWorkProfile: () -> Unit,
    onOpenWorkProfileSettings: () -> Unit,
    onOpenMultiCloneInWorkProfile: () -> Unit,
    onOpenWorkPlayStore: (String?) -> Unit,
    onLaunchWorkApp: (WorkProfileAppInfo) -> Unit,
    onInstallOriginalApkIntoWork: (InstalledAppInfo) -> Unit,
    onRemoveWorkProfile: () -> Unit
) {
    var selectedSubTab by rememberSaveable(initialSubTabIndex) { mutableStateOf(initialSubTabIndex) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var inspectedPackage by rememberSaveable { mutableStateOf<String?>(null) }
    val virtual = selectedSubTab == 2
    var groupId by rememberSaveable { mutableStateOf<Long?>(null) }
    val group = groups.firstOrNull { it.id == groupId }

    val filteredApps = remember(apps, searchQuery, virtual) {
        val q = searchQuery.trim()
        apps.filter {
            (!virtual || !VirtualSpace.isInstance(it.packageName)) &&
                (it.appName.contains(q, true) || it.packageName.contains(q, true))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        AppleLargeHeader(
            title = when (selectedSubTab) {
                1 -> "직장 공간"
                2 -> "가상 공간"
                else -> "앱 복제"
            },
            subtitle = when (selectedSubTab) {
                1 -> "Android 공식 프로필에서 원본 앱 사용"
                2 -> "독립 공간에서 실행할 원본 앱을 선택하세요"
                else -> "설치된 앱 ${filteredApps.size}개"
            },
            trailing = {
                IconButton(
                    onClick = {
                        if (selectedSubTab == 1) onRefreshWorkProfile() else onRefresh()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "새로고침",
                        tint = AppTheme.colors.textSecondary
                    )
                }
            }
        )

        AppleSegmentedControl(
            options = listOf("APK 복제", "직장 공간", "가상 공간"),
            selectedIndex = selectedSubTab,
            onSelected = { selectedSubTab = it },
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (selectedSubTab == 1) {
            WorkProfileContent(
                state = workProfileState,
                personalApps = apps,
                onProvisionWorkProfile = onProvisionWorkProfile,
                onOpenWorkProfileSettings = onOpenWorkProfileSettings,
                onOpenMultiCloneInWorkProfile = onOpenMultiCloneInWorkProfile,
                onOpenWorkPlayStore = onOpenWorkPlayStore,
                onLaunchWorkApp = onLaunchWorkApp,
                onInstallOriginalApkIntoWork = onInstallOriginalApkIntoWork,
                onRemoveWorkProfile = onRemoveWorkProfile
            )
        } else {
            if (!virtual && !canInstallPackages) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AppTheme.colors.dangerTint)
                        .clickable(onClick = onOpenInstallPermissionSettings)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "앱 설치 권한을 허용해 주세요",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.danger
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "복제한 APK를 기기에 설치하려면 권한이 필요해요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "설정",
                        style = MaterialTheme.typography.labelLarge,
                        color = AppTheme.colors.danger
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (virtual) {
                    SpaceGroupPicker(groups, group, clones, { groupId = it?.id },
                        onSaveGroup, onRemoveGroup, onMove, onLaunchSpace)
                }
                AppleSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "앱 이름이나 패키지명으로 검색"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (includeSystemApps) "전체 앱 표시 중" else "사용자 설치 앱만 표시 중",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textTertiary
                    )
                    Text(
                        text = if (includeSystemApps) "시스템 앱 숨기기" else "시스템 앱 포함",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = AppTheme.colors.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleSystemApps(!includeSystemApps) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = AppTheme.colors.accent,
                        strokeWidth = 3.dp
                    )
                }
            } else if (filteredApps.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (searchQuery.isBlank()) "표시할 앱이 없어요" else "검색 결과가 없어요",
                        color = AppTheme.colors.textSecondary
                    )
                }
            } else {
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = navBottom + 102.dp)
                ) {
                    itemsIndexed(filteredApps, key = { _, app -> app.packageName }) { index, app ->
                        val shape = when {
                            filteredApps.size == 1 -> RoundedCornerShape(24.dp)
                            index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                            index == filteredApps.lastIndex -> RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Surface(
                            color = AppTheme.colors.glassSurface,
                            shape = shape
                        ) {
                            Column {
                                InstalledAppListRow(
                                    app = app,
                                    onClick = {
                                        if (virtual) inspectedPackage = app.packageName else onSelectApp(app, false, null)
                                    }
                                )
                                if (index < filteredApps.lastIndex) {
                                    TossHairlineDivider(startIndent = 76.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedPackage?.let { pkg ->
        VirtualInspectionSheet(
            packageName = pkg,
            inspect = onInspectVirtualApp,
            onDismiss = { inspectedPackage = null },
            onConfigure = { app, useSpace ->
                inspectedPackage = null
                if (!useSpace) selectedSubTab = 0
                onSelectApp(app, useSpace, if (useSpace) group else null)
            }
        )
    }

    if (draft != null) {
        CloneConfigBottomSheet(
            draft = draft,
            onPinAfterInstall = onPinAfterInstall,
            progress = cloneProgress,
            canInstallPackages = canInstallPackages,
            onUpdateTargetName = onUpdateTargetName,
            onUpdateTargetPackage = onUpdateTargetPackage,
            onStartClone = onStartClone,
            onDismiss = onDismissDraft,
            onOpenInstallPermissionSettings = onOpenInstallPermissionSettings
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VirtualInspectionSheet(
    packageName: String,
    inspect: suspend (String) -> VirtualAppInspection,
    onDismiss: () -> Unit,
    onConfigure: (InstalledAppInfo, Boolean) -> Unit
) {
    val inspection by produceState<VirtualAppInspection?>(null, packageName) {
        value = inspect(packageName)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppTheme.colors.glassSheet,
        dragHandle = { AppleSheetHandle() }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (val result = inspection) {
                null -> CircularProgressIndicator(color = AppTheme.colors.accent)
                is VirtualAppInspection.Unavailable ->
                    Text(result.message, color = AppTheme.colors.danger)
                is VirtualAppInspection.Details -> {
                    val app = result.app
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InstalledAppIcon(packageName = packageName, fallbackLabel = app.appName, size = 50.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(app.appName, style = MaterialTheme.typography.titleLarge, color = AppTheme.colors.textPrimary)
                            Text(packageName, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary)
                        }
                    }
                    val parts = result.components
                    Text(
                        text = "APK ${1 + app.splitApkPaths.size}개 · DEX ${result.dexCount}개\n" +
                            "Application  ${parts.application ?: "기본"}\n" +
                            "화면 ${parts.activities}개(별칭 ${parts.aliases}개) · 서비스 ${parts.services}개 · 수신기 ${parts.receivers}개 · 제공자 ${parts.providers}개\n" +
                            "실행 화면  ${result.entryPoint ?: "찾을 수 없음"}\n" +
                            "네이티브 라이브러리  ${result.nativeAbis.joinToString().ifEmpty { "감지되지 않음" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textPrimary
                    )
                    val problem = when {
                        android.os.Build.VERSION.SDK_INT < 30 -> "Android 11 이상에서 사용할 수 있어요."
                        VirtualSpace.isInstance(packageName) -> "공간 대신 원본 앱을 선택해 주세요."
                        result.entryPoint == null || result.dexCount == 0 -> "실행 가능한 시작 화면을 찾지 못했어요."
                        else -> null
                    }
                    val warnings = result.warnings
                    Text(
                        text = when {
                            problem != null -> "실행 제한"
                            warnings.isNotEmpty() -> "호환성 주의"
                            else -> "실행 시도 가능 · 동작 미검증"
                        },
                        color = if (problem != null || warnings.isNotEmpty()) AppTheme.colors.danger else AppTheme.colors.accent,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        problem ?: "실험 기능 · 공간마다 별도 실행 앱을 설치합니다. 원본은 그대로 두세요. 여러 화면 이동, 로그인, 알림 등은 작동하지 않을 수 있어요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary
                    )
                    warnings.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.danger) }
                    if (result.gemini) {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        TossSecondaryButton(text = "브라우저에서 Gemini 열기", onClick = {
                            val link = android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://gemini.google.com/app")).apply {
                                selector = android.content.Intent(android.content.Intent.ACTION_MAIN)
                                    .addCategory(android.content.Intent.CATEGORY_APP_BROWSER)
                            }
                            runCatching { context.startActivity(link) }.onFailure {
                                android.widget.Toast.makeText(context, "브라우저를 열 수 없어요.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }, modifier = Modifier.fillMaxWidth())
                    }
                    if (problem == null) {
                        TossPrimaryButton(text = "가상 공간 만들기", onClick = { onConfigure(app, true) })
                    }
                    TossSecondaryButton(text = "APK 복제 설정 열기", onClick = { onConfigure(app, false) },
                        modifier = Modifier.fillMaxWidth())
                }
            }
            TossSecondaryButton(text = "다른 앱 고르기", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun InstalledAppListRow(
    app: InstalledAppInfo,
    onClick: () -> Unit
) {
    val sizeMb = app.totalApkSizeBytes / (1024.0 * 1024.0)
    val apkTypeLabel = if (app.isSplitApk) "Split ${app.splitApkPaths.size + 1}개" else "단일 APK"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InstalledAppIcon(
            packageName = app.packageName,
            fallbackLabel = app.appName,
            size = 44.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.titleMedium,
                color = AppTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "v${app.versionName} · %.1f MB · %s".format(sizeMb, apkTypeLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        AppleChevron()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CloneConfigBottomSheet(
    draft: SelectedCloneDraft,
    onPinAfterInstall: (Boolean) -> Unit,
    progress: CloneProgress,
    canInstallPackages: Boolean,
    onUpdateTargetName: (String) -> Unit,
    onUpdateTargetPackage: (String) -> Unit,
    onStartClone: () -> Unit,
    onDismiss: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit
) {
    val isRunning = progress.stage in setOf(
        CloneStage.EXTRACTING,
        CloneStage.PATCHING_MANIFEST,
        CloneStage.REPACKAGING,
        CloneStage.SIGNING,
        CloneStage.INSTALLING
    )

    ModalBottomSheet(
        onDismissRequest = { if (!isRunning) onDismiss() },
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 대상 앱 헤더
            Row(verticalAlignment = Alignment.CenterVertically) {
                InstalledAppIcon(
                    packageName = draft.sourceApp.packageName,
                    fallbackLabel = draft.sourceApp.appName,
                    size = 50.dp
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = draft.sourceApp.appName,
                        style = MaterialTheme.typography.titleLarge,
                        color = AppTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = draft.sourceApp.packageName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 사전 호환성 진단
            if (draft.isAnalyzing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppTheme.colors.inputBackground)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = AppTheme.colors.accent
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "APK 구조와 호환성을 분석하고 있어요",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary
                    )
                }
            } else {
                draft.compatibilityReport?.let { report ->
                    CompatibilitySummaryBlock(report = report)
                }
            }

            // 입력 필드
            TossTextField(
                label = if (draft.virtual) "가상 공간 이름" else "복제 앱 이름",
                value = draft.targetAppName,
                onValueChange = onUpdateTargetName,
                enabled = !isRunning,
                helperText = if (draft.virtual) "원본과 별도 저장소를 사용해요. 원본 앱이 설치되어 있어야 합니다."
                    else "기본값은 원본 앱 이름 그대로이며 원하면 바꿀 수 있어요."
            )

            if (draft.virtual && progress.stage == CloneStage.IDLE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = draft.pinAfterInstall, onCheckedChange = onPinAfterInstall)
                    Text("설치 후 홈 바로가기 요청", color = AppTheme.colors.textPrimary)
                }
            }
            if (!draft.virtual) TossTextField(
                label = "복제 패키지명",
                value = draft.targetPackageName,
                onValueChange = onUpdateTargetPackage,
                enabled = !isRunning,
                helperText = "원본과 충돌하지 않도록 고유한 패키지명으로 설치돼요."
            )

            // 진행률 표시
            if (progress.stage != CloneStage.IDLE) {
                val (bg, titleColor) = when (progress.stage) {
                    CloneStage.FAILED -> AppTheme.colors.dangerTint to AppTheme.colors.danger
                    CloneStage.COMPLETED -> AppTheme.colors.successTint to AppTheme.colors.success
                    else -> AppTheme.colors.accentTint to AppTheme.colors.accent
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(bg)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = progress.stage.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor
                    )
                    if (progress.message.isNotBlank()) {
                        Text(
                            text = progress.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textPrimary
                        )
                    }
                    if (isRunning) {
                        Spacer(modifier = Modifier.height(2.dp))
                        LinearProgressIndicator(
                            progress = { progress.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = AppTheme.colors.accent,
                            trackColor = AppTheme.colors.surface.copy(alpha = 0.6f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                    if (!progress.errorDetail.isNullOrBlank()) {
                        Text(
                            text = progress.errorDetail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.danger
                        )
                    }
                }
            }

            // 하단 액션 버튼
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!canInstallPackages) {
                    TossPrimaryButton(
                        text = "앱 설치 권한 허용하러 가기",
                        onClick = onOpenInstallPermissionSettings
                    )
                } else if (progress.stage == CloneStage.COMPLETED) {
                    TossPrimaryButton(
                        text = "완료",
                        onClick = onDismiss
                    )
                } else {
                    TossPrimaryButton(
                        text = when {
                            isRunning -> "설치 준비 중..."
                            draft.virtual -> "공간 설치하기"
                            else -> "복제하고 설치하기"
                        },
                        enabled = !isRunning && !draft.isAnalyzing,
                        onClick = onStartClone
                    )
                }

                if (!isRunning && progress.stage != CloneStage.COMPLETED) {
                    TossSecondaryButton(
                        text = "닫기",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CompatibilitySummaryBlock(report: CompatibilityReport) {
    val (tintBg, fgColor, icon) = when (report.level) {
        CompatibilityLevel.GOOD -> Triple(
            AppTheme.colors.successTint,
            AppTheme.colors.success,
            Icons.Rounded.CheckCircle
        )
        CompatibilityLevel.CAUTION -> Triple(
            AppTheme.colors.warningTint,
            AppTheme.colors.warning,
            Icons.Rounded.WarningAmber
        )
        CompatibilityLevel.LIMITED -> Triple(
            AppTheme.colors.dangerTint,
            AppTheme.colors.danger,
            Icons.Rounded.ErrorOutline
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(tintBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "사전 진단 · ${report.level.label}",
                style = MaterialTheme.typography.titleMedium,
                color = fgColor
            )
        }
        report.notes.forEach { note ->
            Column {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppTheme.colors.textPrimary
                )
                Text(
                    text = note.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
            }
        }
    }
}
