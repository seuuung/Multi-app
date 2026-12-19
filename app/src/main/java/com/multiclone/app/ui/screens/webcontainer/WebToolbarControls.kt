package com.multiclone.app.ui.screens.webcontainer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multiclone.app.engine.web.WebToolbarMode
import com.multiclone.app.ui.theme.AppTheme

@Composable
internal fun ToolbarHandle(modifier: Modifier, reveal: () -> Unit) {
    val threshold = with(LocalDensity.current) { 10.dp.toPx() }
    var distance by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = modifier
            .size(width = 64.dp, height = 48.dp)
            .semantics { contentDescription = "도구 모음 표시" }
            .clickable(role = Role.Button, onClick = reveal)
            .draggable(
                state = rememberDraggableState {
                    distance += it
                    if (distance < -threshold) reveal()
                },
                orientation = Orientation.Vertical,
                onDragStarted = { distance = 0f }
            )
            .padding(bottom = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            Modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
                .padding(3.dp).size(36.dp, 4.dp).background(Color.White, CircleShape)
        )
    }
}

@Composable
internal fun ToolbarSettings(
    mode: WebToolbarMode,
    persist: Boolean,
    onPersist: (Boolean) -> Unit,
    onMode: (WebToolbarMode) -> Unit
) {
    Text("툴바 표시 설정", style = MaterialTheme.typography.titleLarge, color = AppTheme.colors.textPrimary)
    Column(Modifier.selectableGroup()) {
        WebToolbarMode.entries.forEach { option ->
            Row(
                Modifier.fillMaxWidth()
                    .selectable(mode == option, role = Role.RadioButton) { onMode(option) }
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = mode == option, onClick = null)
                Spacer(Modifier.width(12.dp))
                Text(option.label, color = AppTheme.colors.textPrimary)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().toggleable(persist, role = Role.Switch, onValueChange = onPersist)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("프로필별 설정 저장", modifier = Modifier.weight(1f), color = AppTheme.colors.textPrimary)
        Switch(checked = persist, onCheckedChange = null)
    }
    Text(
        "숨긴 툴바는 화면 아래 손잡이를 누르거나 위로 밀면 다시 보여요.",
        style = MaterialTheme.typography.bodySmall,
        color = AppTheme.colors.textSecondary
    )
}
