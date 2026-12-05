package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放区手势分区与亮度 / 音量调节状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：左半屏亮度 / 右半屏音量 / 中分线归属 / 纵向小幅不认 / 横向主导不认 / 横竖等幅不归横向 /
 * 上滑增 / 下滑减 / 夹取上界 / 夹取下界 / 单次大位移只夹取一次 / 连续两次滑动累加 / 屏宽 0 拒绝 /
 * 落点越界拒绝 / 坐标 NaN 拒绝 / 基线 NaN 拒绝 / 同输入幂等 / 多次重复裁决结果一致（确定序）/
 * 拒绝动作携带同一原因码。断言全部针对真实裁决结果。
 */
class GestureZoneMachineTest {

    private val machine = GestureZoneMachine

    private companion object {
        const val SCREEN_W: Double = 1080.0
        const val SCREEN_H: Double = 1920.0
        const val HALF_W: Double = 540.0
        const val MIN_VERTICAL_PX: Double = 24.0
        const val INC_PER_PX: Double = 0.01
        const val EPS: Double = 1e-9
    }

    private fun swipe(
        startX: Double,
        startY: Double,
        endX: Double,
        endY: Double,
        baseline: Double = 0.0,
        width: Double = SCREEN_W,
        height: Double = SCREEN_H,
    ): GestureZoneEvent.SwipeGesture = GestureZoneEvent.SwipeGesture(
        start = GesturePoint(startX, startY),
        end = GesturePoint(endX, endY),
        screenWidth = width,
        screenHeight = height,
        baseline = baseline,
    )

    private fun adjusted(result: GestureZoneResult): GestureZoneState.Adjusted {
        assertTrue(result.state is GestureZoneState.Adjusted)
        return result.state as GestureZoneState.Adjusted
    }

