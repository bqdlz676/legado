package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画中画窗口位置与吸附状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：屏内原位不变 / 四向越界钳回 / 左下双向越界钳回 / 左右上下吸附 / 阈值边界（等于阈值吸附、
 * 超出阈值不吸附）/ 左右优先于上下 / 宽高非正拒绝 / NaN 与 Inf 拒绝 / 屏幕尺寸非法拒绝 /
 * 超小窗口拒绝 / 同输入幂等 / 拒绝时保留原态。断言全部针对真实裁决结果。
 */
class PipPositionMachineTest {

    private val machine = PipPositionMachine

    private companion object {
        const val SCREEN_W: Double = 1080.0
        const val SCREEN_H: Double = 1920.0
        const val WINDOW_W: Double = 320.0
        const val WINDOW_H: Double = 200.0
        const val MARGIN: Double = 8.0
    }

    private fun rect(
        left: Double,
        top: Double,
        width: Double = WINDOW_W,
        height: Double = WINDOW_H,
    ) = PipRect(left = left, top = top, width = width, height = height)

    @Test
    fun `locatedInBounds_keepsOriginalRect`() {
        val state = machine.evaluate(rect(400.0, 600.0), SCREEN_W, SCREEN_H)

        assertEquals(PipPositionState.Located(rect(400.0, 600.0)), state)
    }

