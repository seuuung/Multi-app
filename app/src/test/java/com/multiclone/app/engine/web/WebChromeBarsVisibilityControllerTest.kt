package com.multiclone.app.engine.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebChromeBarsVisibilityControllerTest {

    @Test
    fun partialDragSnapsBackAndFullDragCanBeReversed() {
        val controller = WebChromeBarsVisibilityController(100f, 60f, 20)
        controller.onTouchDown(0f, 200f)
        controller.onTouchMove(0f, 150f)
        assertEquals(0.5f, controller.hideProgress, 0.001f)
        controller.onTouchUpOrCancel()
        assertEquals(0f, controller.hideProgress, 0.001f)
        controller.onTouchDown(0f, 200f)
        controller.onTouchMove(0f, 90f)
        controller.onTouchMove(0f, 120f)
        assertEquals(0.5f, controller.hideProgress, 0.001f)
        controller.forceShow()
        assertEquals(0f, controller.hideProgress, 0.001f)
    }

    @Test
    fun manualModesKeepNavigationReachable() {
        fun layout(mode: WebToolbarMode) = mode.layout(false, false, false, false, false)
        assertEquals(WebToolbarLayout(true, true, false), layout(WebToolbarMode.ALWAYS))
        assertEquals(WebToolbarLayout(true, false, true), layout(WebToolbarMode.TOP))
        assertEquals(WebToolbarLayout(false, true, false), layout(WebToolbarMode.BOTTOM))
        for (mode in listOf(WebToolbarMode.AUTO, WebToolbarMode.HIDDEN, WebToolbarMode.FULLSCREEN)) {
            assertEquals(WebToolbarLayout(false, false, true), layout(mode))
            assertEquals(WebToolbarLayout(true, true, false), mode.layout(false, true, false, false, false))
            assertEquals(WebToolbarLayout(true, false, true), mode.layout(false, false, false, false, true))
        }
    }

    @Test
    fun textInputSuppressesBottomToolbarAndHandleInEveryMode() {
        for (mode in WebToolbarMode.entries) {
            assertEquals(WebToolbarLayout(true, false, false), mode.layout(true, true, true, false, false))
            assertEquals(WebToolbarLayout(true, false, false), mode.layout(true, false, false, true, true))
        }
    }

    @Test
    fun hidesOnDownwardScrollAndShowsOnUpwardScrollPastThresholds() {
        val controller = WebChromeBarsVisibilityController(
            hideDistancePx = 100f,
            showDistancePx = 60f,
            topRevealScrollYPx = 20
        )

        assertTrue(controller.areBarsVisible)

        // 임계값 미만 미세 움직임은 무시
        controller.onTouchDown(200f, 500f)
        assertTrue(controller.onTouchMove(200f, 450f))
        assertTrue(controller.areBarsVisible)

        // 누적 100px 이상 위로 드래그(아래로 스크롤) 시 숨김
        assertFalse(controller.onTouchMove(200f, 390f))
        assertFalse(controller.areBarsVisible)

        // 반대 방향으로 60px 이상 끌어내리면(위로 스크롤) 즉시 재표시
        assertTrue(controller.onTouchMove(200f, 460f))
        assertTrue(controller.areBarsVisible)
        controller.onTouchUpOrCancel()
    }

    @Test
    fun ignoresHorizontalSwipesAndMultiTouchPinchGestures() {
        val controller = WebChromeBarsVisibilityController(
            hideDistancePx = 80f,
            showDistancePx = 50f,
            topRevealScrollYPx = 20
        )

        // 가로 스와이프 우세 제스처는 무시
        controller.onTouchDown(100f, 500f)
        assertTrue(controller.onTouchMove(320f, 410f))
        assertTrue(controller.areBarsVisible)
        controller.onTouchUpOrCancel()

        // 핀치 줌 등 멀티터치 중에는 바 상태 유지
        controller.onTouchDown(200f, 500f)
        controller.onMultiTouch()
        assertTrue(controller.onTouchMove(200f, 300f))
        assertTrue(controller.areBarsVisible)
        controller.onTouchUpOrCancel()
    }

    @Test
    fun revealsBarsAtTopAndRespectsForceVisible() {
        val controller = WebChromeBarsVisibilityController(
            hideDistancePx = 80f,
            showDistancePx = 50f,
            topRevealScrollYPx = 24
        )

        // 플링으로 아래 스크롤 시 숨김
        assertFalse(controller.onNativeScrollChanged(scrollY = 220, oldScrollY = 100))
        assertFalse(controller.areBarsVisible)

        // 최상단 영역으로 복귀 시 자동 재표시
        assertTrue(controller.onNativeScrollChanged(scrollY = 12, oldScrollY = 200))
        assertTrue(controller.areBarsVisible)

        // 주소 편집·시트 등 강제 표시 중에는 숨김 차단
        controller.onTouchDown(200f, 500f)
        assertTrue(controller.onTouchMove(200f, 200f, forceVisible = true))
        assertTrue(controller.areBarsVisible)
    }

    @Test
    fun viewportPaddingExpandsToZeroWhenToolbarsAreHidden() {
        val visible = resolveWebViewportPadding(
            reserveTop = true,
            reserveBottom = true,
            statusBarTopPx = 80f,
            navBarBottomPx = 48f,
            topBarHeightPx = 120f,
            bottomBarHeightPx = 132f
        )
        assertEquals(200f, visible.topPx, 0.001f)
        assertEquals(180f, visible.bottomPx, 0.001f)

        val hidden = resolveWebViewportPadding(
            reserveTop = false,
            reserveBottom = false,
            statusBarTopPx = 80f,
            navBarBottomPx = 48f,
            topBarHeightPx = 120f,
            bottomBarHeightPx = 132f
        )
        assertEquals(0f, hidden.topPx, 0.001f)
        assertEquals(0f, hidden.bottomPx, 0.001f)

        val topOnly = resolveWebViewportPadding(
            reserveTop = true,
            reserveBottom = false,
            statusBarTopPx = 80f,
            navBarBottomPx = 48f,
            topBarHeightPx = 120f,
            bottomBarHeightPx = 132f
        )
        assertEquals(200f, topOnly.topPx, 0.001f)
        assertEquals(0f, topOnly.bottomPx, 0.001f)

        val bottomOnly = resolveWebViewportPadding(
            reserveTop = false,
            reserveBottom = true,
            statusBarTopPx = 80f,
            navBarBottomPx = 48f,
            topBarHeightPx = 120f,
            bottomBarHeightPx = 132f
        )
        assertEquals(0f, bottomOnly.topPx, 0.001f)
        assertEquals(180f, bottomOnly.bottomPx, 0.001f)
    }
}
