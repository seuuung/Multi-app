package com.multiclone.app.ui.screens.appclone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multiclone.app.data.local.ClonedAppEntity
import com.multiclone.app.data.local.SpaceGroup
import com.multiclone.app.domain.model.VirtualSpace
import com.multiclone.app.ui.components.AppleSheetHandle
import com.multiclone.app.ui.components.InstalledAppIcon
import com.multiclone.app.ui.components.TossPrimaryButton
import com.multiclone.app.ui.components.TossTextField
import com.multiclone.app.ui.theme.AppTheme

private val palette = listOf(0xff3478f6, 0xff15976e, 0xff8955cc, 0xffdd6421).map { it.toInt() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpaceGroupPicker(
    groups: List<SpaceGroup>,
    selected: SpaceGroup?,
    clones: List<ClonedAppEntity>,
    onChoose: (SpaceGroup?) -> Unit,
    onSave: (SpaceGroup) -> Unit,
    onRemove: (SpaceGroup) -> Unit,
    onMove: (ClonedAppEntity, Long?) -> Unit,
    onLaunch: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val members = clones.filter { VirtualSpace.isInstance(it.targetPackageName) && it.groupId == selected?.id }
    Row(verticalAlignment = Alignment.CenterVertically) {
        selected?.let { Box(Modifier.size(12.dp).background(Color(it.color), CircleShape)) }
        Text("추가할 공간 · ${selected?.name ?: "기본"} (${members.size})",
            modifier = Modifier.weight(1f).padding(start = 6.dp).clickable { open = true },
            style = MaterialTheme.typography.titleMedium, color = AppTheme.colors.textPrimary)
        TextButton(onClick = { open = true }) { Text("선택 및 관리") }
    }
    if (!open) return
    var edit by remember { mutableStateOf<SpaceGroup?>(null) }
    var deleting by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppTheme.colors.glassSheet,
        dragHandle = { AppleSheetHandle() }
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("내 가상 공간", style = MaterialTheme.typography.titleLarge, color = AppTheme.colors.textPrimary)
            Text("앱을 묶어 관리해요. 같은 공간에서도 계정과 데이터는 앱마다 따로 저장돼요.",
                style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf(null) + groups).forEach { group ->
                    FilterChip(selected = group?.id == selected?.id, onClick = { onChoose(group) },
                        label = { Text(group?.name ?: "기본") },
                        leadingIcon = group?.let { { Box(Modifier.size(12.dp).background(Color(it.color), CircleShape)) } })
                }
            }
            Row {
                TextButton(onClick = { edit = SpaceGroup(name = "", color = palette.first()) }) { Text("새 공간") }
                if (selected != null) {
                    TextButton(onClick = { edit = selected }) { Text("이름·색상") }
                    TextButton(onClick = { deleting = true }) { Text("삭제", color = AppTheme.colors.danger) }
                }
            }
            members.forEach { item ->
                var moving by remember(item.id) { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InstalledAppIcon(packageName = item.sourcePackageName, fallbackLabel = item.targetAppName, size = 36.dp)
                    Text(item.targetAppName, Modifier.weight(1f).clickable { onLaunch(item.targetPackageName) }
                        .padding(12.dp), color = AppTheme.colors.textPrimary)
                    if (groups.isNotEmpty()) Box {
                        TextButton(onClick = { moving = true }) { Text("이동") }
                        DropdownMenu(expanded = moving, onDismissRequest = { moving = false }) {
                            (listOf(null) + groups).filter { it?.id != selected?.id }.forEach { target ->
                                DropdownMenuItem(text = { Text(target?.name ?: "기본") }, onClick = {
                                    moving = false
                                    onMove(item, target?.id)
                                })
                            }
                        }
                    }
                }
            }
            TossPrimaryButton(text = "이 공간에 추가할 앱 선택", onClick = { open = false })
        }
        edit?.let { draft ->
            val valid = draft.name.isNotBlank() && !draft.name.trim().equals("기본") &&
                groups.none { it.id != draft.id && it.name.equals(draft.name.trim(), true) }
            AlertDialog(onDismissRequest = { edit = null }, title = { Text("공간 설정") }, text = {
                Column {
                    TossTextField(label = "공간 이름", value = draft.name,
                        onValueChange = { edit = draft.copy(name = it.take(24)) },
                        helperText = if (!valid && draft.name.isNotBlank()) "다른 이름을 사용해 주세요." else "")
                    Row {
                        palette.forEachIndexed { index, color ->
                            Box(Modifier.size(48.dp).clickable { edit = draft.copy(color = color) }
                                .semantics { contentDescription = listOf("파랑", "초록", "보라", "주황")[index] }
                                .padding(7.dp).background(Color(color), CircleShape), contentAlignment = Alignment.Center) {
                                if (draft.color == color) Text("✓", color = Color.White)
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(enabled = valid, onClick = {
                onSave(draft.copy(name = draft.name.trim()))
                edit = null
            }) { Text("저장") } }, dismissButton = { TextButton(onClick = { edit = null }) { Text("취소") } })
        }
        if (deleting && selected != null) AlertDialog(onDismissRequest = { deleting = false },
            title = { Text("‘${selected.name}’ 공간을 삭제할까요?") },
            text = { Text("앱 ${members.size}개는 기본 공간으로 이동해요. 설치된 앱과 데이터는 유지돼요.") },
            confirmButton = { TextButton(onClick = {
                onRemove(selected)
                onChoose(null)
                deleting = false
            }) { Text("공간 삭제") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("취소") } })
    }
}
