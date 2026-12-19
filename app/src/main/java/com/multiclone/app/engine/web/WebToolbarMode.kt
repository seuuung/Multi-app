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
