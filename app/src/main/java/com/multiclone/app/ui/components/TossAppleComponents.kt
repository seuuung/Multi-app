package com.multiclone.app.ui.components

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multiclone.app.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 토스 특유의 미세한 탄성 눌림(0.975x scale)을 제공하는 클릭 모디파이어
 */
fun Modifier.tossPressClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tossPressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * 미니멀 프로스트 클리어 글래스모피즘용 앰비언트 배경 캔버스.
 * 색채를 절제한 실버·아이스·차콜 광원이 반투명 유리 카드와 플로팅 바 뒤로 은은하게 투과됩니다.
 */
@Composable
fun FrostedGlassCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = AppTheme.colors
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        colors.glassCanvasStart,
                        colors.glassCanvasMid,
                        colors.glassCanvasEnd
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            )
            // 우상단 주 광원
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.glassOrbPrimary, Color.Transparent),
                    center = Offset(size.width * 0.86f, size.height * 0.12f),
                    radius = size.maxDimension * 0.48f
                ),
                radius = size.maxDimension * 0.48f,
                center = Offset(size.width * 0.86f, size.height * 0.12f)
            )
            // 좌중단 쿨 미스트 오브
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.glassOrbSecondary, Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.46f),
                    radius = size.maxDimension * 0.46f
                ),
                radius = size.maxDimension * 0.46f,
                center = Offset(size.width * 0.12f, size.height * 0.46f)
            )
            // 우하단 플로팅 바·버튼 뒤 은은한 광원
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.glassOrbTertiary, Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.88f),
                    radius = size.maxDimension * 0.44f
                ),
                radius = size.maxDimension * 0.44f,
                center = Offset(size.width * 0.78f, size.height * 0.88f)
            )
        }
        content()
    }
}

/**
 * 반투명 유리 내부를 탁하게 물들이지 않고 바깥쪽에만 부드러운 드롭 섀도우를 그립니다.
 * (Android 기본 Modifier.shadow의 반투명 내부 회색 비침 현상 해결)
 */
@Composable
fun Modifier.glassDropShadow(
    shape: Shape,
    color: Color = AppTheme.colors.glassShadow,
    blurRadius: Dp = 18.dp,
    offsetY: Dp = 6.dp
): Modifier = this.drawWithCache {
    val blurPx = blurRadius.toPx()
    if (blurPx <= 0f || color.alpha <= 0f) {
        return@drawWithCache onDrawBehind {}
    }
    val offsetYPx = offsetY.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    val clipBoundary = Path().apply { addOutline(outline) }
    val shadowPath = Path().apply {
        addOutline(outline)
        translate(Offset(0f, offsetYPx))
    }
    val paint = Paint().apply {
        asFrameworkPaint().apply {
            isAntiAlias = true
            this.color = color.toArgb()
            maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        }
    }
    onDrawBehind {
        clipPath(clipBoundary, clipOp = ClipOp.Difference) {
            drawIntoCanvas { canvas ->
                canvas.drawPath(shadowPath, paint)
            }
        }
    }
}

/**
 * 상단 상태바 영역부터 스크롤 콘텐츠를 부드럽게 녹여내는 비선형 멀티스톱 엣지 페이드 스크림
 */
@Composable
fun TopEdgeFadeScrim(
    modifier: Modifier = Modifier,
    extraFadeHeight: Dp = 32.dp
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val fadeBase = AppTheme.colors.edgeFadeColor
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(statusTop + extraFadeHeight)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to fadeBase.copy(alpha = 0.96f),
                        0.42f to fadeBase.copy(alpha = 0.78f),
                        0.72f to fadeBase.copy(alpha = 0.34f),
                        0.90f to fadeBase.copy(alpha = 0.08f),
                        1.0f to Color.Transparent
                    )
                )
            )
    )
}

/**
 * 하단 플로팅 글래스 독 뒤의 스크롤 콘텐츠를 부드럽게 감싸 녹여내는 비선형 멀티스톱 엣지 페이드 스크림
 */
@Composable
fun BottomEdgeFadeScrim(
    modifier: Modifier = Modifier,
    extraFadeHeight: Dp = 96.dp
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fadeBase = AppTheme.colors.edgeFadeColor
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(navBottom + extraFadeHeight)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.26f to fadeBase.copy(alpha = 0.14f),
                        0.56f to fadeBase.copy(alpha = 0.56f),
                        0.82f to fadeBase.copy(alpha = 0.88f),
                        1.0f to fadeBase.copy(alpha = 0.98f)
                    )
                )
            )
    )
}

/**
 * 반투명 프로스트 베이스 + 상단 미세 광택 + 초미세 비대칭 스페큘러 유리 림 테두리를 적용합니다.
 */
@Composable
fun Modifier.frostedGlass(
    shape: Shape,
    containerColor: Color = AppTheme.colors.glassSurface,
    borderWidth: Dp = 0.65.dp,
    borderHighlight: Color = AppTheme.colors.glassBorderHighlight,
    borderEdge: Color = AppTheme.colors.glassBorderEdge
): Modifier {
    val colors = AppTheme.colors
    return this
        .clip(shape)
        .background(containerColor)
        .background(
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to colors.glassHighlightTop,
                    0.38f to colors.glassHighlightTop.copy(alpha = colors.glassHighlightTop.alpha * 0.22f),
                    1.0f to colors.glassHighlightBottom
                )
            )
        )
        .border(
            width = borderWidth,
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to borderHighlight,
                    0.35f to borderHighlight.copy(alpha = borderHighlight.alpha * 0.28f),
                    0.75f to borderEdge.copy(alpha = borderEdge.alpha * 0.55f),
                    1.0f to borderEdge
                )
            ),
            shape = shape
        )
}

