package io.legado.app.ui.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帧时预算与掉帧判定单测：纯 JVM，只用 org.junit 与 kotlin stdlib，
 * 不引用任何平台类型，不读资源（避免测试类 NoClassDefFoundError）。
 *
 * 覆盖口径：三档刷新率预算、单帧帧内 / 掉帧、连续计数清零与自增、降级锁存与锁存保持、
 * 六类拒绝分支（刷新率非法 / 帧耗时为负 / 超上限 / 计数为负 / 空窗口 / 阈值越界）、
 * 拒绝态不复活、批量窗口折叠累计。
 */
class FrameBudgetJudgerTest {

    private val delta = 1e-6f

    private fun trackingState(
        hz: Int = 60,
        threshold: Int = FrameBudgetLimits.DEFAULT_DEGRADE_THRESHOLD,
    ): FrameBudgetState.Tracking =
        FrameBudgetJudger.initial(hz, threshold) as FrameBudgetState.Tracking

    @Test
    fun `budget for sixty hertz is about sixteen point six seven millisecond`() {
        assertEquals(1000f / 60f, FrameRefreshRate.RATE_60.budgetMs, delta)
    }

    @Test
    fun `budget for ninety hertz is about eleven point one one millisecond`() {
        assertEquals(1000f / 90f, FrameRefreshRate.RATE_90.budgetMs, delta)
    }

    @Test
    fun `budget for one hundred twenty hertz is about eight point three three millisecond`() {
        assertEquals(1000f / 120f, FrameRefreshRate.RATE_120.budgetMs, delta)
    }

    @Test
    fun `frame equal to budget counts on time without dropping`() {
        val config = FrameBudgetConfig(FrameRefreshRate.RATE_60, 3)
        val verdict = FrameBudgetJudger.judge(config, FrameRefreshRate.RATE_60.budgetMs)
        assertTrue(verdict is FrameBudgetVerdict.OnTime)
    }

    @Test
    fun `frame over budget counts dropped with positive overshoot`() {
        val config = FrameBudgetConfig(FrameRefreshRate.RATE_60, 3)
        val verdict = FrameBudgetJudger.judge(config, 20f)
        assertTrue(verdict is FrameBudgetVerdict.Dropped)
        verdict as FrameBudgetVerdict.Dropped
        assertTrue(verdict.overMs > 0f)
        assertEquals(20f - FrameRefreshRate.RATE_60.budgetMs, verdict.overMs, delta)
    }

    @Test
    fun `on time frame resets consecutive drop counter`() {
        var state: FrameBudgetState = trackingState()
        state = FrameBudgetJudger.recordFrame(state, 30f)
        state = FrameBudgetJudger.recordFrame(state, 30f)
        state = FrameBudgetJudger.recordFrame(state, 10f)
        state as FrameBudgetState.Tracking
        assertEquals(0, state.consecutiveDrops)
        assertEquals(3, state.totalFrames)
        assertEquals(2, state.droppedFrames)
    }

    @Test
    fun `three consecutive drops latch degradation at default threshold`() {
        var state: FrameBudgetState = trackingState(threshold = 3)
        repeat(3) { state = FrameBudgetJudger.recordFrame(state, 30f) }
        state as FrameBudgetState.Tracking
        assertTrue(state.degraded)
        assertEquals(3, state.consecutiveDrops)
        assertEquals(3, state.droppedFrames)
    }

    @Test
    fun `single dropped frame below threshold does not degrade`() {
        var state: FrameBudgetState = trackingState(threshold = 3)
        state = FrameBudgetJudger.recordFrame(state, 30f)
        state as FrameBudgetState.Tracking
        assertFalse(state.degraded)
        assertEquals(1, state.consecutiveDrops)
    }

    @Test
    fun `zero refresh rate rejected as invalid`() {
        val state = FrameBudgetJudger.initial(0, 3)
        assertTrue(state is FrameBudgetState.Rejected)
        state as FrameBudgetState.Rejected
        assertEquals(FrameBudgetRejectReason.REFRESH_RATE_INVALID, state.reason)
    }

    @Test
    fun `unknown refresh rate rejected as invalid`() {
        val state = FrameBudgetJudger.initial(75, 3)
        assertTrue(state is FrameBudgetState.Rejected)
        state as FrameBudgetState.Rejected
        assertEquals(FrameBudgetRejectReason.REFRESH_RATE_INVALID, state.reason)
    }

    @Test
    fun `null refresh rate rejected as invalid`() {
        val state = FrameBudgetJudger.initial(null, 3)
        assertTrue(state is FrameBudgetState.Rejected)
        state as FrameBudgetState.Rejected
        assertEquals(FrameBudgetRejectReason.REFRESH_RATE_INVALID, state.reason)
    }

    @Test
    fun `negative frame time rejected as negative`() {
        val config = FrameBudgetConfig(FrameRefreshRate.RATE_60, 3)
        val verdict = FrameBudgetJudger.judge(config, -1f)
        assertTrue(verdict is FrameBudgetVerdict.Rejected)
        verdict as FrameBudgetVerdict.Rejected
        assertEquals(FrameBudgetRejectReason.FRAME_TIME_NEGATIVE, verdict.reason)
    }

