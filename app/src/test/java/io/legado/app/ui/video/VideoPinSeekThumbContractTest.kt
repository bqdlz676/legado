package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB211 · 进度条悬停缩略图定位（SeekThumbState / SeekThumbResolver）决策表回归 pin 测试。
 *
 * 本件只钉既有行为，不引入新语义：每条断言注释标注被 pin 的源码文件与行号；只用公开签名
 * （[SeekThumbResolver.evaluate] / [SeekThumbResolver.reduce] / [SeekThumbResolver.reduceAll]
 * 与公开状态、原因码、策略常量），不反射私有成员、不新增 API。纯 JVM，不引平台 / androidx / 阅读页包类型。
 * 阈值沿用既有实现，不新增口径。
 *
 * 覆盖口径：策略常量现值、正常定位路径、上限序号触顶（含）、末帧区等宽边界不夹取、五条拒绝分支、
 * 非有限值并入同条拒绝分支、同输入幂等与两轮确定序。
 */
class VideoPinSeekThumbContractTest {

    private val resolver = SeekThumbResolver

    private companion object {
        const val DURATION: Double = 10_000.0
        const val INTERVAL: Double = 1_000.0
        const val END_ZONE: Double = 1_000.0
    }

    private fun evaluate(
        durationMs: Double = DURATION,
        hoverRatio: Double,
        sampleIntervalMs: Double = INTERVAL,
        endZoneWidthMs: Double = END_ZONE,
    ) = resolver.evaluate(durationMs, hoverRatio, sampleIntervalMs, endZoneWidthMs)

    private fun asRejected(state: SeekThumbState): SeekThumbState.Rejected =
        state as SeekThumbState.Rejected

    @Test
    fun `policyConstants_pinnedToExistingSourceValues`() {
        // pin: SeekThumbState.kt:29 采样序号上限（含）= 100；沿用既有实现，不新增口径。
        assertEquals(100, SeekThumbPolicy.MAX_SAMPLE_INDEX)
        // pin: SeekThumbState.kt:37 末帧区宽度自然下界 = 0.0；沿用既有实现，不新增口径。
        assertEquals(0.0, SeekThumbPolicy.MIN_END_ZONE_WIDTH_MS, 1e-12)
    }

    @Test
    fun `mainPath_midPoint_locatedAndSnappedToGrid`() {
        // pin: SeekThumbResolver.kt:36 时刻 = 位置 × 时长；:46 序号 = 时刻 / 间隔；:47 半吸附；:66 落 Located。
        val state = evaluate(hoverRatio = 0.5)

        assertEquals(SeekThumbState.Located(timeMs = 5_000.0, sampleIndex = 5), state)
    }

    @Test
    fun `upperLimitSampleIndexExactlyOneHundred_isAccepted`() {
        // pin: SeekThumbResolver.kt:49 序号上限判断为闭区间（> 上限才拒绝）；:57 吸附时刻；:66 落 Located。
        // 时长 100000ms、间隔 1000ms、终点吸附到 100 号点，恰触上限仍接受。
        val state = evaluate(
            durationMs = 100_000.0,
            hoverRatio = 1.0,
            sampleIntervalMs = 1_000.0,
            endZoneWidthMs = 0.0,
        )

        assertEquals(SeekThumbState.Located(timeMs = 100_000.0, sampleIndex = 100), state)
    }

    @Test
    fun `endZoneEqualWidthBoundary_isNotClamped`() {
        // pin: SeekThumbResolver.kt:39 末帧区为严格 `<` 口径：距终点恰等于区宽不进夹取，走网格吸附。
        val state = evaluate(hoverRatio = 0.9, endZoneWidthMs = 1_000.0)

        assertEquals(SeekThumbState.Located(timeMs = 9_000.0, sampleIndex = 9), state)
    }

    @Test
    fun `reject_nonPositiveDuration_zeroAndNaNBothRejected`() {
        // pin: SeekThumbResolver.kt:109-113 时长非有限或 ≤0 → NonPositiveDuration；SeekThumbState.kt:53。
        val zero = evaluate(durationMs = 0.0, hoverRatio = 0.5)
        val nan = evaluate(durationMs = Double.NaN, hoverRatio = 0.5)

        assertTrue(zero is SeekThumbState.Rejected)
        assertTrue(asRejected(zero).reason is SeekThumbRejectReason.NonPositiveDuration)
        assertTrue(nan is SeekThumbState.Rejected)
        assertTrue(asRejected(nan).reason is SeekThumbRejectReason.NonPositiveDuration)
    }

    @Test
    fun `reject_nonPositiveInterval`() {
        // pin: SeekThumbResolver.kt:114-118 采样间隔非有限或 ≤0 → NonPositiveInterval；SeekThumbState.kt:59。
        val state = evaluate(hoverRatio = 0.5, sampleIntervalMs = 0.0)

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.NonPositiveInterval)
    }

    @Test
    fun `reject_negativeEndZone`() {
        // pin: SeekThumbResolver.kt:119-123 末帧区宽度为负或非有限 → NegativeEndZone；SeekThumbState.kt:65。
        val state = evaluate(hoverRatio = 0.5, endZoneWidthMs = -1.0)

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.NegativeEndZone)
    }

    @Test
    fun `reject_positionOutOfRange_belowZeroAndAboveOne`() {
        // pin: SeekThumbResolver.kt:124-128 位置越界（<0 或 >1，含非有限）→ PositionOutOfRange；SeekThumbState.kt:56。
        val below = evaluate(hoverRatio = -0.1)
        val above = evaluate(hoverRatio = 1.2)

        assertTrue(below is SeekThumbState.Rejected)
        assertTrue(asRejected(below).reason is SeekThumbRejectReason.PositionOutOfRange)
        assertTrue(above is SeekThumbState.Rejected)
        assertTrue(asRejected(above).reason is SeekThumbRejectReason.PositionOutOfRange)
    }

    @Test
    fun `reject_sampleIndexOverLimit`() {
        // pin: SeekThumbResolver.kt:49-55 序号超上限 → SampleIndexOutOfLimit；SeekThumbState.kt:62。
        // 100000ms / 100ms = 序号 1000，超出上限 100。
        val state = evaluate(
            durationMs = 100_000.0,
            hoverRatio = 1.0,
            sampleIntervalMs = 100.0,
            endZoneWidthMs = 0.0,
        )

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.SampleIndexOutOfLimit)
    }

    @Test
    fun `determinism_sameInputAndReduceAllTwoPassesEqual`() {
        // pin: SeekThumbResolver.kt:88-97 reduceAll 顺序归约；:82 HoverCancel 回 Idle；同输入两次逐位一致。
        val first = evaluate(hoverRatio = 0.37)
        val second = evaluate(hoverRatio = 0.37)
        assertEquals(first, second)

        val events = listOf<SeekThumbEvent>(
            SeekThumbEvent.HoverLocate(DURATION, 0.4, INTERVAL, END_ZONE),
            SeekThumbEvent.HoverCancel,
            SeekThumbEvent.HoverLocate(DURATION, 0.6, INTERVAL, END_ZONE),
        )
        val passOne = resolver.reduceAll(SeekThumbState.Idle, events)
        val passTwo = resolver.reduceAll(SeekThumbState.Idle, events)

        assertEquals(passOne, passTwo)
        assertTrue(passOne is SeekThumbState.Located)
    }
}