/**
 * 프로스트 클리어 글래스 섹션 카드 (26dp 대곡률, 초미세 스페큘러 유리 림, 외곽 소프트 그림자)
 */
@Composable
fun TossSectionCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassDropShadow(shape = shape, blurRadius = 16.dp, offsetY = 5.dp)
            .frostedGlass(shape = shape, containerColor = AppTheme.colors.glassSurface)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Apple Inset Grouped 스타일의 프로스트 글래스 리스트 컨테이너 (Row 항목 + 헤어라인 조합용)
 */
@Composable
fun AppleGroupedSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassDropShadow(shape = shape, blurRadius = 16.dp, offsetY = 5.dp)
            .frostedGlass(shape = shape, containerColor = AppTheme.colors.glassSurface),
        content = content
    )
}

@Composable
fun TossHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = 0.7.dp,
        color = AppTheme.colors.divider
    )
}

/**
 * 토스 시그니처 풀-폭 프라이머리 CTA 버튼 (54dp 높이, 16dp 라운드, 탄성 눌림)
 */
@Composable
fun TossPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = AppTheme.colors.accent,
    contentColor: Color = Color.White
) {
    val bg by animateColorAsState(
        targetValue = if (enabled) containerColor else AppTheme.colors.inputBackground,
        animationSpec = tween(160),
        label = "primaryBtnBg"
    )
    val fg by animateColorAsState(
        targetValue = if (enabled) contentColor else AppTheme.colors.textTertiary,
        animationSpec = tween(160),
        label = "primaryBtnFg"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .tossPressClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 토스식 연한 회색/틴트 보조 버튼 (50dp 또는 44dp 높이)
 */
@Composable
fun TossSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tintColor: Color = AppTheme.colors.inputBackground,
    textColor: Color = AppTheme.colors.textPrimary,
    height: Dp = 48.dp
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(if (enabled) tintColor else AppTheme.colors.inputBackground.copy(alpha = 0.45f))
            .border(
                width = 0.8.dp,
                color = AppTheme.colors.glassBorderEdge,
                shape = shape
            )
            .tossPressClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) textColor else AppTheme.colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Apple iOS 스타일 검색 바 (둥근 14dp 연회색 필드)
 */
@Composable
fun AppleSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .frostedGlass(shape = shape, containerColor = AppTheme.colors.glassSurface)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = AppTheme.colors.textTertiary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = AppTheme.colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = AppTheme.colors.textPrimary),
                cursorBrush = SolidColor(AppTheme.colors.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "지우기",
                    tint = AppTheme.colors.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Apple iOS 스타일 2~3선택 세그먼트 컨트롤
 */
@Composable
fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackShape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(trackShape)
            .background(AppTheme.colors.inputBackground)
            .border(0.8.dp, AppTheme.colors.glassBorderEdge, trackShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) AppTheme.colors.glassSurfaceElevated else Color.Transparent,
                animationSpec = tween(180),
                label = "segBg"
            )
            val borderCol by animateColorAsState(
                targetValue = if (selected) AppTheme.colors.glassBorderHighlight else Color.Transparent,
                animationSpec = tween(180),
                label = "segBorder"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) AppTheme.colors.textPrimary else AppTheme.colors.textSecondary,
                animationSpec = tween(180),
                label = "segText"
            )
            val pillShape = RoundedCornerShape(11.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(pillShape)
                    .background(bg)
                    .border(0.8.dp, borderCol, pillShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelected(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 토스식 깔끔한 입력 필드 (둥근 연회색 필드 + 상단 라벨 + 하단 보조 설명)
 */
@Composable
fun TossTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    helperText: String? = null,
    enabled: Boolean = true,
    isPassword: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = AppTheme.colors.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        val fieldShape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(fieldShape)
                .background(AppTheme.colors.inputBackground)
                .border(0.8.dp, AppTheme.colors.glassBorderEdge, fieldShape)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = AppTheme.colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = if (enabled) AppTheme.colors.textPrimary else AppTheme.colors.textTertiary
                ),
                cursorBrush = SolidColor(AppTheme.colors.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (!helperText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textTertiary
            )
        }
    }
}

/**
 * 우측 쉐브론 화살표
 */
@Composable
fun AppleChevron(modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = AppTheme.colors.textTertiary,
        modifier = modifier.size(20.dp)
    )
}

/**
 * 실제 Android PackageManager에서 설치된 앱 아이콘을 비동기 로드해 iOS 스쿼클(12dp 라운드)로 표시
 */
@Composable
fun InstalledAppIcon(
    packageName: String,
    fallbackLabel: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(packageName) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                if (drawable is BitmapDrawable && drawable.bitmap != null) {
                    drawable.bitmap.asImageBitmap()
                } else {
                    val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                    bmp.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = fallbackLabel,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(AppTheme.colors.accentTint),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = fallbackLabel.firstOrNull()?.uppercase() ?: "A",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AppTheme.colors.accent
            )
        }
    }
}

/**
 * 웹 프로필용 둥근 컬러 스쿼클 아바타
 */
@Composable
fun WebProfileAvatar(
    label: String,
    accentColorHex: Long,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(13.dp))
            .background(Color(accentColorHex)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label.trim().firstOrNull()?.uppercase() ?: "W",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

/**
 * 상단 화면 헤더 (Apple Large Title + 우측 선택 액션)
 */
@Composable
fun AppleLargeHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = AppTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * 모달 바텀시트 상단 드래그 핸들
 */
@Composable
fun AppleSheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(AppTheme.colors.textTertiary.copy(alpha = 0.35f))
        )
    }
}
