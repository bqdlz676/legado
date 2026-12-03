package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB211 · 播放区手势分区与亮度 / 音量调节（GestureZoneState / GestureZoneMachine）决策表回归 pin 测试。
 *
 * 本件只钉既有行为，不引入新语义：每条断言注释标注被 pin 的源码文件与行号；只用公开签名
 * （[GestureZoneMachine.evaluate] 与公开状态、通道、原因码、动作、策略常量），不反射私有成员、不新增 API。
 * 纯 JVM，不引平台 / androidx / 阅读页包类型。阈值沿用既有实现，不新增口径。
 *
 * 覆盖口径：策略常量现值、左半屏亮度 / 右半屏音量 / 中分线归属、短距临界阈值不认、横向主导不认、
 * 上下界夹取、屏高非正拒绝、落点越界拒绝、非有限屏宽拒绝、动作与已调节态一致、同输入确定序。
 */
class VideoPinGestureZoneContractTest {

    private val machine = GestureZoneMachine

    private companion object {
        const val SCREEN_W: Double = 1_080.0
        const val SCREEN_H: Double = 1_920.0
        const val HALF_W: Double = 540.0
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
    fun `policyConstants_pinnedToExistingSourceValues`() {
        // pin: GestureZoneState.kt:33 最小纵滑距离 = 24.0px；沿用既有实现，不新增口径。
        assertEquals(24.0, GestureZonePolicy.MIN_VERTICAL_SWIPE_PX, EPS)
        // pin: GestureZoneState.kt:41 每像素增量 = 0.01；沿用既有实现，不新增口径。
        assertEquals(0.01, GestureZonePolicy.INCREMENT_PER_PIXEL, EPS)
        // pin: GestureZoneState.kt:44 调节量下界 = 0.0；:47 上界 = 1.0；沿用既有实现，不新增口径。
        assertEquals(0.0, GestureZonePolicy.VALUE_MIN, EPS)
        assertEquals(1.0, GestureZonePolicy.VALUE_MAX, EPS)
    }

    @Test
    fun `mainPath_leftHalfUpSwipe_resolvesBrightness`() {
        // pin: GestureZoneMachine.kt:32 dy = 起点 y − 终点 y；:46 通道归属；:47 增量；:48 累加基线；:55 落 Adjusted。
        val result = machine.evaluate(
            swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 930.0, baseline = 0.5),
        )

        val state = adjusted(result)
        assertEquals(GestureChannel.BRIGHTNESS, state.channel)
        assertEquals(0.3, state.delta, EPS)
        assertEquals(0.8, state.targetValue, EPS)
    }

    @Test
    fun `rightHalf_startPoint_resolvesVolume`() {
        // pin: GestureZoneMachine.kt:92 起点横坐标 ≥ 屏宽半 → VOLUME。
        val result = machine.evaluate(swipe(startX = 880.0, startY = 960.0, endX = 880.0, endY = 900.0))

        assertEquals(GestureChannel.VOLUME, adjusted(result).channel)
    }

    @Test
    fun `halfBoundary_startOnLineBelongsToRightHalf`() {
        // pin: GestureZoneMachine.kt:92 分界口径 startX < 屏宽/2 为亮度，否则音量；恰在中分线归右半屏。
        val onLine = machine.evaluate(swipe(startX = HALF_W, startY = 960.0, endX = HALF_W, endY = 900.0))
        val leftNeighbor = machine.evaluate(
            swipe(startX = HALF_W - 1.0, startY = 960.0, endX = HALF_W - 1.0, endY = 900.0),
        )

        assertEquals(GestureChannel.VOLUME, adjusted(onLine).channel)
        assertEquals(GestureChannel.BRIGHTNESS, adjusted(leftNeighbor).channel)
    }

