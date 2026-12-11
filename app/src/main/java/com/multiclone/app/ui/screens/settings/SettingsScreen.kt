package com.multiclone.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiclone.app.domain.model.UpdateStatus
import com.multiclone.app.domain.model.UpdateUiState
import com.multiclone.app.engine.security.PrivacyPreferences
import com.multiclone.app.engine.web.adblock.AdBlockUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.multiclone.app.ui.components.AppleChevron
import com.multiclone.app.ui.components.AppleGroupedSurface
import com.multiclone.app.ui.components.AppleLargeHeader
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.TossHairlineDivider
import com.multiclone.app.ui.components.TossPrimaryButton
import com.multiclone.app.ui.components.TossSecondaryButton
import com.multiclone.app.ui.components.TossSectionCard
import com.multiclone.app.ui.components.TossTextField
import com.multiclone.app.ui.theme.AppTheme
import com.multiclone.app.ui.viewmodel.SettingsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    settingsState: SettingsState,
    updateState: UpdateUiState,
    privacyPreferences: PrivacyPreferences,
    adBlockState: AdBlockUiState,
    onOpenInstallPermissionSettings: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onSaveRepoSlug: (String) -> Unit,
    onSaveGitHubToken: (String) -> Unit,
    onClearGitHubToken: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onToggleSecureWindow: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onUpdateAdBlockFilters: () -> Unit,
    onRemoveAdBlockAllowlistHost: (String) -> Unit,
    onRegenerateSigningKey: () -> Unit,
    onClearWorkCache: () -> Unit,
    onRefresh: () -> Unit
) {
    var showGitHubConfigSheet by remember { mutableStateOf(false) }
    var showSigningKeySheet by remember { mutableStateOf(false) }
    var showAdBlockAllowlistSheet by remember { mutableStateOf(false) }
    var repoSlugInput by remember { mutableStateOf(updateState.repoSlug) }
    var tokenInput by remember { mutableStateOf("") }

    LaunchedEffect(updateState.repoSlug) {
        repoSlugInput = updateState.repoSlug
    }

    val isUpdateBusy = updateState.status == UpdateStatus.CHECKING ||
        updateState.status == UpdateStatus.DOWNLOADING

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
                title = "설정",
                subtitle = "앱 업데이트와 기기 권한 상태를 관리해요",
                trailing = {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "새로고침",
                            tint = AppTheme.colors.textSecondary
                        )
                    }
                }
            )
        }

        // 섹션 1: GitHub 자동 업데이트
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "업데이트",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))

                TossSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MultiClone v${updateState.currentVersionName}",
                                style = MaterialTheme.typography.titleLarge,
                                color = AppTheme.colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = updateState.statusMessage.ifBlank {
                                    "GitHub Releases에서 새 버전을 확인해요"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (updateState.status == UpdateStatus.ERROR) {
                                    AppTheme.colors.danger
                                } else {
                                    AppTheme.colors.textSecondary
                                }
                            )
                        }
                    }

                    if (updateState.status == UpdateStatus.DOWNLOADING) {
                        Spacer(modifier = Modifier.height(12.dp))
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

                    if (!updateState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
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

                    Spacer(modifier = Modifier.height(16.dp))

                    val hasInstallableRelease = updateState.latestRelease != null &&
                        updateState.status in setOf(UpdateStatus.UPDATE_AVAILABLE, UpdateStatus.ERROR)

                    if (hasInstallableRelease) {
                        TossPrimaryButton(
                            text = "${updateState.latestRelease?.tagName} 업데이트 설치하기",
                            onClick = onOpenUpdateDialog
                        )
                    } else {
                        TossPrimaryButton(
                            text = if (updateState.status == UpdateStatus.CHECKING) {
                                "최신 버전 확인 중..."
                            } else {
                                "업데이트 확인"
                            },
                            enabled = !isUpdateBusy,
                            onClick = onCheckForUpdates
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    TossHairlineDivider()

                    // 시작 시 자동 확인 스위치
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "시작 시 자동 확인",
                                style = MaterialTheme.typography.titleMedium,
                                color = AppTheme.colors.textPrimary
                            )
                            Text(
                                text = "새 릴리스가 있으면 바로 안내해 드려요",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = updateState.autoCheckOnStartup,
                            onCheckedChange = onToggleAutoCheck,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AppTheme.colors.accent
                            )
                        )
                    }

                    TossHairlineDivider()

                    // 저장소 및 비공개 토큰 설정 진입 행
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                repoSlugInput = updateState.repoSlug
                                tokenInput = ""
                                showGitHubConfigSheet = true
                            }
                            .padding(top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "저장소 및 비공개 토큰",
                                style = MaterialTheme.typography.titleMedium,
                                color = AppTheme.colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (updateState.hasTokenConfigured) {
                                    "${updateState.repoSlug} · 토큰 암호화됨"
                                } else {
                                    "${updateState.repoSlug} · 공개 저장소 모드"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AppleChevron()
                    }
                }
            }
        }

        // 섹션 2: 기기 권한 및 엔진 상태
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "기기 및 엔진",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))

                AppleGroupedSurface {
                    SettingsListRow(
                        title = "알 수 없는 앱 설치 권한",
                        subtitle = "복제 APK 및 앱 업데이트 설치에 필요해요",
                        trailingValue = if (settingsState.canInstallPackages) "허용됨" else "미허용",
                        trailingColor = if (settingsState.canInstallPackages) {
                            AppTheme.colors.success
                        } else {
                            AppTheme.colors.danger
                        },
                        showChevron = true,
                        onClick = onOpenInstallPermissionSettings
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsListRow(
                        title = "WebView 다중 프로필",
                        subtitle = "활성 격리 세션 ${settingsState.activeWebProfileCount}개",
                        trailingValue = if (settingsState.isMultiProfileSupported) "지원됨" else "미지원",
                        trailingColor = if (settingsState.isMultiProfileSupported) {
                            AppTheme.colors.success
                        } else {
                            AppTheme.colors.danger
                        },
                        showChevron = false,
                        onClick = null
                    )
                }
            }
        }

        // 섹션 3: 웹 광고 차단
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "웹 광고 차단",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))

                val lastUpdatedText = remember(adBlockState.lastUpdatedMillis) {
                    if (adBlockState.lastUpdatedMillis > 0L) {
                        SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
                            .format(Date(adBlockState.lastUpdatedMillis))
                    } else {
                        null
                    }
                }
                val filterSubtitle = buildString {
                    append("도메인 규칙 %,d개 적용".format(adBlockState.totalRuleCount))
                    if (lastUpdatedText != null) {
                        append(" · 최근 갱신 $lastUpdatedText")
                    } else {
                        append(" · AdGuard DNS / List-KR 지원")
                    }
                }

                AppleGroupedSurface {
                    SettingsSwitchRow(
                        title = "웹 컨테이너 광고 차단",
                        subtitle = "웹 프로필 내 광고·추적기 요청을 차단해요",
                        checked = adBlockState.enabled,
                        onCheckedChange = onToggleAdBlock
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsListRow(
                        title = "공개 필터 목록 업데이트",
                        subtitle = if (adBlockState.isUpdating) {
                            "AdGuard DNS · List-KR 필터를 내려받는 중..."
                        } else {
                            filterSubtitle
                        },
                        trailingValue = if (adBlockState.isUpdating) "진행 중" else "업데이트",
                        trailingColor = if (adBlockState.isUpdating) {
                            AppTheme.colors.textTertiary
                        } else {
                            AppTheme.colors.accent
                        },
                        showChevron = !adBlockState.isUpdating,
                        onClick = if (adBlockState.isUpdating) null else onUpdateAdBlockFilters
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsListRow(
                        title = "예외 허용 사이트",
                        subtitle = "광고 차단을 꺼 둔 사이트 목록을 관리해요",
                        trailingValue = "${adBlockState.allowlistedHosts.size}개",
                        trailingColor = AppTheme.colors.textSecondary,
                        showChevron = true,
                        onClick = { showAdBlockAllowlistSheet = true }
                    )
                }
            }
        }

        // 섹션 4: 프라이버시 · 보안 및 저장 공간
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "보안 및 프라이버시",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))

                AppleGroupedSurface {
                    SettingsSwitchRow(
                        title = "창 보호 (화면 가리기)",
                        subtitle = "최근 앱 미리보기 가림 및 스크린샷·화면 녹화 차단",
                        checked = privacyPreferences.secureWindowEnabled,
                        onCheckedChange = onToggleSecureWindow
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsSwitchRow(
                        title = "지문 · 생체인증 앱 잠금",
                        subtitle = "앱 및 홈 바로가기 웹 창 열기 시 본인 확인 필요",
                        checked = privacyPreferences.biometricLockEnabled,
                        onCheckedChange = onToggleBiometricLock
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsListRow(
                        title = "로컬 APK 복제 서명 키",
                        subtitle = "SHA-256 지문 확인 및 재생성",
                        trailingValue = "v1·v2·v3",
                        trailingColor = AppTheme.colors.textSecondary,
                        showChevron = true,
                        onClick = { showSigningKeySheet = true }
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsListRow(
                        title = "임시 작업 캐시 정리",
                        subtitle = "복제·업데이트 중 남은 임시 파일 삭제",
                        trailingValue = "정리",
                        trailingColor = AppTheme.colors.accent,
                        showChevron = true,
                        onClick = onClearWorkCache
                    )
                }
            }
        }
    }

    // GitHub 저장소 & 비공개 PAT 암호화 바텀시트
    if (showGitHubConfigSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGitHubConfigSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.surface,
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
                    text = "GitHub 저장소 및 토큰",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )

                TossTextField(
                    label = "저장소 경로 (owner/repo)",
                    value = repoSlugInput,
                    onValueChange = { repoSlugInput = it },
                    placeholder = "seuuung/Multi-app"
                )

                TossTextField(
                    label = "비공개 저장소 토큰 (Fine-grained PAT)",
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    placeholder = if (updateState.hasTokenConfigured) {
                        "저장됨 (${updateState.tokenPreview}) · 변경 시 새로 입력"
                    } else {
                        "github_pat_..."
                    },
                    helperText = "Contents: Read-only 권한만 필요하며 Android Keystore로 기기 내부에만 암호화 저장돼요.",
                    isPassword = true
                )

                TossPrimaryButton(
                    text = "저장하기",
                    onClick = {
                        if (repoSlugInput.trim().isNotBlank() && repoSlugInput.trim() != updateState.repoSlug) {
                            onSaveRepoSlug(repoSlugInput.trim())
                        }
                        if (tokenInput.isNotBlank()) {
                            onSaveGitHubToken(tokenInput)
                        }
                        showGitHubConfigSheet = false
                    }
                )

                if (updateState.hasTokenConfigured) {
                    TossSecondaryButton(
                        text = "저장된 토큰 삭제",
                        tintColor = AppTheme.colors.dangerTint,
                        textColor = AppTheme.colors.danger,
                        onClick = {
                            onClearGitHubToken()
                            showGitHubConfigSheet = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    // 예외 허용 사이트 관리 바텀시트
    if (showAdBlockAllowlistSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAdBlockAllowlistSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { AppleSheetHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "예외 허용 사이트",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )
                Text(
                    text = "웹 프로필 상단의 방패 아이콘에서 사이트별로 광고 차단을 끌 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )

                if (adBlockState.allowlistedHosts.isEmpty()) {
                    Text(
                        text = "예외로 등록된 사이트가 없어요.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = AppTheme.colors.textTertiary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppTheme.colors.inputBackground)
                            .padding(16.dp)
                    )
                } else {
                    AppleGroupedSurface {
                        adBlockState.allowlistedHosts.forEachIndexed { index, host ->
                            if (index > 0) {
                                TossHairlineDivider(startIndent = 16.dp)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = host,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = AppTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onRemoveAdBlockAllowlistHost(host) }) {
                                    Text(
                                        text = "해제",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AppTheme.colors.danger
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    // 로컬 서명 키 정보 & 재생성 바텀시트
    if (showSigningKeySheet) {
        ModalBottomSheet(
            onDismissRequest = { showSigningKeySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.surface,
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
                    text = "로컬 APK 복제 서명 키",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )
                Text(
                    text = "이 기기에서 복제한 앱에 서명할 때 사용하는 자체 RSA 2048비트 키입니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AppTheme.colors.inputBackground)
                        .padding(14.dp)
                ) {
                    Text(
                        text = "SHA-256 인증서 지문",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppTheme.colors.textTertiary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = settingsState.signingFingerprint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textPrimary
                    )
                }
                Text(
                    text = "키를 재생성하면 기존에 복제 설치한 앱을 같은 패키지명으로 덮어쓰기 업데이트할 수 없게 돼요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.danger
                )
                TossPrimaryButton(
                    text = "서명 키 새로 만들기",
                    containerColor = AppTheme.colors.danger,
                    onClick = {
                        showSigningKeySheet = false
                        onRegenerateSigningKey()
                    }
                )
                TossSecondaryButton(
                    text = "닫기",
                    onClick = { showSigningKeySheet = false },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = AppTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AppTheme.colors.accent
            )
        )
    }
}

@Composable
private fun SettingsListRow(
    title: String,
    subtitle: String,
    trailingValue: String,
    trailingColor: Color,
    showChevron: Boolean,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = AppTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = trailingValue,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = trailingColor
        )
        if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            AppleChevron()
        }
    }
}
