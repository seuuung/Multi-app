package com.multiclone.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiclone.app.data.local.ClonedAppEntity
import com.multiclone.app.domain.model.WebProfile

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
    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "MultiClone",
                    fontWeight = FontWeight.Bold
                )
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                DashboardSummaryCard(
                    clonedAppCount = clonedApps.size,
                    webProfileCount = webProfiles.size,
                    isMultiProfileSupported = isMultiProfileSupported,
                    onNavigateToAppClone = onNavigateToAppClone,
                    onNavigateToWebContainer = onNavigateToWebContainer
                )
            }

            item {
                SectionHeader(
                    title = "다중 계정 웹 프로필 (${webProfiles.size})",
                    actionLabel = "추가",
                    onAction = onNavigateToWebContainer
                )
            }

            if (webProfiles.isEmpty()) {
                item {
                    EmptySectionCard(
                        message = "생성된 웹 프로필이 없습니다. SNS나 업무용 웹 서비스를 독립된 세션으로 여러 개 추가할 수 있습니다.",
                        buttonLabel = "웹 프로필 만들기",
                        onClick = onNavigateToWebContainer
                    )
                }
            } else {
                items(webProfiles, key = { "web_${it.id}" }) { profile ->
                    WebProfileQuickCard(
                        profile = profile,
                        onOpen = { onOpenWebProfile(profile) },
                        onPin = { onPinWebShortcut(profile) },
                        onDelete = { onDeleteWebProfile(profile) }
                    )
                }
            }

            item {
                SectionHeader(
                    title = "복제된 Android 앱 (${clonedApps.size})",
                    actionLabel = "앱 복제",
                    onAction = onNavigateToAppClone
                )
            }

            if (clonedApps.isEmpty()) {
                item {
                    EmptySectionCard(
                        message = "복제 설치된 Android 앱이 없습니다. 설치된 일반 유틸리티·업무 앱을 APK 리패키징 방식으로 복제할 수 있습니다.",
                        buttonLabel = "앱 복제 시작",
                        onClick = onNavigateToAppClone
                    )
                }
            } else {
                items(clonedApps, key = { "app_${it.id}" }) { cloned ->
                    val installed = isCloneInstalled(cloned.targetPackageName)
                    ClonedAppCard(
                        cloned = cloned,
                        isInstalled = installed,
                        onLaunch = { onLaunchClonedApp(cloned.targetPackageName) },
                        onUninstall = { onUninstallClonedApp(cloned.targetPackageName) },
                        onRemoveRecord = { onRemoveClonedRecord(cloned.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardSummaryCard(
    clonedAppCount: Int,
    webProfileCount: Int,
    isMultiProfileSupported: Boolean,
    onNavigateToAppClone: () -> Unit,
    onNavigateToWebContainer: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "하이브리드 멀티 앱 환경",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "복제된 APK 앱 ${clonedAppCount}개 · 독립 웹 프로필 ${webProfileCount}개",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isMultiProfileSupported) {
                    "WebView MULTI_PROFILE 지원됨 (웹 프로필별 쿠키·세션 독립 격리)"
                } else {
                    "기기 WebView 업데이트 필요 (MULTI_PROFILE 미지원)"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onNavigateToAppClone,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("앱 복제")
                }
                FilledTonalButton(
                    onClick = onNavigateToWebContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("웹 프로필")
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        AssistChip(
            onClick = onAction,
            label = { Text(actionLabel) },
            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
        )
    }
}

@Composable
private fun EmptySectionCard(
    message: String,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onClick) {
                Text(buttonLabel)
            }
        }
    }
}

@Composable
private fun WebProfileQuickCard(
    profile: WebProfile,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(profile.accentColorHex)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = profile.displayName.firstOrNull()?.uppercase() ?: "W",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = profile.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onOpen) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "열기")
            }
            IconButton(onClick = onPin) {
                Icon(Icons.Default.PushPin, contentDescription = "홈 화면 고정")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "삭제")
            }
        }
    }
}

@Composable
private fun ClonedAppCard(
    cloned: ClonedAppEntity,
    isInstalled: Boolean,
    onLaunch: () -> Unit,
    onUninstall: () -> Unit,
    onRemoveRecord: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cloned.targetAppName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = cloned.targetPackageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "원본: ${cloned.sourceAppName} (${cloned.versionName}) · ${if (isInstalled) "설치됨" else "기기에 없음"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isInstalled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isInstalled) {
                    Button(onClick = onLaunch) {
                        Text("실행")
                    }
                    OutlinedButton(onClick = onUninstall) {
                        Text("앱 삭제")
                    }
                } else {
                    OutlinedButton(onClick = onRemoveRecord) {
                        Text("기록 삭제")
                    }
                }
            }
        }
    }
}
