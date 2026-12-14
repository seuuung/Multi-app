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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiclone.app.domain.model.InstalledAppInfo
import com.multiclone.app.domain.model.WorkProfileAppInfo
import com.multiclone.app.domain.model.WorkProfileMode
import com.multiclone.app.domain.model.WorkProfileUiState
import com.multiclone.app.ui.components.AppleChevron
import com.multiclone.app.ui.components.AppleGroupedSurface
import com.multiclone.app.ui.components.AppleSearchBar
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.InstalledAppIcon
import com.multiclone.app.ui.components.TossHairlineDivider
import com.multiclone.app.ui.components.TossPrimaryButton
import com.multiclone.app.ui.components.TossSecondaryButton
import com.multiclone.app.ui.components.TossSectionCard
import com.multiclone.app.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkProfileContent(
    state: WorkProfileUiState,
    personalApps: List<InstalledAppInfo>,
    onProvisionWorkProfile: () -> Unit,
    onOpenWorkProfileSettings: () -> Unit,
    onOpenMultiCloneInWorkProfile: () -> Unit,
    onOpenWorkPlayStore: (String?) -> Unit,
    onLaunchWorkApp: (WorkProfileAppInfo) -> Unit,
    onInstallOriginalApkIntoWork: (InstalledAppInfo) -> Unit,
    onRemoveWorkProfile: () -> Unit
) {
    var showAddAppSheet by remember { mutableStateOf(false) }
    var showRemoveConfirmSheet by remember { mutableStateOf(false) }
    var selectedInstallCandidate by remember { mutableStateOf<InstalledAppInfo?>(null) }

    if (state.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppTheme.colors.accent, strokeWidth = 3.dp)
        }
        return
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = navBottom + 102.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 상태별 안내 및 주요 액션 카드
        item {
            WorkProfileStatusCard(
                state = state,
                onProvisionWorkProfile = onProvisionWorkProfile,
                onOpenWorkProfileSettings = onOpenWorkProfileSettings,
                onOpenMultiCloneInWorkProfile = onOpenMultiCloneInWorkProfile,
                onOpenWorkPlayStore = { onOpenWorkPlayStore(null) },
                onOpenAddAppSheet = { showAddAppSheet = true },
                onRequestRemoveWorkProfile = { showRemoveConfirmSheet = true }
            )
        }

        // 직장 공간 내 설치된 앱 목록 (NONE 제외)
        if (state.mode != WorkProfileMode.NONE) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "직장 공간 앱 ${state.workApps.size}개",
                        style = MaterialTheme.typography.titleLarge,
                        color = AppTheme.colors.textPrimary
                    )
                    if (state.mode == WorkProfileMode.OWNED_BY_MULTICLONE_INSIDE_WORK || state.hasWorkPlayStore) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (state.mode == WorkProfileMode.OWNED_BY_MULTICLONE_INSIDE_WORK) {
                                        showAddAppSheet = true
                                    } else {
                                        onOpenWorkPlayStore(null)
                                    }
                                }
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
                                text = "앱 추가",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = AppTheme.colors.accent
                            )
                        }
                    }
                }
            }

            if (state.workApps.isEmpty()) {
                item {
                    TossSectionCard {
                        Text(
                            text = "직장 공간에 설치된 앱이 아직 없어요",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "카카오톡이나 금융 앱처럼 원본 서명이 필요한 앱은 직장 공간의 Play Store에서 설치하면 원본과 별개로 안정적으로 동작해요.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary
                        )
                    }
                }
            } else {
                item {
                    AppleGroupedSurface {
                        state.workApps.forEachIndexed { index, workApp ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onLaunchWorkApp(workApp) }
                                    .padding(horizontal = 18.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                InstalledAppIcon(
                                    packageName = workApp.packageName,
                                    fallbackLabel = workApp.appName,
                                    size = 44.dp
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = workApp.appName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = AppTheme.colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = workApp.packageName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AppTheme.colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                AppleChevron()
                            }
                            if (index < state.workApps.lastIndex) {
                                TossHairlineDivider(startIndent = 76.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    // 직장 공간에 앱 추가 바텀시트 (Play Store 설치 / 원본 APK 직접 설치)
    if (showAddAppSheet) {
        var query by remember { mutableStateOf("") }
        val filtered = remember(personalApps, query) {
            if (query.isBlank()) {
                personalApps
            } else {
                val q = query.trim().lowercase()
                personalApps.filter {
                    it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = {
                showAddAppSheet = false
                selectedInstallCandidate = null
            },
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val candidate = selectedInstallCandidate
                if (candidate == null) {
                    Text(
                        text = "직장 공간에 복제할 앱 선택",
                        style = MaterialTheme.typography.titleLarge,
                        color = AppTheme.colors.textPrimary
                    )
                    AppleSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = "앱 이름 또는 패키지명 검색"
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp)
                    ) {
                        itemsIndexed(filtered, key = { _, app -> app.packageName }) { idx, app ->
                            Surface(color = AppTheme.colors.glassSurface) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedInstallCandidate = app }
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        InstalledAppIcon(
                                            packageName = app.packageName,
                                            fallbackLabel = app.appName,
                                            size = 40.dp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = app.appName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = AppTheme.colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = app.packageName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = AppTheme.colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        AppleChevron()
                                    }
                                    if (idx < filtered.lastIndex) {
                                        TossHairlineDivider(startIndent = 52.dp)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InstalledAppIcon(
                            packageName = candidate.packageName,
                            fallbackLabel = candidate.appName,
                            size = 46.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = candidate.appName,
                                style = MaterialTheme.typography.titleLarge,
                                color = AppTheme.colors.textPrimary
                            )
                            Text(
                                text = candidate.packageName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textSecondary
                            )
                        }
                    }

                    Text(
                        text = "카카오톡·금융앱·구글 로그인 앱은 Play Store로 설치하면 자동 업데이트까지 함께 지원돼요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary
                    )

                    TossPrimaryButton(
                        text = "직장 공간 Play Store로 설치",
                        onClick = {
                            showAddAppSheet = false
                            selectedInstallCandidate = null
                            onOpenWorkPlayStore(candidate.packageName)
                        }
                    )

                    if (state.mode == WorkProfileMode.OWNED_BY_MULTICLONE_INSIDE_WORK) {
                        TossSecondaryButton(
                            text = "원본 APK 바로 설치",
                            onClick = {
                                showAddAppSheet = false
                                selectedInstallCandidate = null
                                onInstallOriginalApkIntoWork(candidate)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    TossSecondaryButton(
                        text = "다른 앱 고르기",
                        onClick = { selectedInstallCandidate = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    // 직장 공간 삭제 확인 바텀시트
    if (showRemoveConfirmSheet) {
        ModalBottomSheet(
            onDismissRequest = { showRemoveConfirmSheet = false },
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "직장 공간을 삭제할까요?",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )
                Text(
                    text = "MultiClone 직장 공간 안에 설치된 앱과 데이터만 모두 삭제돼요. 원래 쓰던 개인 공간의 앱과 데이터는 안전하게 유지돼요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
                TossPrimaryButton(
                    text = "직장 공간 삭제하기",
                    containerColor = AppTheme.colors.danger,
                    onClick = {
                        showRemoveConfirmSheet = false
                        onRemoveWorkProfile()
                    }
                )
                TossSecondaryButton(
                    text = "취소",
                    onClick = { showRemoveConfirmSheet = false },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun WorkProfileStatusCard(
    state: WorkProfileUiState,
    onProvisionWorkProfile: () -> Unit,
    onOpenWorkProfileSettings: () -> Unit,
    onOpenMultiCloneInWorkProfile: () -> Unit,
    onOpenWorkPlayStore: () -> Unit,
    onOpenAddAppSheet: () -> Unit,
    onRequestRemoveWorkProfile: () -> Unit
) {
    TossSectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppTheme.colors.accentTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.WorkOutline,
                    contentDescription = null,
                    tint = AppTheme.colors.accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (state.mode) {
                        WorkProfileMode.NONE -> "OS 공식 직장 공간 (Island 방식)"
                        WorkProfileMode.OWNED_BY_MULTICLONE_INSIDE_WORK -> "MultiClone 직장 공간 관리 중"
                        WorkProfileMode.OWNED_BY_MULTICLONE_FROM_PERSONAL -> "MultiClone 직장 공간 활성"
                        WorkProfileMode.EXTERNAL_WORK_PROFILE -> "기존 직장 공간 감지됨 (Island 등)"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = AppTheme.colors.textPrimary
                )
                Text(
                    text = when (state.mode) {
                        WorkProfileMode.NONE -> "카카오톡·금융·구글 로그인 앱을 원본 서명 그대로 1개 더 쓸 수 있어요."
                        WorkProfileMode.OWNED_BY_MULTICLONE_INSIDE_WORK -> "Play Store 설치와 원본 APK 직접 복제를 바로 실행할 수 있어요."
                        WorkProfileMode.OWNED_BY_MULTICLONE_FROM_PERSONAL -> "아래 앱을 바로 실행하거나 직장 공간 관리 화면을 열 수 있어요."
                        WorkProfileMode.EXTERNAL_WORK_PROFILE -> "기기에 이미 다른 앱이 만든 직장 프로필이 켜져 있어요."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (state.mode) {
            WorkProfileMode.NONE -> {
                if (!state.isSupportedByDevice) {
                    Text(
                        text = "이 기기에서는 Android 직장 프로필 기능을 지원하지 않아요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.danger
                    )
                } else {
                    TossPrimaryButton(
                        text = "MultiClone 직장 공간 만들기",
                        onClick = onProvisionWorkProfile
                    )
                }
            }

            WorkProfileMode.OWNED_BY_MULTICLONE_INSIDE_WORK -> {
                TossPrimaryButton(
                    text = "직장 공간에 앱 복제하기",
                    onClick = onOpenAddAppSheet
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TossSecondaryButton(
                        text = "Play Store 열기",
                        onClick = onOpenWorkPlayStore,
                        modifier = Modifier.weight(1f)
                    )
                    TossSecondaryButton(
                        text = "공간 삭제",
                        tintColor = AppTheme.colors.dangerTint,
                        textColor = AppTheme.colors.danger,
                        onClick = onRequestRemoveWorkProfile,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            WorkProfileMode.OWNED_BY_MULTICLONE_FROM_PERSONAL -> {
                TossPrimaryButton(
                    text = "직장 공간 관리 열기",
                    onClick = onOpenMultiCloneInWorkProfile
                )
                if (state.hasWorkPlayStore) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TossSecondaryButton(
                        text = "직장 공간 Play Store 열기",
                        onClick = onOpenWorkPlayStore,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            WorkProfileMode.EXTERNAL_WORK_PROFILE -> {
                Text(
                    text = "Android는 기기당 직장 프로필을 1개만 허용해요. 현재 직장 공간의 앱은 아래에서 바로 실행할 수 있으며, MultiClone 소유로 새로 만들려면 시스템 설정에서 기존 직장 프로필을 먼저 해제해야 해요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (state.hasWorkPlayStore) {
                    TossPrimaryButton(
                        text = "직장 공간 Play Store 열기",
                        onClick = onOpenWorkPlayStore
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                TossSecondaryButton(
                    text = "시스템 직장 프로필 설정 열기",
                    onClick = onOpenWorkProfileSettings,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
