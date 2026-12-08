package io.legado.app.core.host.shelftorus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆凸线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelftorusHostTest {

    @Test
    fun `fresh host starts empty with zero rhythm and no misalign`() {
        val h = ShelftorusHost()
        assertEquals(ShelftorusStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.misaligned)
    }

    @Test
    fun `set diameter seeds condition and lands ready`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        assertEquals(ShelftorusStage.Ready, h.stage)
        assertEquals(40f, h.state.spec.diameterMm, 1e-4f)
    }

    @Test
    fun `standard diameter and segments compute half rhythm without misalign`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        h.dispatch(ShelftorusEvent.SetSegments(32))
        // 40/80×0.5 + 32/64×0.5 = 0.25 + 0.25 = 0.5，不判错缝。
        assertEquals(0.5f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.misaligned)
        assertEquals(ShelftorusStage.Ready, h.stage)
    }

    @Test
    fun `diameter below four clamps to four and counts clamped`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(1f))
        assertEquals(4f, h.state.spec.diameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftorusMark.CLAMPED, h.lastMark)
        assertEquals(ShelftorusStage.Degraded, h.stage)
    }

    @Test
    fun `diameter above eighty clamps to eighty`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(120f))
        assertEquals(80f, h.state.spec.diameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `segments below three clamps to three and above sixty four clamps to sixty four`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        h.dispatch(ShelftorusEvent.SetSegments(2))
        assertEquals(3, h.state.spec.segmentCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelftorusEvent.SetSegments(70))
        assertEquals(64, h.state.spec.segmentCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `segments above forty marks misaligned and degrades`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        h.dispatch(ShelftorusEvent.SetSegments(41))
        assertTrue(h.state.misaligned)
        assertEquals(1, h.stats.misalignedCount)
        assertEquals(ShelftorusMark.MISALIGNED, h.lastMark)
        assertEquals(ShelftorusStage.Degraded, h.stage)
    }

    @Test
    fun `segments exactly forty does not misalign`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        h.dispatch(ShelftorusEvent.SetSegments(40))
        assertFalse(h.state.misaligned)
        assertEquals(ShelftorusMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max diameter and segments yield full rhythm`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(80f))
        h.dispatch(ShelftorusEvent.SetSegments(64))
        assertEquals(1f, h.state.rhythm, 1e-4f)
        assertTrue(h.state.misaligned)
    }

    @Test
    fun `repeating same diameter and segments is idempotent`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        h.dispatch(ShelftorusEvent.SetSegments(32))
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        h.dispatch(ShelftorusEvent.SetSegments(32))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelftorusMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.rhythm, 1e-4f)
    }

    @Test
    fun `set segments before diameter is rejected and stays empty`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetSegments(32))
        assertEquals(ShelftorusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftorusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite diameter enters failed and later events are rejected`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(Float.POSITIVE_INFINITY))
        assertEquals(ShelftorusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelftorusEvent.SetSegments(32))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftorusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        h.dispatch(ShelftorusEvent.SetSegments(32))
        h.dispatch(ShelftorusEvent.Reset)
        assertEquals(ShelftorusStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `boundary diameter four and eighty are inclusive and not clamped`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(4f))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(ShelftorusMark.PLAIN, h.lastMark)
        h.dispatch(ShelftorusEvent.SetDiameter(80f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(1f))
        h.dispatch(ShelftorusEvent.SetSegments(32))
        h.dispatch(ShelftorusEvent.SetDiameter(1f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelftorusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `repeated diameter event does not re-count misaligned`() {
        val h = ShelftorusHost()
        h.dispatch(ShelftorusEvent.SetDiameter(40f))
        h.dispatch(ShelftorusEvent.SetSegments(41))
        assertTrue(h.state.misaligned)
        assertEquals(1, h.stats.misalignedCount)
        h.dispatch(ShelftorusEvent.SetDiameter(41f))
        assertTrue(h.state.misaligned)
        assertEquals(1, h.stats.misalignedCount)
    }
}
