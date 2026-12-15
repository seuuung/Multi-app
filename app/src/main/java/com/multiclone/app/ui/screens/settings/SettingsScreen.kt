package com.multiclone.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.multiclone.app.engine.network.NetworkPrivacyConfig
import com.multiclone.app.engine.network.NetworkPrivacyMode
import com.multiclone.app.engine.network.NetworkPrivacyUiState
import com.multiclone.app.engine.network.RemoteProxyType
import com.multiclone.app.engine.network.TlsSplitStrategy
import com.multiclone.app.engine.security.PrivacyPreferences
import com.multiclone.app.engine.web.adblock.AdBlockUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.multiclone.app.ui.components.AppleChevron
import com.multiclone.app.ui.components.AppleGroupedSurface
import com.multiclone.app.ui.components.AppleLargeHeader
import com.multiclone.app.ui.components.AppleSegmentedControl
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
    networkPrivacyState: NetworkPrivacyUiState,
    onOpenInstallPermissionSettings: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onSaveRepoSlug: (String) -> Unit,
    onSaveGitHubToken: (String) -> Unit,
    onClearGitHubToken: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onToggleSecureWindow: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleBlockThirdPartyCookies: (Boolean) -> Unit,
    onToggleBlockExternalWebDownloads: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onUpdateAdBlockFilters: () -> Unit,
    onRemoveAdBlockAllowlistHost: (String) -> Unit,
    onToggleNetworkPrivacy: (Boolean) -> Unit,
    onSaveNetworkPrivacyConfig: (NetworkPrivacyConfig, String?, Boolean) -> Unit,
    onClearNetworkPrivacyLogs: () -> Unit,
    onRegenerateSigningKey: () -> Unit,
    onClearWorkCache: () -> Unit,
    onRefresh: () -> Unit
) {
    var showGitHubConfigSheet by remember { mutableStateOf(false) }
    var showSigningKeySheet by remember { mutableStateOf(false) }
    var showAdBlockAllowlistSheet by remember { mutableStateOf(false) }
    var showNetworkPrivacyConfigSheet by remember { mutableStateOf(false) }
    var showNetworkDebugLogSheet by remember { mutableStateOf(false) }
    var repoSlugInput by remember { mutableStateOf(updateState.repoSlug) }
    var tokenInput by remember { mutableStateOf("") }

    LaunchedEffect(updateState.repoSlug) {
        repoSlugInput = updateState.repoSlug
    }

    val isUpdateBusy = updateState.status == UpdateStatus.CHECKING ||
        updateState.status == UpdateStatus.DOWNLOADING

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = statusTop + 6.dp, bottom = navBottom + 102.dp),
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

        // 섹션 4: 네트워크 프라이버시 (DoH · TLS SNI 분할 · 선택적 원격 프록시)
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = "네트워크 프라이버시",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))

                val npConfig = networkPrivacyState.config
                val modeSummary = when (npConfig.mode) {
                    NetworkPrivacyMode.DOH_SPLIT -> {
                        val splitText = if (npConfig.splitStrategy == TlsSplitStrategy.TLS_RECORD) {
                            "TLS 레코드 분할"
                        } else {
                            "TCP SNI 분할"
                        }
                        "DoH + $splitText"
                    }
                    NetworkPrivacyMode.REMOTE_PROXY -> {
                        val typeText = if (npConfig.remoteProxyType == RemoteProxyType.SOCKS5) "SOCKS5" else "HTTP"
                        if (npConfig.remoteProxyHost.isNotBlank()) {
                            "$typeText · ${npConfig.remoteProxyHost}:${npConfig.remoteProxyPort}"
                        } else {
                            "$typeText 원격 프록시 미설정"
                        }
                    }
                    NetworkPrivacyMode.OFF -> "직접 연결"
                }

                AppleGroupedSurface {
                    SettingsSwitchRow(
                        title = "암호화 DNS · 연결 보호 모드",
                        subtitle = networkPrivacyState.lastError ?: networkPrivacyState.statusMessage,
                        checked = npConfig.enabled,
                        onCheckedChange = onToggleNetworkPrivacy
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsListRow(
                        title = "연결 방식 및 서버 설정",
                        subtitle = modeSummary,
                        trailingValue = if (networkPrivacyState.isProxyOverrideSupported) "설정" else "미지원",
                        trailingColor = if (networkPrivacyState.isProxyOverrideSupported) {
                            AppTheme.colors.accent
                        } else {
                            AppTheme.colors.danger
                        },
                        showChevron = true,
                        onClick = { showNetworkPrivacyConfigSheet = true }
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsListRow(
                        title = "연결 디버그 로그",
                        subtitle = if (npConfig.debugLoggingEnabled) {
                            "적용 모드·해석 IP·분할 여부 기록 중"
                        } else {
                            "디버그 로깅 꺼짐 (설정에서 켤 수 있어요)"
                        },
                        trailingValue = "${networkPrivacyState.debugLogs.size}건",
                        trailingColor = AppTheme.colors.textSecondary,
                        showChevron = true,
                        onClick = { showNetworkDebugLogSheet = true }
                    )
                }
            }
        }

        // 섹션 5: 프라이버시 · 보안 및 저장 공간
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
                    SettingsSwitchRow(
                        title = "서드파티 쿠키 차단",
                        subtitle = "교차 사이트 추적 쿠키 차단 · 일부 외부 로그인이 안 되면 끌 수 있어요",
                        checked = privacyPreferences.blockThirdPartyCookies,
                        onCheckedChange = onToggleBlockThirdPartyCookies
                    )
                    TossHairlineDivider(startIndent = 20.dp)
                    SettingsSwitchRow(
                        title = "웹 외부 다운로드 차단",
                        subtitle = "공용 다운로드 폴더·시스템 기록에 남지 않게 차단 · 숨김 프로필은 항상 차단",
                        checked = privacyPreferences.blockExternalWebDownloads,
                        onCheckedChange = onToggleBlockExternalWebDownloads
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

    // 네트워크 프라이버시 상세 설정 바텀시트
    if (showNetworkPrivacyConfigSheet) {
        val currentCfg = networkPrivacyState.config
        var editMode by remember(currentCfg) { mutableStateOf(currentCfg.mode) }
        var editDohUrl by remember(currentCfg) { mutableStateOf(currentCfg.dohServerUrl) }
        var editSplitStrategy by remember(currentCfg) { mutableStateOf(currentCfg.splitStrategy) }
        var editProxyType by remember(currentCfg) { mutableStateOf(currentCfg.remoteProxyType) }
        var editProxyHost by remember(currentCfg) { mutableStateOf(currentCfg.remoteProxyHost) }
        var editProxyPort by remember(currentCfg) { mutableStateOf(currentCfg.remoteProxyPort.toString()) }
        var editProxyUser by remember(currentCfg) { mutableStateOf(currentCfg.remoteProxyUsername) }
        var editProxyPassword by remember(currentCfg) { mutableStateOf("") }
        var editFallbackDirect by remember(currentCfg) { mutableStateOf(currentCfg.fallbackToDirectOnError) }
        var editBlockWebRtc by remember(currentCfg) { mutableStateOf(currentCfg.blockWebRtcInRemoteMode) }
        var editDebugLog by remember(currentCfg) { mutableStateOf(currentCfg.debugLoggingEnabled) }

        ModalBottomSheet(
            onDismissRequest = { showNetworkPrivacyConfigSheet = false },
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
                    text = "네트워크 프라이버시 설정",
                    style = MaterialTheme.typography.titleLarge,
                    color = AppTheme.colors.textPrimary
                )

                AppleSegmentedControl(
                    options = listOf("DoH + SNI 분할", "원격 프록시"),
                    selectedIndex = if (editMode == NetworkPrivacyMode.REMOTE_PROXY) 1 else 0,
                    onSelected = { idx ->
                        editMode = if (idx == 1) NetworkPrivacyMode.REMOTE_PROXY else NetworkPrivacyMode.DOH_SPLIT
                    }
                )

                TossTextField(
                    label = "DoH 서버 주소 (RFC 8484)",
                    value = editDohUrl,
                    onValueChange = { editDohUrl = it },
                    placeholder = NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL,
                    helperText = "https:// 표준 DoH 엔드포인트를 입력하거나 아래 기본 서버를 선택하세요."
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Cloudflare" to NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL,
                        "Google" to NetworkPrivacyConfig.GOOGLE_DOH_SERVER_URL,
                        "AdGuard" to NetworkPrivacyConfig.ADGUARD_DOH_SERVER_URL
                    ).forEach { (label, url) ->
                        val selected = editDohUrl.trim().equals(url, ignoreCase = true)
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) AppTheme.colors.accent else AppTheme.colors.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) AppTheme.colors.accentTint else AppTheme.colors.inputBackground
                                )
                                .clickable { editDohUrl = url }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                if (editMode == NetworkPrivacyMode.DOH_SPLIT) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "TLS ClientHello 분할 방식",
                            style = MaterialTheme.typography.labelLarge,
                            color = AppTheme.colors.textSecondary
                        )
                        AppleSegmentedControl(
                            options = listOf("TCP 세그먼트 분할", "TLS 레코드 분할"),
                            selectedIndex = if (editSplitStrategy == TlsSplitStrategy.TLS_RECORD) 1 else 0,
                            onSelected = { idx ->
                                editSplitStrategy = if (idx == 1) {
                                    TlsSplitStrategy.TLS_RECORD
                                } else {
                                    TlsSplitStrategy.TCP_SEGMENT
                                }
                            }
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppleSegmentedControl(
                            options = listOf("HTTP CONNECT", "SOCKS5"),
                            selectedIndex = if (editProxyType == RemoteProxyType.SOCKS5) 1 else 0,
                            onSelected = { idx ->
                                editProxyType = if (idx == 1) RemoteProxyType.SOCKS5 else RemoteProxyType.HTTP_CONNECT
                            }
                        )
                        TossTextField(
                            label = "원격 프록시 호스트",
                            value = editProxyHost,
                            onValueChange = { editProxyHost = it },
                            placeholder = "예: proxy.example.com 또는 IP"
                        )
                        TossTextField(
                            label = "포트",
                            value = editProxyPort,
                            onValueChange = { editProxyPort = it.filter { ch -> ch.isDigit() }.take(5) },
                            placeholder = "8080"
                        )
                        TossTextField(
                            label = "사용자명 (선택)",
                            value = editProxyUser,
                            onValueChange = { editProxyUser = it },
                            placeholder = "인증 필요 시 입력"
                        )
                        TossTextField(
                            label = "비밀번호 (선택 · Keystore 암호화)",
                            value = editProxyPassword,
                            onValueChange = { editProxyPassword = it },
                            placeholder = if (currentCfg.hasRemoteProxyPassword) {
                                "저장됨 · 변경 시 새로 입력"
                            } else {
                                "인증 필요 시 입력"
                            },
                            isPassword = true
                        )
                        if (currentCfg.hasRemoteProxyPassword) {
                            TossSecondaryButton(
                                text = "저장된 프록시 비밀번호 삭제",
                                tintColor = AppTheme.colors.dangerTint,
                                textColor = AppTheme.colors.danger,
                                onClick = {
                                    onSaveNetworkPrivacyConfig(currentCfg, null, true)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        SettingsSwitchRow(
                            title = "WebRTC IP 노출 제한 (최선 보호)",
                            subtitle = "원격 프록시 사용 시 페이지 내 RTCPeerConnection을 제한해요",
                            checked = editBlockWebRtc,
                            onCheckedChange = { editBlockWebRtc = it }
                        )
                    }
                }

                SettingsSwitchRow(
                    title = "연결 실패 시 직접 연결 폴백",
                    subtitle = "DoH·프록시 장애 시 일반 연결로 전환해요 (원격 IP 보호 시 OFF 권장)",
                    checked = editFallbackDirect,
                    onCheckedChange = { editFallbackDirect = it }
                )

                SettingsSwitchRow(
                    title = "디버그 연결 로그 기록",
                    subtitle = "실제 적용된 모드·해석 IP·분할/ECH 여부를 기록해요",
                    checked = editDebugLog,
                    onCheckedChange = { editDebugLog = it }
                )

                TossPrimaryButton(
                    text = "설정 저장 및 적용",
                    onClick = {
                        val parsedPort = editProxyPort.toIntOrNull()?.coerceIn(1, 65535) ?: 8080
                        val normalizedDoh = editDohUrl.trim()
                            .takeIf { it.startsWith("https://", ignoreCase = true) }
                            ?: NetworkPrivacyConfig.DEFAULT_DOH_SERVER_URL
                        onSaveNetworkPrivacyConfig(
                            currentCfg.copy(
                                mode = editMode,
                                dohServerUrl = normalizedDoh,
                                splitStrategy = editSplitStrategy,
                                remoteProxyType = editProxyType,
                                remoteProxyHost = editProxyHost.trim(),
                                remoteProxyPort = parsedPort,
                                remoteProxyUsername = editProxyUser.trim(),
                                fallbackToDirectOnError = editFallbackDirect,
                                blockWebRtcInRemoteMode = editBlockWebRtc,
                                debugLoggingEnabled = editDebugLog
                            ),
                            editProxyPassword.takeIf { it.isNotEmpty() },
                            false
                        )
                        showNetworkPrivacyConfigSheet = false
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    // 네트워크 디버그 연결 로그 바텀시트
    if (showNetworkDebugLogSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNetworkDebugLogSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AppTheme.colors.glassSheet,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { AppleSheetHandle() }
        ) {
            val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "네트워크 디버그 로그",
                        style = MaterialTheme.typography.titleLarge,
                        color = AppTheme.colors.textPrimary
                    )
                    if (networkPrivacyState.debugLogs.isNotEmpty()) {
                        TextButton(onClick = onClearNetworkPrivacyLogs) {
                            Text(
                                text = "비우기",
                                style = MaterialTheme.typography.labelLarge,
                                color = AppTheme.colors.danger
                            )
                        }
                    }
                }

                if (networkPrivacyState.debugLogs.isEmpty()) {
                    Text(
                        text = "기록된 로그가 없어요. 설정에서 '디버그 연결 로그 기록'을 켜고 웹 프로필에 접속하면 적용된 모드와 분할 여부가 표시돼요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppTheme.colors.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppTheme.colors.inputBackground)
                            .padding(14.dp)
                    )
                } else {
                    AppleGroupedSurface {
                        networkPrivacyState.debugLogs.take(30).forEachIndexed { idx, entry ->
                            if (idx > 0) TossHairlineDivider(startIndent = 14.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "[${timeFmt.format(Date(entry.timestampMillis))}] ${entry.modeLabel} · ${entry.targetHost}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (entry.isError) AppTheme.colors.danger else AppTheme.colors.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppTheme.colors.textSecondary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    // 예외 허용 사이트 관리 바텀시트
    if (showAdBlockAllowlistSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAdBlockAllowlistSheet = false },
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
