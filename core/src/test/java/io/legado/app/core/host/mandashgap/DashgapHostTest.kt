package io.legado.app.core.host.mandashgap

import io.legado.app.core.host.mandashgap.DashgapEvent
import io.legado.app.core.host.mandashgap.DashgapHost
import io.legado.app.core.host.mandashgap.DashgapMark
import io.legado.app.core.host.mandashgap.DashgapStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 间隙粘连评估单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DashgapHostTest {

    private fun host() = DashgapHost()

    @Test
    fun `initial state is empty with zero snapshot`() {
        val h = host()
        assertEquals(0, h.state.gap)
        assertEquals(0, h.state.penWidth)
        assertFalse(h.state.stuck)
        assertEquals(DashgapStage.Empty, h.stage)
    }

    @Test
    fun `wide gap stays clear with computed suggestion`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 6, penWidth = 3, nowMs = 100L))
        assertFalse(h.state.stuck)
        assertEquals(2, h.state.margin)
        assertEquals(5, h.state.suggestedGap)
        assertEquals(DashgapStage.Ready, h.stage)
        assertEquals(DashgapMark.PLAIN, h.lastMark)
    }

    @Test
    fun `equal gap and pen width counts as stuck`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 3, penWidth = 3, nowMs = 100L))
        assertTrue(h.state.stuck)
        assertEquals(DashgapStage.Degraded, h.stage)
        assertEquals(DashgapMark.STUCK, h.lastMark)
    }

    @Test
    fun `narrow gap below pen width is stuck`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 1, penWidth = 3, nowMs = 100L))
        assertTrue(h.state.stuck)
        assertEquals(1, h.stats.stuckCount)
        assertEquals(0, h.stats.clearCount)
    }

    @Test
    fun `zero gap is stuck`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 0, penWidth = 3, nowMs = 100L))
        assertTrue(h.state.stuck)
        assertEquals(DashgapStage.Degraded, h.stage)
    }

    @Test
    fun `suggested gap doubles wide pen via half margin`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 20, penWidth = 8, nowMs = 100L))
        assertEquals(4, h.state.margin)
        assertEquals(12, h.state.suggestedGap)
        assertFalse(h.state.stuck)
    }

    @Test
    fun `thin pen keeps minimum margin`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 5, penWidth = 1, nowMs = 100L))
        assertEquals(2, h.state.margin)
        assertEquals(3, h.state.suggestedGap)
    }

    @Test
    fun `very wide gap stays clear`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 20, penWidth = 3, nowMs = 100L))
        assertFalse(h.state.stuck)
        assertEquals(DashgapStage.Ready, h.stage)
        assertEquals(1, h.stats.clearCount)
    }

    @Test
    fun `zero pen width fails`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 5, penWidth = 0, nowMs = 100L))
        assertEquals(DashgapStage.Failed, h.stage)
        assertEquals(DashgapMark.FAILED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative pen width fails`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 5, penWidth = -2, nowMs = 100L))
        assertEquals(DashgapStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative gap fails`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = -1, penWidth = 3, nowMs = 100L))
        assertEquals(DashgapStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 1, penWidth = 3, nowMs = 100L))
        h.dispatch(DashgapEvent.Reset)
        assertEquals(0, h.state.gap)
        assertFalse(h.state.stuck)
        assertEquals(DashgapStage.Empty, h.stage)
    }

    @Test
    fun `failed state rejects later assess`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = -1, penWidth = 3, nowMs = 100L))
        h.dispatch(DashgapEvent.Assess(gap = 6, penWidth = 3, nowMs = 200L))
        assertEquals(DashgapStage.Failed, h.stage)
        assertEquals(DashgapMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stats accumulate stuck and clear counts`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 1, penWidth = 3, nowMs = 100L))
        h.dispatch(DashgapEvent.Assess(gap = 6, penWidth = 3, nowMs = 200L))
        assertEquals(2, h.stats.assessCount)
        assertEquals(1, h.stats.stuckCount)
        assertEquals(1, h.stats.clearCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `suggested gap always above pen width`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 2, penWidth = 7, nowMs = 100L))
        assertTrue(h.state.suggestedGap > h.state.penWidth)
        assertEquals(7 + 3, h.state.suggestedGap)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(DashgapEvent.Assess(gap = 6, penWidth = 3, nowMs = 100L))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["assessCount"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(h.stats.snapshot().values.any { it < 0 })
    }
}
