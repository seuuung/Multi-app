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
    val edgeFadeColor: Color,
    val isDark: Boolean
)

val LightTossAppleColors = TossAppleColors(
    background = Color(0xFFF3F6FA),
    surface = Color(0xCCFFFFFF),
    surfaceElevated = Color(0xE6FFFFFF),
    inputBackground = Color(0x5CE1E7F0),
    textPrimary = Color(0xFF0E131B),
    textSecondary = Color(0xFF4B5565),
    textTertiary = Color(0xFF838E9E),
    divider = Color(0x2E8C9AB0),
    accent = Color(0xFF2474F5),
    accentPressed = Color(0xFF175CD3),
    accentTint = Color(0x262474F5),
    success = Color(0xFF05A66B),
    successTint = Color(0x2205A66B),
    warning = Color(0xFFD97706),
    warningTint = Color(0x24D97706),
    danger = Color(0xFFE5384B),
    dangerTint = Color(0x22E5384B),
    tabBarBackground = Color(0xE0FFFFFF),
    glassSurface = Color(0xC7FFFFFF),
    glassSurfaceElevated = Color(0xE2FFFFFF),
    glassSheet = Color(0xF5F8FAFD),
    glassBorderHighlight = Color(0xFAFFFFFF),
    glassBorderEdge = Color(0x2B9AA8BD),
    glassHighlightTop = Color(0x78FFFFFF),
    glassHighlightBottom = Color(0x00FFFFFF),
    glassCanvasStart = Color(0xFFF5F7FB),
    glassCanvasMid = Color(0xFFEEF2F8),
    glassCanvasEnd = Color(0xFFF2F5FA),
    glassOrbPrimary = Color(0xE6FFFFFF),
    glassOrbSecondary = Color(0x66C7D8EE),
    glassOrbTertiary = Color(0x5CD6E0EE),
    glassShadow = Color(0x18152338),
    edgeFadeColor = Color(0xFFF3F6FA),
    isDark = false
)

val DarkTossAppleColors = TossAppleColors(
    background = Color(0xFF050608),
    surface = Color(0x94141820),
    surfaceElevated = Color(0xC41D222D),
    inputBackground = Color(0x6E222834),
    textPrimary = Color(0xFFF5F7FB),
    textSecondary = Color(0xFF9EA9BA),
    textTertiary = Color(0xFF6B7688),
    divider = Color(0x22FFFFFF),
    accent = Color(0xFF4F9BFF),
    accentPressed = Color(0xFF3380EE),
    accentTint = Color(0x2E4F9BFF),
    success = Color(0xFF2DD492),
    successTint = Color(0x242DD492),
    warning = Color(0xFFFBBF24),
    warningTint = Color(0x24FBBF24),
    danger = Color(0xFFFF6B7A),
    dangerTint = Color(0x24FF6B7A),
    tabBarBackground = Color(0xC9151922),
    glassSurface = Color(0x91151922),
    glassSurfaceElevated = Color(0xC71D222E),
    glassSheet = Color(0xF412151C),
    glassBorderHighlight = Color(0x36FFFFFF),
    glassBorderEdge = Color(0x0DFFFFFF),
    glassHighlightTop = Color(0x18FFFFFF),
    glassHighlightBottom = Color(0x00FFFFFF),
    glassCanvasStart = Color(0xFF050608),
    glassCanvasMid = Color(0xFF0A0D13),
    glassCanvasEnd = Color(0xFF06080B),
    glassOrbPrimary = Color(0x473D4D66),
    glassOrbSecondary = Color(0x38253042),
    glassOrbTertiary = Color(0x332F3B4F),
    glassShadow = Color(0x6B000000),
    edgeFadeColor = Color(0xFF06080C),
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
