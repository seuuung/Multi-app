package com.multiclone.app.engine.web

enum class WebToolbarMode(val label: String) {
    ALWAYS("항상 표시"),
    AUTO("자동 숨김"),
    TOP("상단만 표시"),
    BOTTOM("하단만 표시"),
    HIDDEN("모두 숨김"),
    FULLSCREEN("전체화면");

    fun layout(
        autoVisible: Boolean,
        revealed: Boolean,
        editing: Boolean,
        keyboard: Boolean,
        showOrigin: Boolean
    ): WebToolbarLayout {
        val both = revealed || this == ALWAYS || (this == AUTO && autoVisible)
        val bottom = !editing && !keyboard && (both || this == BOTTOM)
        return WebToolbarLayout(
            top = both || editing || showOrigin || this == TOP,
            bottom = bottom,
            handle = !bottom && !keyboard && !editing
        )
    }
}

data class WebToolbarLayout(val top: Boolean, val bottom: Boolean, val handle: Boolean)

data class WebViewportPadding(val topPx: Float, val bottomPx: Float)

/**
 * 도구 바가 표시될 때만 시스템 바 + 도구 바 높이만큼 웹 본문 여백을 확보하고,
 * 도구 바가 숨겨지면 상·하단 시스템 바 뒤까지 웹 본문을 끝까지 확장합니다.
 */
fun resolveWebViewportPadding(
    reserveTop: Boolean,
    reserveBottom: Boolean,
    statusBarTopPx: Float,
    navBarBottomPx: Float,
    topBarHeightPx: Float,
    bottomBarHeightPx: Float
): WebViewportPadding = WebViewportPadding(
    topPx = if (reserveTop) (statusBarTopPx + topBarHeightPx).coerceAtLeast(0f) else 0f,
    bottomPx = if (reserveBottom) (navBarBottomPx + bottomBarHeightPx).coerceAtLeast(0f) else 0f
)
