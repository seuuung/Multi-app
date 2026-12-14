package com.multiclone.app.ui.screens.webcontainer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.domain.model.WebServicePreset
import com.multiclone.app.domain.model.WebServicePresets
import com.multiclone.app.ui.components.AppleGroupedSurface
import com.multiclone.app.ui.components.AppleLargeHeader
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.TossHairlineDivider
import com.multiclone.app.ui.components.TossPrimaryButton
import com.multiclone.app.ui.components.TossSecondaryButton
import com.multiclone.app.ui.components.TossSectionCard
import com.multiclone.app.ui.components.TossTextField
import com.multiclone.app.ui.components.WebProfileAvatar
import com.multiclone.app.ui.components.frostedGlass
import com.multiclone.app.ui.components.glassDropShadow
import com.multiclone.app.ui.components.tossPressClickable
import com.multiclone.app.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebContainerScreen(
    modifier: Modifier = Modifier,
    profiles: List<WebProfile>,
    hiddenProfiles: List<WebProfile>,
    isHiddenVaultUnlocked: Boolean,
    isMultiProfileSupported: Boolean,
    onToggleHiddenVault: () -> Unit,
    onCreateProfile: (
        displayName: String,
        url: String,
        presetId: String?,
        useDesktopMode: Boolean,
        accentColorHex: Long,
        isHidden: Boolean
    ) -> Unit,
    onUpdateProfile: (WebProfile, String, String, Boolean) -> Unit,
    onToggleProfileHidden: (WebProfile, Boolean) -> Unit,
    onOpenProfile: (WebProfile) -> Unit,
    onPinShortcut: (WebProfile) -> Unit,
    onDeleteProfile: (WebProfile) -> Unit
) {
    var showCreateSheet by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var draftUrl by remember { mutableStateOf("") }
    var draftPresetId by remember { mutableStateOf<String?>(null) }
    var draftDesktopMode by remember { mutableStateOf(false) }
    var draftColor by remember { mutableLongStateOf(0xFF3182F6) }
    var draftHidden by remember { mutableStateOf(false) }
    var actionProfile by remember { mutableStateOf<WebProfile?>(null) }
    var editingProfile by remember { mutableStateOf<WebProfile?>(null) }

    fun openCreateWithPreset(preset: WebServicePreset) {
        val existingCount = profiles.count { it.presetId == preset.id } +
            hiddenProfiles.count { it.presetId == preset.id }
        draftName = if (existingCount == 0) preset.name else "${preset.name} ${existingCount + 1}"
        draftUrl = preset.url
        draftPresetId = preset.id
        draftDesktopMode = preset.defaultDesktopMode
        draftColor = preset.accentColorHex
        draftHidden = false
        showCreateSheet = true
    }

    fun openCreateCustom() {
        draftName = ""
        draftUrl = "https://"
        draftPresetId = null
        draftDesktopMode = false
        draftColor = 0xFF3182F6
        draftHidden = false
        showCreateSheet = true
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusTop + 6.dp, bottom = navBottom + 158.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                AppleLargeHeader(
                    title = "웹 컨테이너",
                    subtitle = "계정마다 완전히 분리된 독립 세션으로 실행해요",
                    trailing = {
                        val chipShape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .frostedGlass(
                                    shape = chipShape,
                                    containerColor = AppTheme.colors.glassSurfaceElevated,
                                    borderWidth = 0.85.dp
                                )
                                .tossPressClickable { openCreateCustom() }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = AppTheme.colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "직접 입력",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = AppTheme.colors.accent
                            )
                        }
                    }
                )
            }

        if (!isMultiProfileSupported) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AppTheme.colors.dangerTint)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "WebView 업데이트가 필요해요",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppTheme.colors.danger
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "현재 기기의 Android System WebView가 MULTI_PROFILE을 지원하지 않아 세션이 공유될 수 있어요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary
                    )
                }
            }
        }

        // 빠른 서비스 추가 4열 스쿼클 그리드
        item {
            TossSectionCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "자주 쓰는 서비스",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "같은 서비스를 여러 번 눌러 계정을 개수 제한 없이 추가할 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(18.dp))

                val rows = WebServicePresets.all.chunked(4)
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    rows.forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowPresets.forEach { preset ->
                                PresetAppIconTile(
                                    preset = preset,
                                    onClick = { openCreateWithPreset(preset) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(4 - rowPresets.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 본인 확인 후에만 표시되는 숨겨진 프로필 섹션
        if (isHiddenVaultUnlocked) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "숨겨진 프로필 ${hiddenProfiles.size}개",
                            style = MaterialTheme.typography.titleLarge,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = "잠그기",
                            style = MaterialTheme.typography.labelLarge,
                            color = AppTheme.colors.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onToggleHiddenVault)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    if (hiddenProfiles.isEmpty()) {
                        TossSectionCard {
                            Text(
                                text = "숨겨진 웹 프로필이 없어요",
                                style = MaterialTheme.typography.titleMedium,
                                color = AppTheme.colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "프로필 더보기(⋯)에서 '숨기기'를 누르거나 새 프로필 생성 시 숨김 옵션을 켜면 여기에 보관돼요.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textSecondary
                            )
                        }
                    } else {
                        AppleGroupedSurface {
                            hiddenProfiles.forEachIndexed { index, profile ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenProfile(profile) }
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
                                            text = "${profile.url.removePrefix("https://").removePrefix("http://").trimEnd('/')} · 최근 앱 제외",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = AppTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { actionProfile = profile }) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreHoriz,
                                            contentDescription = "더보기",
                                            tint = AppTheme.colors.textTertiary
                                        )
                                    }
                                }
                                if (index < hiddenProfiles.lastIndex) {
                                    TossHairlineDivider(startIndent = 76.dp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 생성된 프로필 목록
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "내 프로필 ${profiles.size}개",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (profiles.isEmpty()) {
                    TossSectionCard {
                        Text(
                            text = "아직 추가된 프로필이 없어요",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "위 서비스 아이콘을 누르거나 오른쪽 상단의 '직접 입력'으로 원하는 주소를 추가해 보세요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                } else {
                    AppleGroupedSurface {
                        profiles.forEachIndexed { index, profile ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenProfile(profile) }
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
                                        text = "${profile.url.removePrefix("https://").removePrefix("http://").trimEnd('/')} · ${if (profile.useDesktopMode) "데스크톱" else "모바일"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AppTheme.colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { actionProfile = profile }) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = "더보기",
                                        tint = AppTheme.colors.textTertiary
                                    )
                                }
                            }
                            if (index < profiles.lastIndex) {
                                TossHairlineDivider(startIndent = 76.dp)
                            }
                        }
                    }
                }
            }
        }
    }

        // 화면 우측 하단 고정 프로스트 글래스 숨김 공간 잠금/해제 플로팅 버튼
        val lockTint by animateColorAsState(
            targetValue = if (isHiddenVaultUnlocked) {
                AppTheme.colors.accent
            } else {
                AppTheme.colors.textPrimary.copy(alpha = 0.78f)
            },
            animationSpec = tween(180),
            label = "lockBtnTint"
        )
        val lockOverlay by animateColorAsState(
            targetValue = if (isHiddenVaultUnlocked) {
                AppTheme.colors.accentTint
            } else {
                Color.Transparent
            },
            animationSpec = tween(180),
            label = "lockBtnOverlay"
        )
        val lockBorderHighlight by animateColorAsState(
            targetValue = if (isHiddenVaultUnlocked) {
                AppTheme.colors.accent.copy(alpha = 0.55f)
            } else {
                AppTheme.colors.glassBorderHighlight
            },
            animationSpec = tween(180),
            label = "lockBtnBorderHi"
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 22.dp, bottom = 84.dp)
                .size(50.dp)
                .glassDropShadow(
                    shape = CircleShape,
                    blurRadius = 18.dp,
                    offsetY = 6.dp
                )
                .frostedGlass(
                    shape = CircleShape,
                    containerColor = AppTheme.colors.glassSurfaceElevated,
                    borderWidth = 0.75.dp,
                    borderHighlight = lockBorderHighlight,
                    borderEdge = AppTheme.colors.glassBorderEdge
                )
                .background(lockOverlay)
                .tossPressClickable(onClick = onToggleHiddenVault),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isHiddenVaultUnlocked) {
                    Icons.Rounded.LockOpen
                } else {
                    Icons.Rounded.Lock
                },
                contentDescription = if (isHiddenVaultUnlocked) {
                    "숨김 공간 잠그기"
                } else {
                    "숨김 공간 열기"
                },
                tint = lockTint,
                modifier = Modifier.size(21.dp)
            )
        }
    }

    // 새 프로필 생성 바텀시트
    if (showCreateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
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
                    WebProfileAvatar(
                        label = draftName.ifBlank { "W" },
                        accentColorHex = draftColor,
                        size = 46.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "새 웹 프로필 만들기",
                        style = MaterialTheme.typography.titleLarge,
                        color = AppTheme.colors.textPrimary
                    )
                }

                TossTextField(
                    label = "프로필 이름",
                    value = draftName,
                    onValueChange = { draftName = it },
                    placeholder = "예: Instagram 부계정"
                )

                TossTextField(
                    label = "시작 주소 (URL)",
                    value = draftUrl,
                    onValueChange = { draftUrl = it },
                    placeholder = "https://example.com"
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "데스크톱 모드로 열기",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = "Slack, Discord처럼 PC 화면이 편한 서비스에 좋아요",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = draftDesktopMode,
                        onCheckedChange = { draftDesktopMode = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AppTheme.colors.accent
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppTheme.colors.inputBackground)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "숨겨진 프로필로 만들기",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = "목록·최근 앱에서 숨기고 본인 확인 후에만 열어요",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = draftHidden,
                        onCheckedChange = { draftHidden = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AppTheme.colors.accent
                        )
                    )
                }

                TossPrimaryButton(
                    text = "프로필 만들기",
                    enabled = draftName.isNotBlank() && draftUrl.isNotBlank(),
                    onClick = {
                        onCreateProfile(
                            draftName,
                            draftUrl,
                            draftPresetId,
                            draftDesktopMode,
                            draftColor,
                            draftHidden
                        )
                        showCreateSheet = false
                    }
                )

                TossSecondaryButton(
                    text = "취소",
                    onClick = { showCreateSheet = false },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    // 프로필 액션 바텀시트
    val selected = actionProfile
    if (selected != null) {
        ModalBottomSheet(
            onDismissRequest = { actionProfile = null },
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
                        label = selected.displayName,
                        accentColorHex = selected.accentColorHex,
                        size = 44.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selected.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Text(
                            text = selected.url,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                TossHairlineDivider()
                WebSheetActionRow(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    label = "독립 창으로 열기",
                    tint = AppTheme.colors.textPrimary
                ) {
                    actionProfile = null
                    onOpenProfile(selected)
                }
                WebSheetActionRow(
                    icon = Icons.Rounded.Edit,
                    label = "프로필 이름·주소 편집",
                    tint = AppTheme.colors.textPrimary
                ) {
                    actionProfile = null
                    editingProfile = selected
                }
                WebSheetActionRow(
                    icon = if (selected.isHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    label = if (selected.isHidden) "숨김 해제 (일반 목록으로 이동)" else "숨기기 (나만 보기)",
                    tint = AppTheme.colors.textPrimary
                ) {
                    actionProfile = null
                    onToggleProfileHidden(selected, !selected.isHidden)
                }
                if (!selected.isHidden) {
                    WebSheetActionRow(
                        icon = Icons.Rounded.PushPin,
                        label = "홈 화면 바로가기 추가",
                        tint = AppTheme.colors.textPrimary
                    ) {
                        actionProfile = null
                        onPinShortcut(selected)
                    }
                }
                WebSheetActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "프로필 및 로그인 세션 삭제",
                    tint = AppTheme.colors.danger
                ) {
                    actionProfile = null
                    onDeleteProfile(selected)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    // 프로필 편집 바텀시트
    val targetEdit = editingProfile
    if (targetEdit != null) {
        var editName by remember(targetEdit.id) { mutableStateOf(targetEdit.displayName) }
        var editUrl by remember(targetEdit.id) { mutableStateOf(targetEdit.url) }
        var editDesktop by remember(targetEdit.id) { mutableStateOf(targetEdit.useDesktopMode) }

        ModalBottomSheet(
            onDismissRequest = { editingProfile = null },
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
                        onUpdateProfile(targetEdit, editName, editUrl, editDesktop)
                        editingProfile = null
                    }
                )
                TossSecondaryButton(
                    text = "취소",
                    onClick = { editingProfile = null },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun PresetAppIconTile(
    preset: WebServicePreset,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shortLabel = preset.name
        .substringBefore(" (")
        .removeSuffix(" Web")

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .tossPressClickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(Color(preset.accentColorHex))
                .border(
                    width = 0.8.dp,
                    color = Color.White.copy(alpha = if (AppTheme.colors.isDark) 0.14f else 0.06f),
                    shape = RoundedCornerShape(15.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = shortLabel.first().uppercase(),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = shortLabel,
            style = MaterialTheme.typography.labelMedium,
            color = AppTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun WebSheetActionRow(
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
