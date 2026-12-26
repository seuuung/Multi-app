package com.multiclone.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import com.multiclone.app.ui.theme.AppTheme

@Composable
internal fun CloneProgressIndicator(progress: CloneProgress) {
    val modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
    val track = AppTheme.colors.surface.copy(alpha = 0.6f)
    if (progress.stage == CloneStage.WAITING_FOR_SYSTEM || progress.stage == CloneStage.PREPARING) {
        LinearProgressIndicator(
            modifier = modifier,
            color = AppTheme.colors.accent,
            trackColor = track,
            strokeCap = StrokeCap.Round
        )
    } else {
        LinearProgressIndicator(
            progress = { progress.progressFraction },
            modifier = modifier,
            color = AppTheme.colors.accent,
            trackColor = track,
            strokeCap = StrokeCap.Round
        )
    }
}
