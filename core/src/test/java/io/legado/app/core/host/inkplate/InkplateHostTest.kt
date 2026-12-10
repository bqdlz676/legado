package io.legado.app.core.host.inkplate

import io.legado.app.core.host.inkplate.InkplateEvent
import io.legado.app.core.host.inkplate.InkplateHost
import io.legado.app.core.host.inkplate.InkplateMark
import io.legado.app.core.host.inkplate.InkplateStage
import io.legado.app.core.host.inkplate.InkplateStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雕版墨版状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkplateHostTest {

    @Test
    fun `fresh host starts empty with zero wear and no recut`() {
        val h = InkplateHost()
        assertEquals(InkplateStage.Empty, h.stage)
        assertEquals(0f, h.state.wear, 1e-4f)
        assertFalse(h.state.needsRecut)
    }

    @Test
    fun `set plate seeds condition and lands ready`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(10))
        assertEquals(InkplateStage.Ready, h.stage)
        assertEquals(10, h.state.spec.plateCount)
    }

    @Test
    fun `runs on ten plates computes low wear without recut`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(10))
        h.dispatch(InkplateEvent.SetRuns(2000))
        // 2000 / (10 × 4000) = 0.05，不判需补版。
        assertEquals(0.05f, h.state.wear, 1e-4f)
        assertFalse(h.state.needsRecut)
        assertEquals(InkplateStage.Ready, h.stage)
    }

    @Test
    fun `plate below one clamps to one and counts clamped`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(0))
        assertEquals(1, h.state.spec.plateCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkplateMark.CLAMPED, h.lastMark)
        assertEquals(InkplateStage.Degraded, h.stage)
    }

    @Test
    fun `plate above five hundred clamps to five hundred`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(600))
        assertEquals(500, h.state.spec.plateCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative runs clamps to zero and counts clamped`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(10))
        h.dispatch(InkplateEvent.SetRuns(-3))
        assertEquals(0, h.state.spec.printRuns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkplateMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `runs above twenty thousand clamps to twenty thousand`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(10))
        h.dispatch(InkplateEvent.SetRuns(30000))
        assertEquals(20000, h.state.spec.printRuns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `single plate four thousand runs yields full wear and recut`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(1))
        h.dispatch(InkplateEvent.SetRuns(4000))
        assertTrue(h.state.needsRecut)
        assertEquals(1f, h.state.wear, 1e-4f)
        assertEquals(1, h.stats.recutCount)
        assertEquals(InkplateMark.NEEDS_RECUT, h.lastMark)
        assertEquals(InkplateStage.Degraded, h.stage)
    }

    @Test
    fun `wear exactly point eight does not need recut but above does`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(5))
        h.dispatch(InkplateEvent.SetRuns(16000))
        assertFalse(h.state.needsRecut)
        assertEquals(0.8f, h.state.wear, 1e-4f)
        h.dispatch(InkplateEvent.SetRuns(16001))
        assertTrue(h.state.needsRecut)
        assertTrue(h.state.wear > 0.8f)
    }

    @Test
    fun `repeating same plate and runs is idempotent`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(10))
        h.dispatch(InkplateEvent.SetRuns(2000))
        h.dispatch(InkplateEvent.SetPlate(10))
        h.dispatch(InkplateEvent.SetRuns(2000))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkplateMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.05f, h.state.wear, 1e-4f)
    }

    @Test
    fun `runs before plate is rejected and stays empty`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetRuns(2000))
        assertEquals(InkplateStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkplateMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(10))
        h.dispatch(InkplateEvent.SetRuns(2000))
        h.dispatch(InkplateEvent.Reset)
        assertEquals(InkplateStage.Empty, h.stage)
        assertEquals(0f, h.state.wear, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(0))
        h.dispatch(InkplateEvent.SetPlate(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkplateStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset after recut clears recut flag and mark`() {
        val h = InkplateHost()
        h.dispatch(InkplateEvent.SetPlate(1))
        h.dispatch(InkplateEvent.SetRuns(4000))
        h.dispatch(InkplateEvent.Reset)
        assertEquals(InkplateStage.Empty, h.stage)
        assertFalse(h.state.needsRecut)
        assertEquals(InkplateMark.PLAIN, h.lastMark)
    }
}
