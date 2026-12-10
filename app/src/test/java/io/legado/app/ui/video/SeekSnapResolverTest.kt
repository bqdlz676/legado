package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度条拖拽吸附状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：吸附向前 / 向后、恰好命中候选、容差边界含等、容差外原位定位、等距并列取
 * 时刻更小者、同刻取靠前下标、乱序表仍取最近、时长非正拒绝、容差非正拒绝、目标越界
 * （负 / 超时长 / NaN）拒绝、候选空拒绝、候选非有限拒绝、吸附后越界夹取（下界 / 上界）、
 * 时轴边界时刻放行、同输入幂等、事件归约（取消回 Idle、拒绝后继续喂有效事件）、默认容差
 * 常量为正。断言全部针对真实裁决结果，不断言恒真。
 */
class SeekSnapResolverTest {

    private val resolver = SeekSnapResolver

    private companion object {
        const val DURATION: Double = 10_000.0
        const val TOLERANCE: Double = 1_000.0
    }

    private fun evaluate(
        durationMs: Double = DURATION,
        targetTimeMs: Double,
        toleranceMs: Double = TOLERANCE,
        candidates: List<Double>,
    ) = resolver.evaluate(durationMs, targetTimeMs, toleranceMs, candidates)

    private fun rejectedReason(state: SeekSnapState): SeekSnapRejectReason {
        assertTrue("应落拒绝态，实际 $state", state is SeekSnapState.Rejected)
        return (state as SeekSnapState.Rejected).reason
    }

    // —— 吸附主路径 ——

    @Test
    fun `snap to earlier candidate within tolerance`() {
        val state = evaluate(targetTimeMs = 2_500.0, candidates = listOf(2_000.0, 6_000.0))
        assertTrue(state is SeekSnapState.Snapped)
        val snapped = state as SeekSnapState.Snapped
        assertEquals(2_000.0, snapped.candidateTimeMs, 0.0)
        assertEquals(0, snapped.candidateIndex)
        assertEquals(500.0, snapped.distanceMs, 0.0)
        assertEquals(2_500.0, snapped.targetTimeMs, 0.0)
    }

    @Test
    fun `snap to later candidate within tolerance`() {
        val state = evaluate(targetTimeMs = 5_500.0, candidates = listOf(2_000.0, 6_000.0))
        assertTrue(state is SeekSnapState.Snapped)
        val snapped = state as SeekSnapState.Snapped
        assertEquals(6_000.0, snapped.candidateTimeMs, 0.0)
        assertEquals(1, snapped.candidateIndex)
        assertEquals(500.0, snapped.distanceMs, 0.0)
    }

    @Test
    fun `snap exactly on candidate with zero distance`() {
        val state = evaluate(targetTimeMs = 6_000.0, candidates = listOf(2_000.0, 6_000.0))
        assertTrue(state is SeekSnapState.Snapped)
        val snapped = state as SeekSnapState.Snapped
        assertEquals(6_000.0, snapped.candidateTimeMs, 0.0)
        assertEquals(0.0, snapped.distanceMs, 0.0)
    }

    @Test
    fun `snap at tolerance boundary inclusive`() {
        val state = evaluate(targetTimeMs = 5_000.0, candidates = listOf(6_000.0))
        assertTrue("距离恰等于容差应按 <= 口径吸附，实际 $state", state is SeekSnapState.Snapped)
        val snapped = state as SeekSnapState.Snapped
        assertEquals(1_000.0, snapped.distanceMs, 0.0)
    }

    @Test
    fun `located one millisecond beyond tolerance`() {
        val state = evaluate(targetTimeMs = 4_999.0, candidates = listOf(6_000.0))
        assertTrue(state is SeekSnapState.Located)
        assertEquals(4_999.0, (state as SeekSnapState.Located).targetTimeMs, 0.0)
    }

    @Test
    fun `located keeps target unchanged outside tolerance`() {
        // 最近候选距离须严格大于容差 1000；1000 处候选距离 2000，8000 处距离 5000，均在带外。
        val state = evaluate(targetTimeMs = 3_000.0, candidates = listOf(1_000.0, 8_000.0))
        assertTrue(state is SeekSnapState.Located)
        assertEquals(3_000.0, (state as SeekSnapState.Located).targetTimeMs, 0.0)
    }

    @Test
    fun `tie equidistant picks earlier timestamp`() {
        val state = evaluate(targetTimeMs = 4_000.0, candidates = listOf(3_000.0, 5_000.0))
        assertTrue(state is SeekSnapState.Snapped)
        val snapped = state as SeekSnapState.Snapped
        assertEquals(3_000.0, snapped.candidateTimeMs, 0.0)
        assertEquals(0, snapped.candidateIndex)
    }

    @Test
    fun `tie same timestamp picks earlier list index`() {
        val state = evaluate(targetTimeMs = 4_000.0, candidates = listOf(4_000.0, 4_000.0))
        assertTrue(state is SeekSnapState.Snapped)
        assertEquals(0, (state as SeekSnapState.Snapped).candidateIndex)
    }

    @Test
    fun `unsorted candidate list still picks nearest`() {
        val state = evaluate(
            targetTimeMs = 5_200.0,
            candidates = listOf(8_000.0, 2_000.0, 5_000.0),
        )
        assertTrue(state is SeekSnapState.Snapped)
        val snapped = state as SeekSnapState.Snapped
        assertEquals(5_000.0, snapped.candidateTimeMs, 0.0)
        assertEquals(2, snapped.candidateIndex)
    }

    // —— 拒绝边界 ——

