package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度条悬停缩略图定位状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：起点 / 中点 / 终点、吸附向上 / 向下 / 平局取上、恰好落在采样点、末帧区夹取回报原值、
 * 末帧区等宽边界不夹取、时长 0 拒绝、位置负 / 大于 1 拒绝、采样间隔 0 / 负拒绝、序号超上限拒绝、
 * 吸附点超时长拒绝、末帧区负拒绝、同输入幂等、短时长一帧、大样本抽样、两轮确定序、事件归约与取消。
 * 断言全部针对真实裁决结果，不断言恒真。
 */
class SeekThumbResolverTest {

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
    fun `startPoint_locatedAtFirstSample`() {
        val state = evaluate(hoverRatio = 0.0)

        assertEquals(SeekThumbState.Located(timeMs = 0.0, sampleIndex = 0), state)
    }

    @Test
    fun `midPoint_locatedAtMiddleSample`() {
        val state = evaluate(hoverRatio = 0.5)

        assertEquals(SeekThumbState.Located(timeMs = 5_000.0, sampleIndex = 5), state)
    }

    @Test
    fun `endPoint_inEndZone_clampedToLastFrame`() {
        val state = evaluate(hoverRatio = 1.0)

        assertTrue(state is SeekThumbState.Clamped)
        val clamped = state as SeekThumbState.Clamped
        assertEquals(DURATION, clamped.originalTimeMs, 0.0)
        assertEquals(DURATION, clamped.clampedTimeMs, 0.0)
    }

    @Test
    fun `snapRoundsDown_toLowerSample`() {
        // 时刻 400ms，距 0 号采样点更近，吸附向下。
        val state = evaluate(hoverRatio = 0.04)

        assertEquals(SeekThumbState.Located(timeMs = 0.0, sampleIndex = 0), state)
    }

    @Test
    fun `snapRoundsUp_toUpperSample`() {
        // 时刻 600ms，距 1 号采样点更近，吸附向上。
        val state = evaluate(hoverRatio = 0.06)

        assertEquals(SeekThumbState.Located(timeMs = 1_000.0, sampleIndex = 1), state)
    }

    @Test
    fun `exactSamplePoint_keepsSameIndex`() {
        // 时刻 2000ms 恰好落在 2 号采样点，不产生二次偏移。
        val state = evaluate(hoverRatio = 0.2)

        assertEquals(SeekThumbState.Located(timeMs = 2_000.0, sampleIndex = 2), state)
    }

    @Test
    fun `endZoneClamp_reportsOriginalTime`() {
        // 时刻 9500ms，距终点 500ms < 末帧区 2000ms，夹取到末帧并回报原值。
        val state = evaluate(hoverRatio = 0.95, endZoneWidthMs = 2_000.0)

        assertTrue(state is SeekThumbState.Clamped)
        val clamped = state as SeekThumbState.Clamped
        assertEquals(9_500.0, clamped.originalTimeMs, 0.0)
        assertEquals(DURATION, clamped.clampedTimeMs, 0.0)
    }

