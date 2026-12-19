package com.multiclone.app.engine.web

import kotlin.math.abs

/**
 * 웹 프로필 실행창의 상·하단 탐색 바 자동 숨김·재표시를 제어하는 순수 상태 머신입니다.
 *
 * 일반 웹사이트(WebView.scrollY 변경)와 SPA 내부 div 스크롤(WebView.scrollY 고정) 모두에서
 * 자연스럽게 동작하도록 터치 수직 드래그 델타와 네이티브 플링·최상단 복귀 감지를 결합합니다.
 */
class WebChromeBarsVisibilityController(
    private val hideDistancePx: Float = DEFAULT_HIDE_DISTANCE_PX,
    private val showDistancePx: Float = DEFAULT_SHOW_DISTANCE_PX,
    private val topRevealScrollYPx: Int = DEFAULT_TOP_REVEAL_SCROLL_Y_PX
) {
    var areBarsVisible: Boolean = true
        private set

    val hideProgress: Float
        get() = if (areBarsVisible) {
            (-accumulatedTouchDy / hideDistancePx).coerceIn(0f, 1f)
        } else {
            1f - (accumulatedTouchDy / showDistancePx).coerceIn(0f, 1f)
        }

    private var hasActiveTouch: Boolean = false
    private var isMultiTouch: Boolean = false
    private var lastTouchX: Float = 0f
    private var lastTouchY: Float = 0f
    private var accumulatedTouchDy: Float = 0f
    private var accumulatedNativeDy: Int = 0

    fun onTouchDown(x: Float, y: Float) {
        hasActiveTouch = true
        isMultiTouch = false
        lastTouchX = x
        lastTouchY = y
        accumulatedTouchDy = 0f
        accumulatedNativeDy = 0
    }

    fun onMultiTouch() {
        isMultiTouch = true
        accumulatedTouchDy = 0f
    }

    /**
     * 손가락을 위로 밀면(dy < 0, 아래로 스크롤) 상·하단 바를 숨기고,
     * 손가락을 아래로 끌어내리면(dy > 0, 위로 스크롤) 상·하단 바를 다시 표시합니다.
     */
    fun onTouchMove(x: Float, y: Float, forceVisible: Boolean = false): Boolean {
        if (forceVisible) {
            return forceShow()
        }
        if (!hasActiveTouch) {
            onTouchDown(x, y)
            return areBarsVisible
        }
        val dx = x - lastTouchX
        val dy = y - lastTouchY
        lastTouchX = x
        lastTouchY = y

        if (isMultiTouch) return areBarsVisible
        if (dy == 0f) return areBarsVisible
        if (abs(dx) > abs(dy) * HORIZONTAL_DOMINANCE_RATIO) {
            return areBarsVisible
        }

        accumulatedTouchDy = if ((accumulatedTouchDy > 0f && dy < 0f) || (accumulatedTouchDy < 0f && dy > 0f)) {
            dy
        } else {
            accumulatedTouchDy + dy
        }

        if (accumulatedTouchDy <= -hideDistancePx) {
            areBarsVisible = false
            accumulatedTouchDy = 0f
        } else if (accumulatedTouchDy >= showDistancePx) {
            areBarsVisible = true
            accumulatedTouchDy = 0f
        }
        return areBarsVisible
    }

    fun onTouchUpOrCancel() {
        hasActiveTouch = false
        isMultiTouch = false
        accumulatedTouchDy = 0f
    }

    /**
     * 네이티브 WebView 스크롤 콜백으로 최상단 복귀 및 손가락을 뗀 뒤 플링 관성을 반영합니다.
     * 터치 드래그 중에는 델타 이중 누적을 피하기 위해 최상단 복귀만 처리합니다.
     */
    fun onNativeScrollChanged(
        scrollY: Int,
        oldScrollY: Int,
        forceVisible: Boolean = false
    ): Boolean {
        if (forceVisible) {
            return forceShow()
        }
        if (scrollY <= topRevealScrollYPx) {
            return forceShow()
        }
        if (hasActiveTouch) {
            return areBarsVisible
        }
        val delta = scrollY - oldScrollY
        if (delta == 0) return areBarsVisible

        accumulatedNativeDy = if ((accumulatedNativeDy > 0 && delta < 0) || (accumulatedNativeDy < 0 && delta > 0)) {
            delta
        } else {
            accumulatedNativeDy + delta
        }

        if (accumulatedNativeDy >= hideDistancePx) {
            areBarsVisible = false
            accumulatedNativeDy = 0
        } else if (accumulatedNativeDy <= -showDistancePx) {
            areBarsVisible = true
            accumulatedNativeDy = 0
        }
        return areBarsVisible
    }

    fun forceShow(): Boolean {
        areBarsVisible = true
        accumulatedTouchDy = 0f
        accumulatedNativeDy = 0
        return true
    }

    companion object {
        private const val HORIZONTAL_DOMINANCE_RATIO = 1.15f
        private const val DEFAULT_HIDE_DISTANCE_PX = 108f
        private const val DEFAULT_SHOW_DISTANCE_PX = 66f
        private const val DEFAULT_TOP_REVEAL_SCROLL_Y_PX = 36
    }
}
