package com.multiclone.app.ui.screens.home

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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import com.multiclone.app.domain.model.VirtualSpace
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.multiclone.app.data.local.SpaceGroup
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiclone.app.data.local.ClonedAppEntity
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import com.multiclone.app.domain.model.ClonedAppRuntimeStatus
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.ui.components.AppleChevron
import com.multiclone.app.ui.components.AppleGroupedSurface
import com.multiclone.app.ui.components.AppleLargeHeader
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.InstalledAppIcon
import com.multiclone.app.ui.components.TossHairlineDivider
import com.multiclone.app.ui.components.TossPrimaryButton
import com.multiclone.app.ui.components.TossSecondaryButton
import com.multiclone.app.ui.components.TossSectionCard
import com.multiclone.app.ui.components.TossTextField
import com.multiclone.app.ui.components.WebProfileAvatar
import com.multiclone.app.ui.components.tossPressClickable
import com.multiclone.app.ui.theme.AppTheme
import com.multiclone.app.ui.viewmodel.RenameCloneDraft
import com.multiclone.app.ui.viewmodel.SyncCloneDraft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    clonedApps: List<ClonedAppEntity>,
    groups: List<SpaceGroup>,
    clonedAppStatuses: Map<String, ClonedAppRuntimeStatus>,
    webProfiles: List<WebProfile>,
    isMultiProfileSupported: Boolean,
    canInstallPackages: Boolean,
    renameDraft: RenameCloneDraft?,
    renameProgress: CloneProgress,
    syncDraft: SyncCloneDraft?,
    syncProgress: CloneProgress,
    isCloneInstalled: (String) -> Boolean,
    onLaunchClonedApp: (String) -> Unit,
    onOpenSyncClonedApp: (ClonedAppEntity) -> Unit,
    onConfirmSyncClonedApp: () -> Unit,
    onDismissSyncDraft: () -> Unit,
    onOpenRenameClonedApp: (ClonedAppEntity) -> Unit,
    onUpdateRenameName: (String) -> Unit,
    onConfirmRenameClonedApp: () -> Unit,
    onDismissRenameDraft: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onUninstallClonedApp: (String) -> Unit,
    onRemoveClonedRecord: (Long) -> Unit,
    onOpenWebProfile: (WebProfile) -> Unit,
    onUpdateWebProfile: (WebProfile, String, String, Boolean) -> Unit,
    onHideWebProfile: (WebProfile) -> Unit,
    onPinWebShortcut: (WebProfile) -> Unit,
    onPinSpace: (ClonedAppEntity) -> Unit,
    onDeleteWebProfile: (WebProfile) -> Unit,
    onNavigateToAppClone: () -> Unit,
    onNavigateToWebContainer: () -> Unit
) {
    var actionWebProfile by remember { mutableStateOf<WebProfile?>(null) }
    var editingWebProfile by remember { mutableStateOf<WebProfile?>(null) }
    var actionClonedApp by remember { mutableStateOf<ClonedAppEntity?>(null) }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = statusTop + 6.dp, bottom = navBottom + 102.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            AppleLargeHeader(
                title = "MultiClone",
                subtitle = if (isMultiProfileSupported) {
                    "독립 앱과 멀티 세션 웹을 한곳에서 관리해요"
                } else {
                    "Android System WebView 업데이트가 필요해요"
                }
            )
        }

        // 요약 오버뷰 + 빠른 진입 타일
        item {
            TossSectionCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "내 멀티 공간",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickMetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Language,
                        iconTint = AppTheme.colors.accent,
                        iconBg = AppTheme.colors.accentTint,
                        label = "웹 프로필",
                        countText = "${webProfiles.size}개",
                        onClick = onNavigateToWebContainer
                    )
                    QuickMetricTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Apps,
                        iconTint = AppTheme.colors.success,
                        iconBg = AppTheme.colors.successTint,
                        label = "복제된 앱",
                        countText = "${clonedApps.size}개",
                        onClick = onNavigateToAppClone
                    )
                }
            }
        }

        // 웹 프로필 섹션
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                SectionHeaderRow(
                    title = "웹 프로필",
                    actionLabel = "추가하기",
                    onAction = onNavigateToWebContainer
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (webProfiles.isEmpty()) {
                    TossSectionCard {
                        Text(
                            text = "아직 만든 웹 프로필이 없어요",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "인스타그램, X, 노션 같은 웹 서비스를 계정이 섞이지 않는 독립 창으로 여러 개 띄울 수 있어요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        TossSecondaryButton(
                            text = "첫 웹 프로필 만들기",
                            onClick = onNavigateToWebContainer,
                            modifier = Modifier.fillMaxWidth(),
                            tintColor = AppTheme.colors.accentTint,
                            textColor = AppTheme.colors.accent
                        )
                    }
                } else {
                    AppleGroupedSurface {
                        webProfiles.forEachIndexed { index, profile ->
                            WebProfileListRow(
                                profile = profile,
                                onClick = { onOpenWebProfile(profile) },
                                onMoreClick = { actionWebProfile = profile }
                            )
                            if (index < webProfiles.lastIndex) {
                                TossHairlineDivider(startIndent = 76.dp)
                            }
                        }
                    }
                }
            }
        }

        // 복제된 앱 섹션
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                SectionHeaderRow(
                    title = "복제된 앱",
                    actionLabel = "복제하기",
                    onAction = onNavigateToAppClone
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (clonedApps.isEmpty()) {
                    TossSectionCard {
                        Text(
                            text = "복제 설치된 앱이 없어요",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "기기에 설치된 일반 유틸리티나 업무용 앱을 새 패키지명으로 복제해 독립적으로 실행할 수 있어요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        TossSecondaryButton(
                            text = "설치된 앱 살펴보기",
                            onClick = onNavigateToAppClone,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    AppleGroupedSurface {
                        clonedApps.forEachIndexed { index, cloned ->
                            val status = clonedAppStatuses[cloned.targetPackageName]
                            val installed = status?.isCloneInstalled ?: isCloneInstalled(cloned.targetPackageName)
                            ClonedAppListRow(
                                cloned = cloned,
                                group = groups.firstOrNull { it.id == cloned.groupId },
                                status = status,
                                isInstalled = installed,
                                onClick = {
                                    if (installed) {
                                        onLaunchClonedApp(cloned.targetPackageName)
                                    } else {
                                        actionClonedApp = cloned
                                    }
                                },
                                onMoreClick = { actionClonedApp = cloned }
                            )
                            if (index < clonedApps.lastIndex) {
                                TossHairlineDivider(startIndent = 76.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    // 웹 프로필 액션 바텀시트
    val targetWeb = actionWebProfile
    if (targetWeb != null) {
        ModalBottomSheet(
            onDismissRequest = { actionWebProfile = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.glassSheet,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { AppleSheetHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WebProfileAvatar(
                        label = targetWeb.displayName,
                        accentColorHex = targetWeb.accentColorHex,
                        size = 44.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = targetWeb.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = targetWeb.url,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                TossHairlineDivider()
                SheetActionItem(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    label = "독립 창으로 열기",
                    tint = AppTheme.colors.textPrimary,
                    onClick = {
                        actionWebProfile = null
                        onOpenWebProfile(targetWeb)
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.Edit,
                    label = "프로필 이름·주소 편집",
                    tint = AppTheme.colors.textPrimary,
                    onClick = {
                        actionWebProfile = null
                        editingWebProfile = targetWeb
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.VisibilityOff,
                    label = "숨기기 (나만 보기)",
                    tint = AppTheme.colors.textPrimary,
                    onClick = {
                        actionWebProfile = null
                        onHideWebProfile(targetWeb)
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.PushPin,
                    label = "홈 화면 바로가기 추가",
                    tint = AppTheme.colors.textPrimary,
                    onClick = {
                        actionWebProfile = null
                        onPinWebShortcut(targetWeb)
                    }
                )
                SheetActionItem(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "프로필 및 로그인 세션 삭제",
                    tint = AppTheme.colors.danger,
                    onClick = {
                        actionWebProfile = null
                        onDeleteWebProfile(targetWeb)
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // 복제 앱 액션 바텀시트
    val targetClone = actionClonedApp
    if (targetClone != null) {
        val status = clonedAppStatuses[targetClone.targetPackageName]
        val installed = status?.isCloneInstalled ?: isCloneInstalled(targetClone.targetPackageName)
        ModalBottomSheet(
            onDismissRequest = { actionClonedApp = null },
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
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InstalledAppIcon(
                        packageName = if (installed && !VirtualSpace.isInstance(targetClone.targetPackageName))
                            targetClone.targetPackageName else targetClone.sourcePackageName,
                        fallbackLabel = targetClone.targetAppName,
                        size = 44.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = targetClone.targetAppName,
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = targetClone.targetPackageName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                TossHairlineDivider()
                if (installed) {
                    SheetActionItem(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        label = "복제 앱 실행",
                        tint = AppTheme.colors.textPrimary,
                        onClick = {
                            actionClonedApp = null
                            onLaunchClonedApp(targetClone.targetPackageName)
                        }
                    )
                    if (VirtualSpace.isInstance(targetClone.targetPackageName)) {
                        val context = LocalContext.current
                        SheetActionItem(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            label = "최근 실행 진단",
                            tint = AppTheme.colors.textPrimary,
                            onClick = {
                                actionClonedApp = null
                                val intent = android.content.Intent().setClassName(
                                    targetClone.targetPackageName, "${VirtualSpace.TEMPLATE}.DiagnosticsActivity"
                                )
                                runCatching { context.startActivity(intent) }.onFailure {
                                    android.widget.Toast.makeText(context, "공간 엔진을 먼저 업데이트해 주세요.",
                                        android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        )
                        if (status?.isSourceInstalled != false) {
                            SheetActionItem(
                                icon = Icons.Rounded.SystemUpdateAlt,
                                label = "공간 엔진 업데이트",
                                tint = AppTheme.colors.accent,
                                onClick = {
                                    actionClonedApp = null
                                    onOpenSyncClonedApp(targetClone)
                                }
                            )
                        }
                        SheetActionItem(
                            icon = Icons.Rounded.PushPin,
                            label = "홈 화면에 공간 바로가기 추가",
                            tint = AppTheme.colors.textPrimary,
                            onClick = {
                                actionClonedApp = null
                                onPinSpace(targetClone)
                            }
                        )
                    } else if (status?.isSourceInstalled != false) {
                        val updateLabel = if (status?.hasSourceUpdate == true && !status.sourceVersionName.isNullOrBlank()) {
                            "원본 최신 버전으로 업데이트 (v${status.sourceVersionName})"
                        } else {
                            "원본 최신 버전으로 업데이트"
                        }
                        SheetActionItem(
                            icon = Icons.Rounded.SystemUpdateAlt,
                            label = updateLabel,
                            tint = if (status?.hasSourceUpdate == true) AppTheme.colors.accent else AppTheme.colors.textPrimary,
                            onClick = {
                                actionClonedApp = null
                                onOpenSyncClonedApp(targetClone)
                            }
                        )
                    }
                    SheetActionItem(
                        icon = Icons.Rounded.Edit,
                        label = "앱 이름 변경 (데이터 유지)",
                        tint = AppTheme.colors.textPrimary,
                        onClick = {
                            actionClonedApp = null
                            onOpenRenameClonedApp(targetClone)
                        }
                    )
                    SheetActionItem(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "기기에서 앱 제거",
                        tint = AppTheme.colors.danger,
                        onClick = {
                            actionClonedApp = null
                            onUninstallClonedApp(targetClone.targetPackageName)
                        }
                    )
                } else {
                    SheetActionItem(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "목록에서 기록 삭제",
                        tint = AppTheme.colors.danger,
                        onClick = {
                            actionClonedApp = null
                            onRemoveClonedRecord(targetClone.id)
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // 웹 프로필 편집 바텀시트
    val webToEdit = editingWebProfile
    if (webToEdit != null) {
        var editName by remember(webToEdit.id) { mutableStateOf(webToEdit.displayName) }
        var editUrl by remember(webToEdit.id) { mutableStateOf(webToEdit.url) }
        var editDesktop by remember(webToEdit.id) { mutableStateOf(webToEdit.useDesktopMode) }

        ModalBottomSheet(
            onDismissRequest = { editingWebProfile = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.glassSheet,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { AppleSheetHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "웹 프로필 편집",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )
                TossTextField(
                    label = "프로필 이름",
                    value = editName,
                    onValueChange = { editName = it },
                    helperText = "로그인 세션과 쿠키는 그대로 유지돼요."
                )
                TossTextField(
                    label = "시작 주소 (URL)",
                    value = editUrl,
                    onValueChange = { editUrl = it }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppTheme.colors.inputBackground)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "데스크톱 모드로 열기",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppTheme.colors.textPrimary
                    )
                    Switch(
                        checked = editDesktop,
                        onCheckedChange = { editDesktop = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AppTheme.colors.accent
                        )
                    )
                }
                TossPrimaryButton(
                    text = "저장하기",
                    enabled = editName.isNotBlank() && editUrl.isNotBlank(),
                    onClick = {
                        onUpdateWebProfile(webToEdit, editName, editUrl, editDesktop)
                        editingWebProfile = null
                    }
                )
                TossSecondaryButton(
                    text = "취소",
                    onClick = { editingWebProfile = null },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    // 복제된 앱 이름 변경 바텀시트 (동일 서명 키 덮어쓰기 업데이트)
    if (renameDraft != null) {
        val isRunning = renameProgress.stage in setOf(
            CloneStage.EXTRACTING,
            CloneStage.PATCHING_MANIFEST,
            CloneStage.REPACKAGING,
            CloneStage.SIGNING,
            CloneStage.INSTALLING
        )

        ModalBottomSheet(
            onDismissRequest = { if (!isRunning) onDismissRenameDraft() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.glassSheet,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { AppleSheetHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InstalledAppIcon(
                        packageName = renameDraft.clonedApp.targetPackageName,
                        fallbackLabel = renameDraft.clonedApp.targetAppName,
                        size = 46.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "복제 앱 이름 변경",
                            style = MaterialTheme.typography.titleLarge,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = renameDraft.clonedApp.targetPackageName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TossTextField(
                    label = "새 앱 이름",
                    value = renameDraft.newAppName,
                    onValueChange = onUpdateRenameName,
                    enabled = !isRunning,
                    helperText = "같은 패키지명과 서명 키로 덮어쓰기 업데이트되어 기존 앱 데이터가 유지돼요."
                )

                if (renameProgress.stage != CloneStage.IDLE) {
                    val (bg, titleColor) = when (renameProgress.stage) {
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
                            text = renameProgress.stage.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = titleColor
                        )
                        if (renameProgress.message.isNotBlank()) {
                            Text(
                                text = renameProgress.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textPrimary
                            )
                        }
                        if (isRunning) {
                            LinearProgressIndicator(
                                progress = { renameProgress.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = AppTheme.colors.accent,
                                trackColor = AppTheme.colors.surface.copy(alpha = 0.6f),
                                strokeCap = StrokeCap.Round
                            )
                        }
                        if (!renameProgress.errorDetail.isNullOrBlank()) {
                            Text(
                                text = renameProgress.errorDetail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.danger
                            )
                        }
                    }
                }

                if (!canInstallPackages) {
                    TossPrimaryButton(
                        text = "앱 설치 권한 허용하러 가기",
                        onClick = onOpenInstallPermissionSettings
                    )
                } else if (renameProgress.stage == CloneStage.COMPLETED) {
                    TossPrimaryButton(
                        text = "완료",
                        onClick = onDismissRenameDraft
                    )
                } else {
                    TossPrimaryButton(
                        text = if (isRunning) "이름 변경 적용 중..." else "이름 변경하고 업데이트",
                        enabled = !isRunning && renameDraft.newAppName.isNotBlank(),
                        onClick = onConfirmRenameClonedApp
                    )
                }

                if (!isRunning && renameProgress.stage != CloneStage.COMPLETED) {
                    TossSecondaryButton(
                        text = "닫기",
                        onClick = onDismissRenameDraft,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    // 원본 앱 최신 버전으로 복제 앱 덮어쓰기 업데이트 바텀시트
    if (syncDraft != null) {
        val spaceUpdate = VirtualSpace.isInstance(syncDraft.clonedApp.targetPackageName)
        val isRunning = syncProgress.stage in setOf(
            CloneStage.EXTRACTING,
            CloneStage.PATCHING_MANIFEST,
            CloneStage.REPACKAGING,
            CloneStage.SIGNING,
            CloneStage.INSTALLING
        )
        val currentVer = syncDraft.status.installedCloneVersionName ?: syncDraft.clonedApp.versionName
        val sourceVer = syncDraft.status.sourceVersionName

        ModalBottomSheet(
            onDismissRequest = { if (!isRunning) onDismissSyncDraft() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.glassSheet,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { AppleSheetHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InstalledAppIcon(
                        packageName = syncDraft.clonedApp.targetPackageName,
                        fallbackLabel = syncDraft.clonedApp.targetAppName,
                        size = 46.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (spaceUpdate) "공간 엔진 업데이트" else "원본 최신 버전으로 업데이트",
                            style = MaterialTheme.typography.titleLarge,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = "${syncDraft.clonedApp.targetAppName} · ${syncDraft.clonedApp.targetPackageName}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppTheme.colors.inputBackground)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (spaceUpdate) "기존 공간 데이터 유지" else if (!sourceVer.isNullOrBlank()) {
                            "복제본 v$currentVer → 원본 v$sourceVer"
                        } else {
                            "현재 복제본 v$currentVer"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (syncDraft.status.hasSourceUpdate) AppTheme.colors.accent else AppTheme.colors.textPrimary
                    )
                    Text(
                        text = if (spaceUpdate) {
                            "실행 패키지를 교체하고 현재 원본의 화면 구성을 반영해요. 원본 앱과 서명이 같아야 하며, 업데이트 후 최근 실행 진단을 사용할 수 있어요."
                        } else if (syncDraft.status.hasSourceUpdate) {
                            "Play Store 등에서 업데이트된 원본 앱의 최신 APK를 같은 복제 패키지명과 서명 키로 덮어쓰기해요. 기존 앱 데이터와 지정한 앱 이름은 그대로 유지돼요."
                        } else {
                            "현재 원본 앱과 같은 버전이에요. 필요하면 원본 APK 기준으로 다시 동기화할 수 있어요."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary
                    )
                }

                if (syncProgress.stage != CloneStage.IDLE) {
                    val (bg, titleColor) = when (syncProgress.stage) {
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
                            text = syncProgress.stage.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = titleColor
                        )
                        if (syncProgress.message.isNotBlank()) {
                            Text(
                                text = syncProgress.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textPrimary
                            )
                        }
                        if (isRunning) {
                            LinearProgressIndicator(
                                progress = { syncProgress.progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = AppTheme.colors.accent,
                                trackColor = AppTheme.colors.surface.copy(alpha = 0.6f),
                                strokeCap = StrokeCap.Round
                            )
                        }
                        if (!syncProgress.errorDetail.isNullOrBlank()) {
                            Text(
                                text = syncProgress.errorDetail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.danger
                            )
                        }
                    }
                }

                if (!canInstallPackages) {
                    TossPrimaryButton(
                        text = "앱 설치 권한 허용하러 가기",
                        onClick = onOpenInstallPermissionSettings
                    )
                } else if (syncProgress.stage == CloneStage.COMPLETED) {
                    TossPrimaryButton(
                        text = "완료",
                        onClick = onDismissSyncDraft
                    )
                } else {
                    TossPrimaryButton(
                        text = if (isRunning) "업데이트 적용 중..." else if (spaceUpdate) "공간 엔진 업데이트" else "최신 버전으로 업데이트",
                        enabled = !isRunning,
                        onClick = onConfirmSyncClonedApp
                    )
                }

                if (!isRunning && syncProgress.stage != CloneStage.COMPLETED) {
                    TossSecondaryButton(
                        text = "닫기",
                        onClick = onDismissSyncDraft,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun QuickMetricTile(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    label: String,
    countText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(AppTheme.colors.inputBackground)
            .tossPressClickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = AppTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = countText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = AppTheme.colors.textPrimary
            )
            AppleChevron()
        }
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = AppTheme.colors.textPrimary
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onAction)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = AppTheme.colors.accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = AppTheme.colors.accent
            )
        }
    }
}

@Composable
private fun WebProfileListRow(
    profile: WebProfile,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WebProfileAvatar(
            label = profile.displayName,
            accentColorHex = profile.accentColorHex,
            size = 44.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profile.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = AppTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = profile.url.removePrefix("https://").removePrefix("http://").trimEnd('/'),
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "더보기",
                tint = AppTheme.colors.textTertiary
            )
        }
    }
}

@Composable
private fun ClonedAppListRow(
    cloned: ClonedAppEntity,
    group: SpaceGroup?,
    status: ClonedAppRuntimeStatus?,
    isInstalled: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val virtual = VirtualSpace.isInstance(cloned.targetPackageName)
    val hasUpdate = !virtual && status?.hasSourceUpdate == true
    val subtitleText = when {
        !isInstalled -> "기기에서 제거됨 · 기록 정리 가능"
        virtual && status?.isSourceInstalled == false -> "가상 공간 · 원본 앱을 다시 설치해 주세요"
        virtual -> "가상 공간 · ${group?.name ?: "기본"} · ${cloned.sourceAppName}"
        hasUpdate && !status?.sourceVersionName.isNullOrBlank() ->
            "업데이트 가능 · v${status?.installedCloneVersionName ?: cloned.versionName} → v${status?.sourceVersionName}"
        else -> "${cloned.sourceAppName} · v${status?.installedCloneVersionName ?: cloned.versionName}"
    }
    val subtitleColor = when {
        !isInstalled -> AppTheme.colors.danger
        hasUpdate -> AppTheme.colors.accent
        else -> AppTheme.colors.textSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InstalledAppIcon(
            packageName = if (isInstalled && !virtual) cloned.targetPackageName else cloned.sourcePackageName,
            fallbackLabel = cloned.targetAppName,
            size = 44.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = cloned.targetAppName,
                style = MaterialTheme.typography.titleMedium,
                color = AppTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyMedium,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "더보기",
                tint = AppTheme.colors.textTertiary
            )
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = tint
        )
    }
}