    @Test
    fun `clampedBack_leftOverflow_pulledToLeftMargin`() {
        val state = machine.evaluate(rect(-50.0, 600.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.ClampedBack)
        val clamped = (state as PipPositionState.ClampedBack)
        assertEquals(-50.0, clamped.original.left, 0.0)
        assertEquals(MARGIN, clamped.clamped.left, 0.0)
        assertEquals(600.0, clamped.clamped.top, 0.0)
    }

    @Test
    fun `clampedBack_rightOverflow_pulledToRightMargin`() {
        val state = machine.evaluate(rect(980.0, 600.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.ClampedBack)
        val clamped = (state as PipPositionState.ClampedBack)
        assertEquals(SCREEN_W - MARGIN - WINDOW_W, clamped.clamped.left, 0.0)
    }

    @Test
    fun `clampedBack_topOverflow_pulledToTopMargin`() {
        val state = machine.evaluate(rect(400.0, -30.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.ClampedBack)
        val clamped = (state as PipPositionState.ClampedBack)
        assertEquals(MARGIN, clamped.clamped.top, 0.0)
    }

    @Test
    fun `clampedBack_bottomOverflow_pulledToBottomMargin`() {
        val state = machine.evaluate(rect(400.0, 1860.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.ClampedBack)
        val clamped = (state as PipPositionState.ClampedBack)
        assertEquals(SCREEN_H - MARGIN - WINDOW_H, clamped.clamped.top, 0.0)
    }

    @Test
    fun `clampedBack_bottomLeftBothOverflow_clampedOnBothAxes`() {
        val state = machine.evaluate(rect(-40.0, 1900.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.ClampedBack)
        val clamped = (state as PipPositionState.ClampedBack)
        assertEquals(-40.0, clamped.original.left, 0.0)
        assertEquals(1900.0, clamped.original.top, 0.0)
        assertEquals(MARGIN, clamped.clamped.left, 0.0)
        assertEquals(SCREEN_H - MARGIN - WINDOW_H, clamped.clamped.top, 0.0)
    }

    @Test
    fun `snappedToLeft_whenNearLeftEdge`() {
        val state = machine.evaluate(rect(10.0, 600.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Snapped)
        val snapped = state as PipPositionState.Snapped
        assertEquals(SnapEdge.LEFT, snapped.edge)
        assertEquals(MARGIN, snapped.rect.left, 0.0)
        assertEquals(600.0, snapped.rect.top, 0.0)
    }

    @Test
    fun `snappedToRight_whenNearRightEdge`() {
        val state = machine.evaluate(rect(748.0, 600.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Snapped)
        val snapped = state as PipPositionState.Snapped
        assertEquals(SnapEdge.RIGHT, snapped.edge)
        assertEquals(SCREEN_W - MARGIN - WINDOW_W, snapped.rect.left, 0.0)
    }

    @Test
    fun `snappedToTop_whenNearTopEdge`() {
        val state = machine.evaluate(rect(400.0, 12.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Snapped)
        val snapped = state as PipPositionState.Snapped
        assertEquals(SnapEdge.TOP, snapped.edge)
        assertEquals(MARGIN, snapped.rect.top, 0.0)
    }

    @Test
    fun `snappedToBottom_whenNearBottomEdge`() {
        val state = machine.evaluate(rect(400.0, 1710.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Snapped)
        val snapped = state as PipPositionState.Snapped
        assertEquals(SnapEdge.BOTTOM, snapped.edge)
        assertEquals(SCREEN_H - MARGIN - WINDOW_H, snapped.rect.top, 0.0)
    }

    @Test
    fun `snapThresholdBoundary_equalThresholdSnaps_overThresholdStaysLocated`() {
        // 等于阈值：按 `<=` 口径吸附到左边。
        val atBoundary = machine.evaluate(rect(24.0, 600.0), SCREEN_W, SCREEN_H)
        assertTrue(atBoundary is PipPositionState.Snapped)
        assertEquals(SnapEdge.LEFT, (atBoundary as PipPositionState.Snapped).edge)

        // 超出阈值 1px：不吸附，原位保留。
        val overBoundary = machine.evaluate(rect(25.0, 600.0), SCREEN_W, SCREEN_H)
        assertEquals(PipPositionState.Located(rect(25.0, 600.0)), overBoundary)
    }

    @Test
    fun `horizontalSnapTakesPriorityOverVertical`() {
        // 同时靠近左边与上边：左右优先于上下，应吸附到左边而非上边。
        val state = machine.evaluate(rect(10.0, 10.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Snapped)
        assertEquals(SnapEdge.LEFT, (state as PipPositionState.Snapped).edge)
    }

    @Test
    fun `reject_nonPositiveWidth`() {
        val state = machine.evaluate(rect(400.0, 600.0, width = 0.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Rejected)
        assertTrue((state as PipPositionState.Rejected).reason is PipRejectReason.NonPositiveWidth)
    }

    @Test
    fun `reject_nonPositiveHeight`() {
        val state = machine.evaluate(rect(400.0, 600.0, height = -4.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Rejected)
        assertTrue((state as PipPositionState.Rejected).reason is PipRejectReason.NonPositiveHeight)
    }

    @Test
    fun `reject_nanCoordinate`() {
        val state = machine.evaluate(rect(Double.NaN, 600.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Rejected)
        assertTrue((state as PipPositionState.Rejected).reason is PipRejectReason.NonFiniteRect)
    }

    @Test
    fun `reject_infiniteCoordinate`() {
        val state = machine.evaluate(rect(400.0, Double.POSITIVE_INFINITY), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Rejected)
        assertTrue((state as PipPositionState.Rejected).reason is PipRejectReason.NonFiniteRect)
    }

    @Test
    fun `reject_illegalScreenSize_zeroAndNegative`() {
        val zeroWidth = machine.evaluate(rect(400.0, 600.0), 0.0, SCREEN_H)
        assertTrue(zeroWidth is PipPositionState.Rejected)
        assertTrue(
            (zeroWidth as PipPositionState.Rejected).reason is PipRejectReason.IllegalScreenSize,
        )

        val negativeHeight = machine.evaluate(rect(400.0, 600.0), SCREEN_W, -1.0)
        assertTrue(negativeHeight is PipPositionState.Rejected)
        assertTrue(
            (negativeHeight as PipPositionState.Rejected).reason is PipRejectReason.IllegalScreenSize,
        )
    }

    @Test
    fun `reject_windowTooSmall`() {
        val state = machine.evaluate(rect(400.0, 600.0, width = 40.0), SCREEN_W, SCREEN_H)

        assertTrue(state is PipPositionState.Rejected)
        assertTrue((state as PipPositionState.Rejected).reason is PipRejectReason.WindowTooSmall)
    }

    @Test
    fun `evaluate_isIdempotentForSameInput`() {
        val first = machine.evaluate(rect(10.0, 600.0), SCREEN_W, SCREEN_H)
        val second = machine.evaluate(rect(10.0, 600.0), SCREEN_W, SCREEN_H)

        assertEquals(first, second)

        // 对已吸附结果再裁决一次，落点不变（吸附态可重入）。
        val reentry = machine.evaluate((first as PipPositionState.Snapped).rect, SCREEN_W, SCREEN_H)
        assertEquals(first, reentry)
    }

    @Test
    fun `reduce_rejectedEventKeepsPriorState`() {
        val prior = PipPositionState.Located(rect(400.0, 600.0))
        val result = machine.reduce(
            prior,
            PipPositionEvent.DragEnded(rect(400.0, 600.0, width = 0.0), SCREEN_W, SCREEN_H),
        )

        assertEquals(prior, result.next)
        assertTrue(result.action is PipPositionAction.Rejected)
    }
}
