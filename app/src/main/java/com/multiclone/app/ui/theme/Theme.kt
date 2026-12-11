package com.multiclone.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class TossAppleColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val inputBackground: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val divider: Color,
    val accent: Color,
    val accentPressed: Color,
    val accentTint: Color,
    val success: Color,
    val successTint: Color,
    val warning: Color,
    val warningTint: Color,
    val danger: Color,
    val dangerTint: Color,
    val tabBarBackground: Color,
    val isDark: Boolean
)

val LightTossAppleColors = TossAppleColors(
    background = Color(0xFFF2F4F6),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    inputBackground = Color(0xFFF2F4F6),
    textPrimary = Color(0xFF191F28),
    textSecondary = Color(0xFF4E5968),
    textTertiary = Color(0xFF8B95A1),
    divider = Color(0xFFECEFF2),
    accent = Color(0xFF3182F6),
    accentPressed = Color(0xFF1B64DA),
    accentTint = Color(0xFFE8F3FF),
    success = Color(0xFF00B26F),
    successTint = Color(0xFFE6F8F0),
    warning = Color(0xFFD97706),
    warningTint = Color(0xFFFEF3C7),
    danger = Color(0xFFF04452),
    dangerTint = Color(0xFFFFEBEE),
    tabBarBackground = Color(0xF8FFFFFF),
    isDark = false
)

val DarkTossAppleColors = TossAppleColors(
    background = Color(0xFF101012),
    surface = Color(0xFF1C1C1E),
    surfaceElevated = Color(0xFF3A3A3C),
    inputBackground = Color(0xFF2C2C2E),
    textPrimary = Color(0xFFF2F4F6),
    textSecondary = Color(0xFFA0A7B1),
    textTertiary = Color(0xFF6E7580),
    divider = Color(0xFF2C2C2E),
    accent = Color(0xFF4593FC),
    accentPressed = Color(0xFF3182F6),
    accentTint = Color(0xFF1A2A42),
    success = Color(0xFF2DD48F),
    successTint = Color(0xFF123026),
    warning = Color(0xFFFBBF24),
    warningTint = Color(0xFF33260F),
    danger = Color(0xFFFF6B76),
    dangerTint = Color(0xFF381A1E),
    tabBarBackground = Color(0xF518181B),
    isDark = true
)

val LocalTossAppleColors = staticCompositionLocalOf { LightTossAppleColors }

object AppTheme {
    val colors: TossAppleColors
        @Composable get() = LocalTossAppleColors.current
}

private val TossAppleTypography = Typography(
    // 화면 상단 Apple Large Title (26sp)
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    ),
    // 섹션 타이틀 (19sp)
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum"
    ),
    // 카드 내부 소제목 / 리스트 행 타이틀 (16sp)
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum"
    ),
    // 본문 기본 (15sp)
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.15).sp,
        fontFeatureSettings = "tnum"
    ),
    // 보조 설명 텍스트 (13sp, 최소 가독 크기 유지)
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp,
        fontFeatureSettings = "tnum"
    ),
    // 버튼 및 강조 라벨 (15sp SemiBold)
    labelLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    ),
    // 탭바/캡션 라벨 (13sp Medium)
    labelMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.1).sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun MultiCloneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkTossAppleColors else LightTossAppleColors

    val materialColors = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            primaryContainer = palette.accentTint,
            onPrimaryContainer = palette.accent,
            secondary = palette.success,
            onSecondary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.inputBackground,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
            error = palette.danger,
            onError = Color.White,
            errorContainer = palette.dangerTint,
            onErrorContainer = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            primaryContainer = palette.accentTint,
            onPrimaryContainer = palette.accent,
            secondary = palette.success,
            onSecondary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.inputBackground,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
            error = palette.danger,
            onError = Color.White,
            errorContainer = palette.dangerTint,
            onErrorContainer = palette.danger
        )
    }

    CompositionLocalProvider(LocalTossAppleColors provides palette) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = TossAppleTypography,
            content = content
        )
    }
}
