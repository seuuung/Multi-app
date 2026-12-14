package com.multiclone.app.engine.web

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebChromeBarsVisibilityControllerTest {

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
}