    @Test
    fun `zeroDuration_rejected`() {
        val state = evaluate(durationMs = 0.0, hoverRatio = 0.5)

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.NonPositiveDuration)
    }

    @Test
    fun `negativePosition_rejected`() {
        val state = evaluate(hoverRatio = -0.1)

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.PositionOutOfRange)
    }

    @Test
    fun `ratioGreaterThanOne_rejected`() {
        val state = evaluate(hoverRatio = 1.2)

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.PositionOutOfRange)
    }

    @Test
    fun `zeroInterval_rejected`() {
        val state = evaluate(hoverRatio = 0.5, sampleIntervalMs = 0.0)

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.NonPositiveInterval)
    }

    @Test
    fun `negativeInterval_rejected`() {
        val state = evaluate(hoverRatio = 0.5, sampleIntervalMs = -100.0)

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.NonPositiveInterval)
    }

    @Test
    fun `sampleIndexOverLimit_rejected`() {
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
    fun `negativeEndZone_rejected`() {
        val state = evaluate(hoverRatio = 0.5, endZoneWidthMs = -1.0)

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.NegativeEndZone)
    }

    @Test
    fun `snappedPointBeyondDuration_rejected`() {
        // 时长 1000ms、间隔 600ms：终点吸附到 2 号点 = 1200ms，落在时长之外，网格无解。
        val state = evaluate(
            durationMs = 1_000.0,
            hoverRatio = 1.0,
            sampleIntervalMs = 600.0,
            endZoneWidthMs = 0.0,
        )

        assertTrue(state is SeekThumbState.Rejected)
        assertTrue(asRejected(state).reason is SeekThumbRejectReason.SampleIndexOutOfLimit)
    }

    @Test
    fun `idempotent_sameInputYieldsSameState`() {
        val first = evaluate(hoverRatio = 0.37)
        val second = evaluate(hoverRatio = 0.37)

        assertEquals(first, second)
    }

    @Test
    fun `shortDuration_singleFrame_locatedAtZero`() {
        // 时长 500ms、间隔 1000ms：全程不足一格，吸附到 0 号采样点。
        val state = evaluate(
            durationMs = 500.0,
            hoverRatio = 0.5,
            sampleIntervalMs = 1_000.0,
            endZoneWidthMs = 0.0,
        )

        assertEquals(SeekThumbState.Located(timeMs = 0.0, sampleIndex = 0), state)
    }

    @Test
    fun `largeSampleDeterministicOrder_twoPassesEqual`() {
        val ratios = (0..100).map { it / 100.0 }

        val firstPass = ratios.map { evaluate(hoverRatio = it, endZoneWidthMs = 0.0) }
        val secondPass = ratios.map { evaluate(hoverRatio = it, endZoneWidthMs = 0.0) }

        assertEquals(firstPass, secondPass)
        assertTrue(firstPass.all { it is SeekThumbState.Located || it is SeekThumbState.Clamped })
    }

    @Test
    fun `halfTieRoundsUp`() {
        // 时刻 500ms 恰在 0 / 1 号采样点中点，平局取上半格 → 1 号点。
        val state = evaluate(hoverRatio = 0.05)

        assertEquals(SeekThumbState.Located(timeMs = 1_000.0, sampleIndex = 1), state)
    }

    @Test
    fun `endZoneBoundary_equalWidth_notClamped`() {
        // 距终点恰为 1000ms，等于末帧区宽度：严格小于口径不夹取，走网格吸附。
        val state = evaluate(hoverRatio = 0.9, endZoneWidthMs = 1_000.0)

        assertEquals(SeekThumbState.Located(timeMs = 9_000.0, sampleIndex = 9), state)
    }

    @Test
    fun `zeroEndZone_endPointGoesThroughGridSnap`() {
        // 不设末帧区：终点直接吸附网格，不进夹取分支。
        val state = evaluate(hoverRatio = 1.0, endZoneWidthMs = 0.0)

        assertEquals(SeekThumbState.Located(timeMs = DURATION, sampleIndex = 10), state)
    }

    @Test
    fun `cancelEvent_resetsToIdle`() {
        val busy = resolver.reduce(SeekThumbState.Idle, SeekThumbEvent.HoverLocate(
            durationMs = DURATION,
            hoverRatio = 0.5,
            sampleIntervalMs = INTERVAL,
            endZoneWidthMs = END_ZONE,
        ))
        val afterCancel = resolver.reduce(busy, SeekThumbEvent.HoverCancel)

        assertTrue(busy is SeekThumbState.Located)
        assertEquals(SeekThumbState.Idle, afterCancel)
    }

    @Test
    fun `rejectedReason_carriesReadableDetail`() {
        val state = evaluate(durationMs = 0.0, hoverRatio = 0.5)

        val reason = asRejected(state).reason as SeekThumbRejectReason.NonPositiveDuration
        assertTrue(reason.detail.contains("时长"))
    }

    @Test
    fun `reduceAll_emptySequence_keepsInitial`() {
        val state = resolver.reduceAll(SeekThumbState.Idle, emptyList())

        assertEquals(SeekThumbState.Idle, state)
    }
}
