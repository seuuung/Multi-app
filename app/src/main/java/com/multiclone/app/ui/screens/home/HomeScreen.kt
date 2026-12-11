package com.multiclone.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiclone.app.data.local.ClonedAppEntity
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.ui.components.AppleChevron
import com.multiclone.app.ui.components.AppleGroupedSurface
import com.multiclone.app.ui.components.AppleLargeHeader
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.InstalledAppIcon
import com.multiclone.app.ui.components.TossHairlineDivider
import com.multiclone.app.ui.components.TossSecondaryButton
import com.multiclone.app.ui.components.TossSectionCard
import com.multiclone.app.ui.components.WebProfileAvatar
import com.multiclone.app.ui.components.tossPressClickable
import com.multiclone.app.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    clonedApps: List<ClonedAppEntity>,
    webProfiles: List<WebProfile>,
    isMultiProfileSupported: Boolean,
    isCloneInstalled: (String) -> Boolean,
    onLaunchClonedApp: (String) -> Unit,
    onUninstallClonedApp: (String) -> Unit,
    onRemoveClonedRecord: (Long) -> Unit,
    onOpenWebProfile: (WebProfile) -> Unit,
    onPinWebShortcut: (WebProfile) -> Unit,
    onDeleteWebProfile: (WebProfile) -> Unit,
    onNavigateToAppClone: () -> Unit,
    onNavigateToWebContainer: () -> Unit
) {
    var actionWebProfile by remember { mutableStateOf<WebProfile?>(null) }
    var actionClonedApp by remember { mutableStateOf<ClonedAppEntity?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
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
                            val installed = isCloneInstalled(cloned.targetPackageName)
                            ClonedAppListRow(
                                cloned = cloned,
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
            containerColor = AppTheme.colors.surface,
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
        val installed = isCloneInstalled(targetClone.targetPackageName)
        ModalBottomSheet(
            onDismissRequest = { actionClonedApp = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.surface,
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
                    InstalledAppIcon(
                        packageName = if (installed) targetClone.targetPackageName else targetClone.sourcePackageName,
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
    isInstalled: Boolean,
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
        InstalledAppIcon(
            packageName = if (isInstalled) cloned.targetPackageName else cloned.sourcePackageName,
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
                text = if (isInstalled) {
                    "${cloned.sourceAppName} · ${cloned.targetPackageName}"
                } else {
                    "기기에서 제거됨 · 기록 정리 가능"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isInstalled) AppTheme.colors.textSecondary else AppTheme.colors.danger,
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
