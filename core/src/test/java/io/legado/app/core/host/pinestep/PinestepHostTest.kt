package io.legado.app.core.host.pinestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 松族年轮阶段纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 覆盖：正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属。
 */
class PinestepHostTest {

    private fun host() = PinestepHost()

    private fun inspect(
        h: PinestepHost,
        widths: List<Double>,
        stageCount: Int,
        query: Int,
        nowMs: Long = 0L,
    ) {
        h.dispatch(StepEvent.Inspect(widths = widths, stageCount = stageCount, queryRingIndex = query, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `even widths split into two equal stages`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0, 1.0, 1.0), 2, 0)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.ringCount)
        assertEquals(4.0, h.state.totalWidth, 1e-9)
        assertEquals(listOf(0, 2, 4), h.state.ringCuts)
        assertEquals(listOf(2, 2), h.state.ringsPerStage)
        assertEquals(listOf(0.0, 2.0, 4.0), h.state.boundaries)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `first ring assigned to first stage`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0, 1.0, 1.0), 2, 0)
        assertEquals(0, h.state.assignedStage)
        assertEquals(0.0, h.state.queryCumWidth, 1e-9)
    }

    @Test
    fun `equal boundary value belongs to left stage`() {
        // 等值归属写死：累计宽恰好等于右边界 2.0 时归入左侧阶段 0，不滑到右侧。
        val h = host()
        inspect(h, listOf(1.0, 1.0, 1.0, 1.0), 2, 2)
        assertEquals(2.0, h.state.queryCumWidth, 1e-9)
        assertEquals(0, h.state.assignedStage)
    }

    @Test
    fun `last ring assigned to last stage`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0, 1.0, 1.0), 2, 3)
        assertEquals(1, h.state.assignedStage)
    }

    @Test
    fun `uneven widths cut by cumulative width`() {
        val h = host()
        inspect(h, listOf(3.0, 1.0, 1.0, 1.0), 3, 1)
        assertEquals(6.0, h.state.totalWidth, 1e-9)
        assertEquals(listOf(0, 1, 2, 4), h.state.ringCuts)
        assertEquals(listOf(1, 1, 2), h.state.ringsPerStage)
        assertEquals(listOf(0.0, 3.0, 4.0, 6.0), h.state.boundaries)
        // why：queryCum=3 恰等于边界 3，等值归左落入第 0 段（PinestepHost.kt L228-234 assignStage）；旧值为旧主件行为。
        assertEquals(0, h.state.assignedStage)
    }

    @Test
    fun `single stage keeps whole sequence`() {
        val h = host()
        inspect(h, listOf(2.0, 2.0), 1, 1)
        assertEquals(1, h.state.stageCount)
        assertEquals(listOf(0, 2), h.state.ringCuts)
        assertEquals(listOf(2), h.state.ringsPerStage)
        assertEquals(0, h.state.assignedStage)
    }

    @Test
    fun `empty sequence reports empty`() {
        val h = host()
        inspect(h, emptyList(), 2, -1)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.EMPTY_SEQUENCE, h.state.reason)
        assertEquals("pinestep-sequence-empty", h.state.messageKey)
        assertEquals(StepMark.EMPTY_SEQUENCE, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `zero total width degrades with even fallback`() {
        val h = host()
        inspect(h, listOf(0.0, 0.0, 0.0), 2, 0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.TOTAL_ZERO, h.state.reason)
        assertEquals(StepMark.TOTAL_ZERO, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(listOf(2, 1), h.state.ringsPerStage)
        assertEquals(0, h.state.assignedStage)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, listOf(1.0, -0.5), 2, 0)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `nan width fails`() {
        val h = host()
        inspect(h, listOf(1.0, Double.NaN), 2, 0)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `infinite width fails`() {
        val h = host()
        inspect(h, listOf(1.0, Double.POSITIVE_INFINITY), 2, 0)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `stage count zero fails`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0), 0, 0)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `stage count above max fails`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0), 13, 0)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `query index out of range fails`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0), 2, 4)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        inspect(h, listOf(1.0, 1.0), 2, -1)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `repeat inspect is idempotent`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0, 1.0, 1.0), 2, 3)
        val first = h.state
        inspect(h, listOf(1.0, 1.0, 1.0, 1.0), 2, 3)
        assertEquals(first.assignedStage, h.state.assignedStage)
        assertEquals(first.ringsPerStage, h.state.ringsPerStage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0, 1.0, 1.0), 2, 0)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `large widths do not overflow`() {
        val h = host()
        inspect(h, listOf(100000.0, 100000.0), 2, 1)
        assertTrue(h.state.resolved)
        assertEquals(200000.0, h.state.totalWidth, 1e-6)
        // why：queryCum=100000 恰等于右边界，按「等值归左」落入第 0 段（PinestepHost.kt L228-234 assignStage）；旧值为旧主件行为。
        assertEquals(0, h.state.assignedStage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, listOf(1.0, 1.0), 2, 0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["zeroCount"])
    }
}