    @Test
    fun `leftHalf_startPoint_resolvesToBrightnessChannel`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 900.0))

        val state = adjusted(result)
        assertEquals(GestureChannel.BRIGHTNESS, state.channel)
        assertEquals(0.6, state.targetValue, EPS)
    }

    @Test
    fun `rightHalf_startPoint_resolvesToVolumeChannel`() {
        val result = machine.evaluate(swipe(startX = 880.0, startY = 960.0, endX = 880.0, endY = 900.0))

        val state = adjusted(result)
        assertEquals(GestureChannel.VOLUME, state.channel)
        assertEquals(0.6, state.targetValue, EPS)
    }

    @Test
    fun `shortVerticalSwipe_isUnrecognized`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 950.0))

        assertTrue(result.state is GestureZoneState.Unrecognized)
        val reason = (result.state as GestureZoneState.Unrecognized).reason
        assertTrue(reason is UnrecognizedReason.ShortVerticalSwipe)
        assertEquals(10.0, (reason as UnrecognizedReason.ShortVerticalSwipe).verticalDy, EPS)
        assertEquals(MIN_VERTICAL_PX, reason.minThresholdPx, EPS)
    }

    @Test
    fun `horizontalDominantSwipe_isUnrecognized`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 320.0, endY = 930.0))

        assertTrue(result.state is GestureZoneState.Unrecognized)
        val reason = (result.state as GestureZoneState.Unrecognized).reason
        assertTrue(reason is UnrecognizedReason.HorizontalDominant)
        assertEquals(120.0, (reason as UnrecognizedReason.HorizontalDominant).horizontalDx, EPS)
    }

    @Test
    fun `swipeUp_increasesTargetValue`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 930.0, baseline = 0.5))

        val state = adjusted(result)
        assertEquals(GestureChannel.BRIGHTNESS, state.channel)
        assertEquals(0.8, state.targetValue, EPS)
        assertEquals(30.0 * INC_PER_PX, state.delta, EPS)
    }

    @Test
    fun `swipeDown_decreasesTargetValue`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 990.0, baseline = 0.5))

        val state = adjusted(result)
        assertEquals(GestureChannel.BRIGHTNESS, state.channel)
        assertEquals(0.2, state.targetValue, EPS)
        assertEquals(-30.0 * INC_PER_PX, state.delta, EPS)
    }

    @Test
    fun `targetAboveUpperBound_isClampedToOne`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 860.0, baseline = 0.9))

        val state = adjusted(result)
        assertEquals(1.0, state.targetValue, EPS)
    }

    @Test
    fun `targetBelowLowerBound_isClampedToZero`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 1060.0, baseline = 0.1))

        val state = adjusted(result)
        assertEquals(0.0, state.targetValue, EPS)
    }

    @Test
    fun `zeroScreenWidth_isRejected`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 900.0, width = 0.0))

        assertTrue(result.state is GestureZoneState.Rejected)
        val reason = (result.state as GestureZoneState.Rejected).reason
        assertTrue(reason is GestureRejectReason.NonPositiveScreenSize)
    }

    @Test
    fun `startPointOutOfBounds_isRejected`() {
        val result = machine.evaluate(swipe(startX = 1200.0, startY = 960.0, endX = 200.0, endY = 900.0))

        assertTrue(result.state is GestureZoneState.Rejected)
        val reason = (result.state as GestureZoneState.Rejected).reason
        assertTrue(reason is GestureRejectReason.PointOutOfBounds)
    }

    @Test
    fun `endPointOutOfBounds_isRejected`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 2000.0))

        val reason = (result.state as GestureZoneState.Rejected).reason
        assertTrue(reason is GestureRejectReason.PointOutOfBounds)
    }

    @Test
    fun `nanCoordinate_isRejected`() {
        val result = machine.evaluate(swipe(startX = Double.NaN, startY = 960.0, endX = 200.0, endY = 900.0))

        assertTrue(result.state is GestureZoneState.Rejected)
        val reason = (result.state as GestureZoneState.Rejected).reason
        assertTrue(reason is GestureRejectReason.NonFiniteValue)
    }

    @Test
    fun `nanBaseline_isRejected`() {
        val result = machine.evaluate(
            swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 900.0, baseline = Double.NaN),
        )

        val reason = (result.state as GestureZoneState.Rejected).reason
        assertTrue(reason is GestureRejectReason.NonFiniteValue)
    }

    @Test
    fun `sameInput_repeatedEvaluation_isIdempotent`() {
        val event = swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 930.0, baseline = 0.5)

        assertEquals(machine.evaluate(event), machine.evaluate(event))
    }

    @Test
    fun `halfBoundaryPoint_belongsToRightHalf`() {
        val boundary = machine.evaluate(swipe(startX = HALF_W, startY = 960.0, endX = HALF_W, endY = 900.0))
        val leftNeighbor = machine.evaluate(swipe(startX = HALF_W - 1.0, startY = 960.0, endX = HALF_W - 1.0, endY = 900.0))

        assertEquals(GestureChannel.VOLUME, adjusted(boundary).channel)
        assertEquals(GestureChannel.BRIGHTNESS, adjusted(leftNeighbor).channel)
    }

    @Test
    fun `twoConsecutiveSwipes_accumulateBaseline`() {
        val first = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 930.0, baseline = 0.2))
        val firstTarget = adjusted(first).targetValue
        assertEquals(0.5, firstTarget, EPS)

        val second = machine.evaluate(
            swipe(startX = 200.0, startY = 930.0, endX = 200.0, endY = 900.0, baseline = firstTarget),
        )
        assertEquals(0.8, adjusted(second).targetValue, EPS)
    }

    @Test
    fun `singleSwipeHugeDisplacement_clampsOnce`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 1920.0, endX = 200.0, endY = 0.0))

        val state = adjusted(result)
        assertEquals(1.0, state.targetValue, EPS)
        assertEquals(1920.0 * INC_PER_PX, state.delta, EPS)
    }

    @Test
    fun `repeatedEvaluation_fiveTimes_resultsStayDeterministic`() {
        val event = swipe(startX = 300.0, startY = 800.0, endX = 300.0, endY = 760.0, baseline = 0.3)
        val first = machine.evaluate(event)

        repeat(4) {
            assertEquals(first, machine.evaluate(event))
        }
        assertEquals(GestureChannel.BRIGHTNESS, adjusted(first).channel)
        assertEquals(0.7, adjusted(first).targetValue, EPS)
    }

    @Test
    fun `equalHorizontalAndVerticalMagnitude_notTreatedAsHorizontal`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 230.0, endY = 930.0))

        val state = adjusted(result)
        assertEquals(GestureChannel.BRIGHTNESS, state.channel)
        assertEquals(30.0 * INC_PER_PX, state.delta, EPS)
    }

    @Test
    fun `rejectedResultAction_carriesSameReason`() {
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 900.0, width = 0.0))

        val state = result.state as GestureZoneState.Rejected
        val action = result.action as GestureZoneAction.Rejected
        assertEquals(state.reason, action.reason)
    }
}
