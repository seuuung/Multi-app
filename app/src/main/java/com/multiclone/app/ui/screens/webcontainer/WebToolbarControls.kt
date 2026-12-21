package com.multiclone.app.ui.screens.webcontainer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multiclone.app.engine.web.WebToolbarMode
import com.multiclone.app.ui.theme.AppTheme

/**
 * 도구 툴 숨김 상태에서 화면 우측 가장자리에 띄우는 초슬림 반투명 세로 복원 손잡이입니다.
 * 위·아래 웹 본문 높이를 점유하지 않으며, 손잡이 영역(64dp)에만 systemGestureExclusion을 적용해
 * Android 우측 가장자리 뒤로가기 제스처와 충돌하지 않고 왼쪽 밀기 또는 탭으로 툴바를 복원합니다.
 */
@Composable
internal fun ToolbarHandle(
    modifier: Modifier = Modifier,
    reveal: () -> Unit
) {
    val threshold = with(LocalDensity.current) { 12.dp.toPx() }
    var distance by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = modifier
            .size(width = 22.dp, height = 64.dp)
            .systemGestureExclusion()
            .semantics { contentDescription = "도구 모음 표시" }
            .clickable(role = Role.Button, onClick = reveal)
            .draggable(
                state = rememberDraggableState { delta ->
                    distance += delta
                    if (distance < -threshold) reveal()
                },
                orientation = Orientation.Horizontal,
                onDragStarted = { distance = 0f }
            ),
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .size(width = 4.dp, height = 38.dp)
                .background(
                    color = AppTheme.colors.textPrimary.copy(alpha = 0.34f),
                    shape = CircleShape
                )
                .border(
                    width = 0.75.dp,
                    color = AppTheme.colors.glassSurface.copy(alpha = 0.7f),
                    shape = CircleShape
                )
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
        "숨긴 툴바는 오른쪽 가장자리 손잡이를 누르거나 왼쪽으로 밀면 다시 보여요.",
        style = MaterialTheme.typography.bodySmall,
        color = AppTheme.colors.textSecondary
    )
}
