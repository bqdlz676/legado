package io.legado.app.core.host.mandashlift

import io.legado.app.core.host.mandashlift.DashliftEvent
import io.legado.app.core.host.mandashlift.DashliftHost
import io.legado.app.core.host.mandashlift.DashliftMark
import io.legado.app.core.host.mandashlift.DashliftStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 抬笔分段规划单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DashliftHostTest {

    private fun host() = DashliftHost()

    @Test
    fun `initial state is empty with zero snapshot`() {
        val h = host()
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.avgSegment)
        assertFalse(h.state.fragmented)
        assertEquals(DashliftStage.Empty, h.stage)
    }

    @Test
    fun `balanced two segments reach target length`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 1, totalLength = 12, nowMs = 100L))
        assertEquals(2, h.state.segmentCount)
        assertEquals(6, h.state.avgSegment)
        assertFalse(h.state.fragmented)
        assertEquals(1, h.state.suggestedLifts)
        assertEquals(DashliftStage.Ready, h.stage)
        assertEquals(DashliftMark.PLAIN, h.lastMark)
    }

    @Test
    fun `too many lifts fragment the line`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 3, totalLength = 12, nowMs = 100L))
        assertEquals(4, h.state.segmentCount)
        assertEquals(3, h.state.avgSegment)
        assertTrue(h.state.fragmented)
        assertEquals(DashliftStage.Degraded, h.stage)
        assertEquals(DashliftMark.FRAGMENTED, h.lastMark)
        assertEquals(1, h.stats.fragmentedCount)
    }

    @Test
    fun `single segment at target length needs no lift`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 0, totalLength = 6, nowMs = 100L))
        assertEquals(1, h.state.segmentCount)
        assertEquals(6, h.state.avgSegment)
        assertFalse(h.state.fragmented)
        assertEquals(0, h.state.suggestedLifts)
    }

    @Test
    fun `integer division keeps floor average`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 2, totalLength = 20, nowMs = 100L))
        assertEquals(3, h.state.segmentCount)
        assertEquals(6, h.state.avgSegment)
    }

    @Test
    fun `remainder length still floors average`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 2, totalLength = 19, nowMs = 100L))
        assertEquals(3, h.state.segmentCount)
        assertEquals(6, h.state.avgSegment)
    }

    @Test
    fun `long line suggests enough lifts for target segments`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 0, totalLength = 30, nowMs = 100L))
        assertEquals(1, h.state.segmentCount)
        assertEquals(30, h.state.avgSegment)
        assertEquals(4, h.state.suggestedLifts)
        assertFalse(h.state.fragmented)
    }

    @Test
    fun `short line needs zero lifts`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 0, totalLength = 5, nowMs = 100L))
        assertEquals(1, h.state.segmentCount)
        assertEquals(5, h.state.avgSegment)
        assertTrue(h.state.fragmented)
        assertEquals(0, h.state.suggestedLifts)
    }

    @Test
    fun `zero total length lands empty stage`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 2, totalLength = 0, nowMs = 100L))
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.avgSegment)
        assertEquals(DashliftStage.Empty, h.stage)
        assertEquals(1, h.stats.planCount)
    }

    @Test
    fun `negative lift count fails`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = -1, totalLength = 12, nowMs = 100L))
        assertEquals(DashliftStage.Failed, h.stage)
        assertEquals(DashliftMark.FAILED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative total length fails`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 1, totalLength = -4, nowMs = 100L))
        assertEquals(DashliftStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 3, totalLength = 12, nowMs = 100L))
        h.dispatch(DashliftEvent.Reset)
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.avgSegment)
        assertEquals(DashliftStage.Empty, h.stage)
    }

    @Test
    fun `failed state rejects later plan`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = -1, totalLength = 12, nowMs = 100L))
        h.dispatch(DashliftEvent.Plan(liftCount = 1, totalLength = 12, nowMs = 200L))
        assertEquals(DashliftStage.Failed, h.stage)
        assertEquals(DashliftMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stats accumulate plan and fragmented counts`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 1, totalLength = 12, nowMs = 100L))
        h.dispatch(DashliftEvent.Plan(liftCount = 3, totalLength = 12, nowMs = 200L))
        assertEquals(2, h.stats.planCount)
        assertEquals(1, h.stats.fragmentedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `suggested lifts never go negative`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 0, totalLength = 3, nowMs = 100L))
        assertTrue(h.state.suggestedLifts >= 0)
        assertEquals(0, h.state.suggestedLifts)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(DashliftEvent.Plan(liftCount = 1, totalLength = 12, nowMs = 100L))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["planCount"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(h.stats.snapshot().values.any { it < 0 })
    }
}
