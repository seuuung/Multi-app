package com.multiclone.app.ui.screens.appclone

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import com.multiclone.app.domain.model.CompatibilityLevel
import com.multiclone.app.domain.model.CompatibilityReport
import com.multiclone.app.domain.model.InstalledAppInfo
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
    onRefresh: () -> Unit,
    onToggleSystemApps: (Boolean) -> Unit,
    onSelectApp: (InstalledAppInfo) -> Unit,
    onUpdateTargetName: (String) -> Unit,
    onUpdateTargetPackage: (String) -> Unit,
    onStartClone: () -> Unit,
    onDismissDraft: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredApps = remember(apps, searchQuery) {
        if (searchQuery.isBlank()) {
            apps
        } else {
            val q = searchQuery.trim().lowercase()
            apps.filter {
                it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("APK 앱 복제", fontWeight = FontWeight.Bold) },
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "새로고침")
                }
            }
        )

        if (!canInstallPackages) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "'알 수 없는 앱 설치' 권한 필요",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "복제된 APK를 기기에 설치하려면 MultiClone의 앱 설치 권한을 허용해야 합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = onOpenInstallPermissionSettings) {
                        Text("허용")
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("앱 이름 또는 패키지명 검색") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "설치된 앱 ${filteredApps.size}개",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilterChip(
                selected = includeSystemApps,
                onClick = { onToggleSystemApps(!includeSystemApps) },
                label = { Text("시스템 앱 포함") }
            )
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    InstalledAppRowCard(
                        app = app,
                        onClick = { onSelectApp(app) }
                    )
                }
            }
        }
    }

    if (draft != null) {
        CloneConfigDialog(
            draft = draft,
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

@Composable
private fun InstalledAppRowCard(
    app: InstalledAppInfo,
    onClick: () -> Unit
) {
    val sizeMb = app.totalApkSizeBytes / (1024.0 * 1024.0)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "v${app.versionName} · %.1f MB · %s".format(
                        sizeMb,
                        if (app.isSplitApk) "Split APK (${app.splitApkPaths.size + 1}개)" else "단일 APK"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AssistChip(
                onClick = onClick,
                label = { Text("복제") }
            )
        }
    }
}

@Composable
private fun CloneConfigDialog(
    draft: SelectedCloneDraft,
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

    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        title = {
            Text(
                text = "${draft.sourceApp.appName} 복제 설정",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (draft.isAnalyzing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("호환성 사전 분석 중...", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    draft.compatibilityReport?.let { report ->
                        CompatibilityReportCard(report = report)
                    }
                }

                OutlinedTextField(
                    value = draft.targetAppName,
                    onValueChange = onUpdateTargetName,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isRunning,
                    label = { Text("복제 앱 표시 이름") },
                    supportingText = {
                        Text("기본값은 원본 앱 이름 그대로이며, 원하면 다른 이름으로 바꿀 수 있습니다.")
                    },
                    singleLine = true
                )

                OutlinedTextField(
                    value = draft.targetPackageName,
                    onValueChange = onUpdateTargetPackage,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isRunning,
                    label = { Text("복제 패키지명 (고유 식별자)") },
                    supportingText = {
                        Text("Android 정책상 원본과 다른 패키지명이 필요합니다.")
                    },
                    singleLine = true
                )

                if (progress.stage != CloneStage.IDLE) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = when (progress.stage) {
                                CloneStage.FAILED -> MaterialTheme.colorScheme.errorContainer
                                CloneStage.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = progress.stage.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (progress.message.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = progress.message,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (isRunning) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { progress.progressFraction },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (!progress.errorDetail.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = progress.errorDetail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!canInstallPackages) {
                Button(onClick = onOpenInstallPermissionSettings) {
                    Text("설치 권한 허용")
                }
            } else if (progress.stage == CloneStage.COMPLETED) {
                Button(onClick = onDismiss) {
                    Text("확인")
                }
            } else {
                Button(
                    onClick = onStartClone,
                    enabled = !isRunning && !draft.isAnalyzing
                ) {
                    Text(if (isRunning) "처리 중..." else "복제 및 설치")
                }
            }
        },
        dismissButton = {
            if (!isRunning && progress.stage != CloneStage.COMPLETED) {
                TextButton(onClick = onDismiss) {
                    Text("닫기")
                }
            }
        }
    )
}

@Composable
private fun CompatibilityReportCard(report: CompatibilityReport) {
    val (badgeColor, icon) = when (report.level) {
        CompatibilityLevel.GOOD -> Color(0xFF0F766E) to Icons.Default.CheckCircle
        CompatibilityLevel.CAUTION -> Color(0xFFB45309) to Icons.Default.Warning
        CompatibilityLevel.LIMITED -> Color(0xFFDC2626) to Icons.Default.Error
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = badgeColor.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "호환성 사전 진단: ${report.level.label}",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeColor
                    )
                }
            }

            report.notes.forEach { note ->
                Column(modifier = Modifier.padding(top = 2.dp)) {
                    Text(
                        text = "• ${note.title}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (note.isWarning) Color(0xFFB45309) else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = note.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