    @Test
    fun `reject zero duration`() {
        val reason = rejectedReason(evaluate(durationMs = 0.0, targetTimeMs = 1_000.0, candidates = listOf(500.0)))
        assertTrue(reason is SeekSnapRejectReason.NonPositiveDuration)
    }

    @Test
    fun `reject negative and NaN duration`() {
        val neg = rejectedReason(evaluate(durationMs = -1.0, targetTimeMs = 1_000.0, candidates = listOf(500.0)))
        assertTrue(neg is SeekSnapRejectReason.NonPositiveDuration)
        val nan = rejectedReason(evaluate(durationMs = Double.NaN, targetTimeMs = 1_000.0, candidates = listOf(500.0)))
        assertTrue(nan is SeekSnapRejectReason.NonPositiveDuration)
    }

    @Test
    fun `reject non positive tolerance`() {
        val zero = rejectedReason(evaluate(targetTimeMs = 1_000.0, toleranceMs = 0.0, candidates = listOf(500.0)))
        assertTrue(zero is SeekSnapRejectReason.NonPositiveTolerance)
        val neg = rejectedReason(evaluate(targetTimeMs = 1_000.0, toleranceMs = -50.0, candidates = listOf(500.0)))
        assertTrue(neg is SeekSnapRejectReason.NonPositiveTolerance)
    }

    @Test
    fun `reject target below zero`() {
        val reason = rejectedReason(evaluate(targetTimeMs = -1.0, candidates = listOf(500.0)))
        assertTrue(reason is SeekSnapRejectReason.TargetOutOfRange)
    }

    @Test
    fun `reject target above duration and NaN`() {
        val over = rejectedReason(evaluate(targetTimeMs = 10_001.0, candidates = listOf(500.0)))
        assertTrue(over is SeekSnapRejectReason.TargetOutOfRange)
        val nan = rejectedReason(evaluate(targetTimeMs = Double.NaN, candidates = listOf(500.0)))
        assertTrue(nan is SeekSnapRejectReason.TargetOutOfRange)
    }

    @Test
    fun `reject empty candidate list`() {
        val reason = rejectedReason(evaluate(targetTimeMs = 1_000.0, candidates = emptyList()))
        assertTrue(reason is SeekSnapRejectReason.EmptyCandidates)
    }

    @Test
    fun `reject non finite candidate`() {
        val reason = rejectedReason(evaluate(targetTimeMs = 1_000.0, candidates = listOf(Double.NaN)))
        assertTrue(reason is SeekSnapRejectReason.CandidateNotFinite)
    }

    // —— 越界夹取 ——

    @Test
    fun `clamp snapped candidate below zero`() {
        val state = evaluate(targetTimeMs = 0.0, candidates = listOf(-500.0))
        assertTrue(state is SeekSnapState.Clamped)
        val clamped = state as SeekSnapState.Clamped
        assertEquals(-500.0, clamped.clamp.originalMs, 0.0)
        assertEquals(0.0, clamped.clamp.clampedMs, 0.0)
        assertEquals(SeekSnapClampReason.BELOW_ZERO, clamped.clamp.reason)
    }

    @Test
    fun `clamp snapped candidate above duration`() {
        val state = evaluate(targetTimeMs = 10_000.0, candidates = listOf(10_500.0))
        assertTrue(state is SeekSnapState.Clamped)
        val clamped = state as SeekSnapState.Clamped
        assertEquals(10_500.0, clamped.clamp.originalMs, 0.0)
        assertEquals(DURATION, clamped.clamp.clampedMs, 0.0)
        assertEquals(SeekSnapClampReason.ABOVE_DURATION, clamped.clamp.reason)
    }

    @Test
    fun `target at timeline bounds accepted`() {
        val start = evaluate(targetTimeMs = 0.0, candidates = listOf(0.0))
        assertTrue(start is SeekSnapState.Snapped)
        val end = evaluate(targetTimeMs = DURATION, candidates = listOf(DURATION))
        assertTrue(end is SeekSnapState.Snapped)
    }

    // —— 确定性与事件归约 ——

    @Test
    fun `same input twice yields identical result`() {
        val first = evaluate(targetTimeMs = 2_500.0, candidates = listOf(2_000.0, 6_000.0))
        val second = evaluate(targetTimeMs = 2_500.0, candidates = listOf(2_000.0, 6_000.0))
        assertEquals(first, second)
    }

    @Test
    fun `cancel event returns idle`() {
        val state = resolver.reduce(SeekSnapState.Idle, SeekSnapEvent.Cancel)
        assertEquals(SeekSnapState.Idle, state)
    }

    @Test
    fun `reduce all keeps feeding after rejected event`() {
        val events = listOf(
            SeekSnapEvent.SeekRequest(DURATION, 1_000.0, TOLERANCE, emptyList()),
            SeekSnapEvent.SeekRequest(DURATION, 3_000.0, TOLERANCE, listOf(1_000.0, 8_000.0)),
        )
        val state = resolver.reduceAll(SeekSnapState.Idle, events)
        assertTrue(state is SeekSnapState.Located)
        assertEquals(3_000.0, (state as SeekSnapState.Located).targetTimeMs, 0.0)
    }

    @Test
    fun `empty event sequence returns initial`() {
        val state = resolver.reduceAll(SeekSnapState.Idle, emptyList())
        assertEquals(SeekSnapState.Idle, state)
    }

    @Test
    fun `default tolerance constant is positive`() {
        assertTrue(SeekSnapPolicy.DEFAULT_SNAP_TOLERANCE_MS > 0.0)
    }
}
