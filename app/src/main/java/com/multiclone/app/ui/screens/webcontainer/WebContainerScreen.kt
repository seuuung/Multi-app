package com.multiclone.app.ui.screens.webcontainer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.domain.model.WebServicePreset
import com.multiclone.app.domain.model.WebServicePresets

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WebContainerScreen(
    modifier: Modifier = Modifier,
    profiles: List<WebProfile>,
    isMultiProfileSupported: Boolean,
    onCreateProfile: (
        displayName: String,
        url: String,
        presetId: String?,
        useDesktopMode: Boolean,
        accentColorHex: Long
    ) -> Unit,
    onOpenProfile: (WebProfile) -> Unit,
    onPinShortcut: (WebProfile) -> Unit,
    onDeleteProfile: (WebProfile) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var draftUrl by remember { mutableStateOf("") }
    var draftPresetId by remember { mutableStateOf<String?>(null) }
    var draftDesktopMode by remember { mutableStateOf(false) }
    var draftColor by remember { mutableLongStateOf(0xFF1A56DB) }

    fun openCreateWithPreset(preset: WebServicePreset) {
        val existingCount = profiles.count { it.presetId == preset.id }
        draftName = if (existingCount == 0) preset.name else "${preset.name} ${existingCount + 1}"
        draftUrl = preset.url
        draftPresetId = preset.id
        draftDesktopMode = preset.defaultDesktopMode
        draftColor = preset.accentColorHex
        showCreateDialog = true
    }

    fun openCreateCustom() {
        draftName = ""
        draftUrl = "https://"
        draftPresetId = null
        draftDesktopMode = false
        draftColor = 0xFF1A56DB
        showCreateDialog = true
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("다중 계정 웹 컨테이너", fontWeight = FontWeight.Bold) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { openCreateCustom() }) {
                Icon(Icons.Default.Add, contentDescription = "직접 URL 추가")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!isMultiProfileSupported) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text(
                            text = "현재 기기의 Android System WebView가 MULTI_PROFILE을 지원하지 않습니다. Play Store에서 'Android System WebView'를 최신 버전으로 업데이트해야 프로필별 쿠키 격리가 정상 동작합니다.",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "빠른 웹 서비스 추가 (프리셋)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "같은 서비스를 여러 번 눌러 부계정 프로필을 개수 제한 없이 추가할 수 있습니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WebServicePresets.all.forEach { preset ->
                                AssistChip(
                                    onClick = { openCreateWithPreset(preset) },
                                    label = { Text(preset.name) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(preset.accentColorHex))
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "생성된 독립 웹 프로필 (${profiles.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (profiles.isEmpty()) {
                item {
                    Text(
                        text = "위 프리셋을 선택하거나 오른쪽 아래 + 버튼으로 원하는 웹 주소를 추가해 주세요.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(profiles, key = { it.id }) { profile ->
                    WebProfileDetailCard(
                        profile = profile,
                        onOpen = { onOpenProfile(profile) },
                        onPin = { onPinShortcut(profile) },
                        onDelete = { onDeleteProfile(profile) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("새 웹 프로필 추가", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("프로필 이름 (예: Instagram 부계정 1)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = draftUrl,
                        onValueChange = { draftUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("시작 URL") },
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("데스크톱 모드로 열기", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Slack·Discord 등 PC 웹이 편한 서비스에 권장",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = draftDesktopMode,
                            onCheckedChange = { draftDesktopMode = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateProfile(
                            draftName,
                            draftUrl,
                            draftPresetId,
                            draftDesktopMode,
                            draftColor
                        )
                        showCreateDialog = false
                    },
                    enabled = draftName.isNotBlank() && draftUrl.isNotBlank()
                ) {
                    Text("생성")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("취소")
                }
            }
        )
    }
}

@Composable
private fun WebProfileDetailCard(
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
                    .size(44.dp)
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
                Text(
                    text = "세션 ID: ${profile.profileKey} · ${if (profile.useDesktopMode) "데스크톱" else "모바일"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
