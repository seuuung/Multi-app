package com.multiclone.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.multiclone.app.domain.model.UpdateStatus
import com.multiclone.app.domain.model.UpdateUiState
import com.multiclone.app.ui.viewmodel.SettingsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    settingsState: SettingsState,
    updateState: UpdateUiState,
    onOpenInstallPermissionSettings: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onSaveRepoSlug: (String) -> Unit,
    onSaveGitHubToken: (String) -> Unit,
    onClearGitHubToken: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onRegenerateSigningKey: () -> Unit,
    onClearWorkCache: () -> Unit,
    onRefresh: () -> Unit
) {
    var showRegenerateConfirm by remember { mutableStateOf(false) }
    var repoSlugInput by remember { mutableStateOf(updateState.repoSlug) }
    var tokenInput by remember { mutableStateOf("") }

    LaunchedEffect(updateState.repoSlug) {
        repoSlugInput = updateState.repoSlug
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("환경 점검 및 설정", fontWeight = FontWeight.Bold) },
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "새로고침")
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GitHubUpdateSettingsCard(
                    updateState = updateState,
                    repoSlugInput = repoSlugInput,
                    tokenInput = tokenInput,
                    onRepoSlugChange = { repoSlugInput = it },
                    onTokenChange = { tokenInput = it },
                    onSaveRepoSlug = { onSaveRepoSlug(repoSlugInput) },
                    onSaveToken = {
                        onSaveGitHubToken(tokenInput)
                        tokenInput = ""
                    },
                    onClearToken = onClearGitHubToken,
                    onToggleAutoCheck = onToggleAutoCheck,
                    onCheckForUpdates = onCheckForUpdates,
                    onOpenUpdateDialog = onOpenUpdateDialog
                )
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "APK 설치 권한",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (settingsState.canInstallPackages) {
                                "상태: 허용됨 (복제 APK 및 앱 업데이트 설치 가능)"
                            } else {
                                "상태: 미허용 ('알 수 없는 앱 설치' 권한이 필요합니다)"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (settingsState.canInstallPackages) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(onClick = onOpenInstallPermissionSettings) {
                            Text("시스템 권한 설정 열기")
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "WebView 다중 프로필 엔진",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "MULTI_PROFILE 지원 여부: ${if (settingsState.isMultiProfileSupported) "지원됨" else "미지원"}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "WebView 활성 프로필 수: ${settingsState.activeWebProfileCount}개",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "로컬 APK 서명 키 (v1/v2/v3)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "SHA-256 인증서 지문",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = settingsState.signingFingerprint,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showRegenerateConfirm = true }) {
                                Text("서명 키 재생성")
                            }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "임시 복제·업데이트 작업 캐시",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "중단된 APK 추출·재패키징 및 다운로드된 업데이트 임시 파일을 정리합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(onClick = onClearWorkCache) {
                            Text("작업 캐시 정리")
                        }
                    }
                }
            }
        }
    }

    if (showRegenerateConfirm) {
        AlertDialog(
            onDismissRequest = { showRegenerateConfirm = false },
            title = { Text("서명 키를 재생성할까요?") },
            text = {
                Text("새 서명 키를 생성하면 이전에 복제한 앱을 같은 패키지명으로 덮어쓰기 업데이트할 수 없게 됩니다. 계속 진행하시겠습니까?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRegenerateConfirm = false
                        onRegenerateSigningKey()
                    }
                ) {
                    Text("재생성")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRegenerateConfirm = false }) {
                    Text("취소")
                }
            }
        )
    }
}

@Composable
private fun GitHubUpdateSettingsCard(
    updateState: UpdateUiState,
    repoSlugInput: String,
    tokenInput: String,
    onRepoSlugChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onSaveRepoSlug: () -> Unit,
    onSaveToken: () -> Unit,
    onClearToken: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    val isBusy = updateState.status == UpdateStatus.CHECKING ||
        updateState.status == UpdateStatus.DOWNLOADING

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "GitHub 자동 업데이트",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "현재 버전: v${updateState.currentVersionName}",
                style = MaterialTheme.typography.bodyMedium
            )

            if (updateState.statusMessage.isNotBlank()) {
                Text(
                    text = updateState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (updateState.status == UpdateStatus.ERROR) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }

            if (updateState.status == UpdateStatus.DOWNLOADING) {
                LinearProgressIndicator(
                    progress = { updateState.downloadProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!updateState.errorMessage.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        text = updateState.errorMessage,
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCheckForUpdates,
                    enabled = !isBusy
                ) {
                    Text(if (updateState.status == UpdateStatus.CHECKING) "확인 중..." else "업데이트 확인")
                }
                if (updateState.latestRelease != null &&
                    updateState.status in setOf(UpdateStatus.UPDATE_AVAILABLE, UpdateStatus.ERROR)
                ) {
                    OutlinedButton(onClick = onOpenUpdateDialog) {
                        Text("${updateState.latestRelease.tagName} 설치")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("앱 시작 시 자동 업데이트 확인", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "새 GitHub 릴리스가 있으면 안내 창을 띄웁니다.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = updateState.autoCheckOnStartup,
                    onCheckedChange = onToggleAutoCheck
                )
            }

            HorizontalDivider()

            OutlinedTextField(
                value = repoSlugInput,
                onValueChange = onRepoSlugChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("GitHub 저장소 (owner/repo)") },
                singleLine = true
            )
            OutlinedButton(
                onClick = onSaveRepoSlug,
                enabled = repoSlugInput.trim().isNotBlank() && repoSlugInput.trim() != updateState.repoSlug
            ) {
                Text("저장소 경로 저장")
            }

            HorizontalDivider()

            Text(
                text = "비공개 저장소 토큰 (Fine-grained PAT)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (updateState.hasTokenConfigured) {
                    "저장 상태: 암호화 저장됨 (${updateState.tokenPreview})"
                } else {
                    "저장 상태: 미설정 (공개 저장소는 토큰 없이 사용 가능, 비공개 저장소는 Contents: Read-only 권한 토큰 필요)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = tokenInput,
                onValueChange = onTokenChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("GitHub Personal Access Token 입력") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                supportingText = {
                    Text("Android Keystore(AES-256-GCM)로 기기 내부에만 암호화 저장됩니다.")
                }
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSaveToken,
                    enabled = tokenInput.isNotBlank()
                ) {
                    Text("토큰 암호화 저장")
                }
                if (updateState.hasTokenConfigured) {
                    OutlinedButton(onClick = onClearToken) {
                        Text("토큰 삭제")
                    }
                }
            }
        }
    }
}
