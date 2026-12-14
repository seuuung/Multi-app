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
    // 미니멀 프로스트 클리어 글래스모피즘 전용 토큰
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassSheet: Color,
    val glassBorderHighlight: Color,
    val glassBorderEdge: Color,
    val glassHighlightTop: Color,
    val glassHighlightBottom: Color,
    val glassCanvasStart: Color,
    val glassCanvasMid: Color,
    val glassCanvasEnd: Color,
    val glassOrbPrimary: Color,
    val glassOrbSecondary: Color,
    val glassOrbTertiary: Color,
    val glassShadow: Color,
    val isDark: Boolean
)

val LightTossAppleColors = TossAppleColors(
    background = Color(0xFFE9EEF4),
    surface = Color(0xBDFFFFFF),
    surfaceElevated = Color(0xDCFFFFFF),
    inputBackground = Color(0x66D7E0EC),
    textPrimary = Color(0xFF121721),
    textSecondary = Color(0xFF475262),
    textTertiary = Color(0xFF7A8699),
    divider = Color(0x478A99B0),
    accent = Color(0xFF2B7BF6),
    accentPressed = Color(0xFF1A62D6),
    accentTint = Color(0x302B7BF6),
    success = Color(0xFF00A86B),
    successTint = Color(0x2800A86B),
    warning = Color(0xFFD97706),
    warningTint = Color(0x2CD97706),
    danger = Color(0xFFEB3F4E),
    dangerTint = Color(0x28EB3F4E),
    tabBarBackground = Color(0xD8FFFFFF),
    glassSurface = Color(0xBAFFFFFF),
    glassSurfaceElevated = Color(0xDEFFFFFF),
    glassSheet = Color(0xF0F7F9FC),
    glassBorderHighlight = Color(0xF5FFFFFF),
    glassBorderEdge = Color(0x4291A0B5),
    glassHighlightTop = Color(0x66FFFFFF),
    glassHighlightBottom = Color(0x08FFFFFF),
    glassCanvasStart = Color(0xFFE5EBF2),
    glassCanvasMid = Color(0xFFEEF2F7),
    glassCanvasEnd = Color(0xFFE0E7F0),
    glassOrbPrimary = Color(0xD6FFFFFF),
    glassOrbSecondary = Color(0x94C3D0E2),
    glassOrbTertiary = Color(0x88D0DAE8),
    glassShadow = Color(0x261A273B),
    isDark = false
)

val DarkTossAppleColors = TossAppleColors(
    background = Color(0xFF0C0E13),
    surface = Color(0x8E1E232C),
    surfaceElevated = Color(0xBD2B3240),
    inputBackground = Color(0x7528303D),
    textPrimary = Color(0xFFF3F6FA),
    textSecondary = Color(0xFFA2AEBF),
    textTertiary = Color(0xFF707C8F),
    divider = Color(0x30FFFFFF),
    accent = Color(0xFF4C97FF),
    accentPressed = Color(0xFF3380EE),
    accentTint = Color(0x334C97FF),
    success = Color(0xFF2ED493),
    successTint = Color(0x2E2ED493),
    warning = Color(0xFFFBBF24),
    warningTint = Color(0x2EFBBF24),
    danger = Color(0xFFFF6B78),
    dangerTint = Color(0x2EFF6B78),
    tabBarBackground = Color(0xC41A1F28),
    glassSurface = Color(0x8A1E232D),
    glassSurfaceElevated = Color(0xC228303E),
    glassSheet = Color(0xF0171B23),
    glassBorderHighlight = Color(0x45FFFFFF),
    glassBorderEdge = Color(0x14FFFFFF),
    glassHighlightTop = Color(0x1EFFFFFF),
    glassHighlightBottom = Color(0x03FFFFFF),
    glassCanvasStart = Color(0xFF090B0F),
    glassCanvasMid = Color(0xFF10141C),
    glassCanvasEnd = Color(0xFF0B0E14),
    glassOrbPrimary = Color(0x66404E66),
    glassOrbSecondary = Color(0x522A3445),
    glassOrbTertiary = Color(0x4A364256),
    glassShadow = Color(0x75000000),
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