    @Test
    fun `nan frame time rejected as negative`() {
        val config = FrameBudgetConfig(FrameRefreshRate.RATE_60, 3)
        val verdict = FrameBudgetJudger.judge(config, Float.NaN)
        assertTrue(verdict is FrameBudgetVerdict.Rejected)
        verdict as FrameBudgetVerdict.Rejected
        assertEquals(FrameBudgetRejectReason.FRAME_TIME_NEGATIVE, verdict.reason)
    }

    @Test
    fun `frame time over upper limit rejected as over limit`() {
        val config = FrameBudgetConfig(FrameRefreshRate.RATE_60, 3)
        val verdict = FrameBudgetJudger.judge(config, FrameBudgetLimits.MAX_FRAME_MS + 1f)
        assertTrue(verdict is FrameBudgetVerdict.Rejected)
        verdict as FrameBudgetVerdict.Rejected
        assertEquals(FrameBudgetRejectReason.FRAME_TIME_OVER_LIMIT, verdict.reason)
    }

    @Test
    fun `empty sample window rejected as insufficient data`() {
        val state = FrameBudgetJudger.evaluateWindow(trackingState(), emptyList())
        assertTrue(state is FrameBudgetState.Rejected)
        state as FrameBudgetState.Rejected
        assertEquals(FrameBudgetRejectReason.SAMPLE_WINDOW_EMPTY, state.reason)
    }

    @Test
    fun `threshold below minimum rejected as out of range`() {
        val state = FrameBudgetJudger.initial(60, 0)
        assertTrue(state is FrameBudgetState.Rejected)
        state as FrameBudgetState.Rejected
        assertEquals(FrameBudgetRejectReason.DEGRADE_THRESHOLD_OUT_OF_RANGE, state.reason)
    }

    @Test
    fun `threshold above maximum rejected as out of range`() {
        val state = FrameBudgetJudger.initial(60, FrameBudgetLimits.MAX_DEGRADE_THRESHOLD + 1)
        assertTrue(state is FrameBudgetState.Rejected)
        state as FrameBudgetState.Rejected
        assertEquals(FrameBudgetRejectReason.DEGRADE_THRESHOLD_OUT_OF_RANGE, state.reason)
    }

    @Test
    fun `restore with negative consecutive drops rejected`() {
        val config = FrameBudgetConfig(FrameRefreshRate.RATE_90, 3)
        val state = FrameBudgetJudger.restore(config, -1, 0, 0, false)
        assertTrue(state is FrameBudgetState.Rejected)
        state as FrameBudgetState.Rejected
        assertEquals(FrameBudgetRejectReason.CONSECUTIVE_DROP_NEGATIVE, state.reason)
    }

    @Test
    fun `rejected state is not revived by later frame`() {
        val bad = FrameBudgetJudger.initial(0, 3)
        val after = FrameBudgetJudger.recordFrame(bad, 10f)
        assertTrue(after is FrameBudgetState.Rejected)
        after as FrameBudgetState.Rejected
        assertEquals(FrameBudgetRejectReason.REFRESH_RATE_INVALID, after.reason)
    }

    @Test
    fun `window fold accumulates mixed on time and dropped frames`() {
        val state = FrameBudgetJudger.evaluateWindow(
            trackingState(),
            listOf(10f, 30f, 12f),
        )
        state as FrameBudgetState.Tracking
        assertEquals(3, state.totalFrames)
        assertEquals(1, state.droppedFrames)
        assertEquals(0, state.consecutiveDrops)
        assertFalse(state.degraded)
    }

    @Test
    fun `degradation latch persists after later on time frame`() {
        var state: FrameBudgetState = trackingState(threshold = 3)
        repeat(3) { state = FrameBudgetJudger.recordFrame(state, 30f) }
        state = FrameBudgetJudger.recordFrame(state, 10f)
        state as FrameBudgetState.Tracking
        assertTrue(state.degraded)
        assertEquals(0, state.consecutiveDrops)
    }

    @Test
    fun `restore valid counters rebuilds tracking state`() {
        val config = FrameBudgetConfig(FrameRefreshRate.RATE_120, 4)
        val state = FrameBudgetJudger.restore(config, 2, 9, 3, false)
        assertTrue(state is FrameBudgetState.Tracking)
        state as FrameBudgetState.Tracking
        assertEquals(2, state.consecutiveDrops)
        assertEquals(9, state.totalFrames)
        assertEquals(3, state.droppedFrames)
        assertFalse(state.degraded)
    }

    @Test
    fun `on time verdict carries budget and frame time`() {
        val config = FrameBudgetConfig(FrameRefreshRate.RATE_120, 3)
        val verdict = FrameBudgetJudger.judge(config, 5f)
        verdict as FrameBudgetVerdict.OnTime
        assertEquals(FrameRefreshRate.RATE_120.budgetMs, verdict.budgetMs, delta)
        assertEquals(5f, verdict.frameTimeMs, delta)
    }
}
