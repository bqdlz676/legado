package io.legado.app.core.host.inkruddle

import io.legado.app.core.host.inkruddle.InkruddleEvent
import io.legado.app.core.host.inkruddle.InkruddleHost
import io.legado.app.core.host.inkruddle.InkruddleMark
import io.legado.app.core.host.inkruddle.InkruddleStage
import io.legado.app.core.host.inkruddle.InkruddleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 赭石墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkruddleHostTest {

    @Test
    fun `fresh host starts empty with zero tone and no sediment`() {
        val h = InkruddleHost()
        assertEquals(InkruddleStage.Empty, h.stage)
        assertEquals(0f, h.state.earthTone, 1e-4f)
        assertFalse(h.state.sediment)
    }

    @Test
    fun `set powder condition leaves host non empty`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        assertTrue(h.stage != InkruddleStage.Empty)
        assertEquals(40f, h.state.spec.ochrePowderG, 1e-4f)
    }

    @Test
    fun `full powder and thin glue reach full tone`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(80f))
        h.dispatch(InkruddleEvent.SetViscosity(0f))
        assertEquals(1f, h.state.earthTone, 1e-4f)
        assertFalse(h.state.sediment)
        assertEquals(InkruddleStage.Ready, h.stage)
    }

    @Test
    fun `tone blends powder and viscosity parts`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(0.5f))
        // 40/80×0.6 + (1−0.5)×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.earthTone, 1e-4f)
    }

    @Test
    fun `powder below zero clamps to zero`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(-5f))
        assertEquals(0f, h.state.spec.ochrePowderG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkruddleMark.CLAMPED, h.lastMark)
        assertEquals(InkruddleStage.Degraded, h.stage)
    }

    @Test
    fun `powder above eighty clamps to eighty`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(90f))
        assertEquals(80f, h.state.spec.ochrePowderG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `viscosity below zero clamps to zero`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(-0.2f))
        assertEquals(0f, h.state.spec.glueViscosity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkruddleMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `viscosity above one clamps to one`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(1.3f))
        assertEquals(1f, h.state.spec.glueViscosity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thin glue below two tenths is flagged sediment`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(0.1f))
        assertTrue(h.state.sediment)
        assertEquals(1, h.stats.sedimentCount)
        assertEquals(InkruddleMark.SEDIMENT, h.lastMark)
        assertEquals(InkruddleStage.Degraded, h.stage)
    }

    @Test
    fun `viscosity exactly two tenths does not sediment`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(0.2f))
        assertFalse(h.state.sediment)
        assertEquals(0, h.stats.sedimentCount)
    }

    @Test
    fun `repeating same powder and viscosity is idempotent`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(0.5f))
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkruddleMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `viscosity before powder is rejected and stays empty`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetViscosity(0.5f))
        assertEquals(InkruddleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkruddleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite powder enters failed and later events are rejected`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetPowder(Float.NaN))
        assertEquals(InkruddleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkruddleEvent.SetViscosity(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkruddleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite viscosity enters failed`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(Float.POSITIVE_INFINITY))
        assertEquals(InkruddleStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(0.5f))
        h.dispatch(InkruddleEvent.Reset)
        assertEquals(InkruddleStage.Empty, h.stage)
        assertEquals(0f, h.state.earthTone, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(90f))
        h.dispatch(InkruddleEvent.SetPowder(40f))
        assertEquals(InkruddleStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(0.1f))
        h.dispatch(InkruddleEvent.SetViscosity(0.1f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["sedimentCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkruddleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names powder field`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(Float.NaN))
        assertTrue(h.reason!!.contains("粉量"))
    }

    @Test
    fun `failed reason names viscosity field`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(40f))
        h.dispatch(InkruddleEvent.SetViscosity(Float.NaN))
        assertTrue(h.reason!!.contains("黏度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkruddleHost()
        h.dispatch(InkruddleEvent.SetPowder(Float.POSITIVE_INFINITY))
        h.dispatch(InkruddleEvent.Reset)
        assertEquals(InkruddleStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkruddleMark.PLAIN, h.lastMark)
    }
}