    @Test
    fun `shortVerticalAtExactThreshold_isUnrecognized`() {
        // pin: GestureZoneMachine.kt:38 短距判断为 abs(dy) <= 阈值；恰等于 24px 不认作调节手势。
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 936.0))

        assertTrue(result.state is GestureZoneState.Unrecognized)
        val reason = (result.state as GestureZoneState.Unrecognized).reason
        assertTrue(reason is UnrecognizedReason.ShortVerticalSwipe)
        assertEquals(24.0, (reason as UnrecognizedReason.ShortVerticalSwipe).verticalDy, EPS)
        assertEquals(GestureZonePolicy.MIN_VERTICAL_SWIPE_PX, reason.minThresholdPx, EPS)
    }

    @Test
    fun `horizontalDominantSwipe_isUnrecognized`() {
        // pin: GestureZoneMachine.kt:34 横向位移绝对值大于纵向 → HorizontalDominant；:96-99 动作保持。
        val result = machine.evaluate(swipe(startX = 200.0, startY = 960.0, endX = 320.0, endY = 930.0))

        assertTrue(result.state is GestureZoneState.Unrecognized)
        val reason = (result.state as GestureZoneState.Unrecognized).reason
        assertTrue(reason is UnrecognizedReason.HorizontalDominant)
        assertTrue(result.action is GestureZoneAction.Keep)
    }

    @Test
    fun `targetAboveUpperBound_isClampedToOne`() {
        // pin: GestureZoneMachine.kt:54 累加后夹取到 [VALUE_MIN, VALUE_MAX]；上界 1.0。
        val result = machine.evaluate(
            swipe(startX = 200.0, startY = 1_920.0, endX = 200.0, endY = 0.0, baseline = 0.9),
        )

        assertEquals(1.0, adjusted(result).targetValue, EPS)
    }

    @Test
    fun `targetBelowLowerBound_isClampedToZero`() {
        // pin: GestureZoneMachine.kt:54 夹取下界 0.0。
        val result = machine.evaluate(
            swipe(startX = 200.0, startY = 0.0, endX = 200.0, endY = 1_920.0, baseline = 0.1),
        )

        assertEquals(0.0, adjusted(result).targetValue, EPS)
    }

    @Test
    fun `reject_nonPositiveScreenHeight`() {
        // pin: GestureZoneMachine.kt:71-75 屏宽或屏高 ≤ 0 → NonPositiveScreenSize。
        val result = machine.evaluate(
            swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 900.0, height = 0.0),
        )

        assertTrue(result.state is GestureZoneState.Rejected)
        assertTrue(
            (result.state as GestureZoneState.Rejected).reason is GestureRejectReason.NonPositiveScreenSize
        )
    }

    @Test
    fun `reject_pointOutOfBounds`() {
        // pin: GestureZoneMachine.kt:76-79 落点 x/y 越出屏幕几何范围 → PointOutOfBounds。
        val result = machine.evaluate(swipe(startX = 1_200.0, startY = 960.0, endX = 200.0, endY = 900.0))

        assertTrue(result.state is GestureZoneState.Rejected)
        assertTrue(
            (result.state as GestureZoneState.Rejected).reason is GestureRejectReason.PointOutOfBounds
        )
    }

    @Test
    fun `reject_nonFiniteScreenWidth`() {
        // pin: GestureZoneMachine.kt:66-70 屏宽 / 屏高 / 基线含 NaN / ±Inf → NonFiniteValue。
        val result = machine.evaluate(
            swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 900.0, width = Double.NaN),
        )

        assertTrue(result.state is GestureZoneState.Rejected)
        assertTrue(
            (result.state as GestureZoneState.Rejected).reason is GestureRejectReason.NonFiniteValue
        )
    }

    @Test
    fun `applyAdjustmentAction_matchesAdjustedState`() {
        // pin: GestureZoneMachine.kt:56 ApplyAdjustment 携带与已调节态一致的通道与目标值。
        val result = machine.evaluate(
            swipe(startX = 200.0, startY = 960.0, endX = 200.0, endY = 930.0, baseline = 0.5),
        )
        val state = adjusted(result)
        val action = result.action as GestureZoneAction.ApplyAdjustment

        assertEquals(state.channel, action.channel)
        assertEquals(state.targetValue, action.targetValue, EPS)
    }

    @Test
    fun `determinism_repeatedEvaluationYieldsEqualResult`() {
        // pin: GestureZoneMachine.kt:24 纯函数裁决，同输入多次结果一致。
        val event = swipe(startX = 300.0, startY = 800.0, endX = 300.0, endY = 760.0, baseline = 0.3)

        assertEquals(machine.evaluate(event), machine.evaluate(event))
    }
}
