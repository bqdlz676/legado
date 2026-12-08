package io.legado.app.core.host.inkgranite

import io.legado.app.core.host.inkgranite.InkgraniteEvent
import io.legado.app.core.host.inkgranite.InkgraniteHost
import io.legado.app.core.host.inkgranite.InkgraniteMark
import io.legado.app.core.host.inkgranite.InkgraniteStage
import io.legado.app.core.host.inkgranite.InkgraniteStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨岩状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkgraniteHostTest {

    @Test
    fun `fresh host starts empty with zero weight and no clog`() {
        val h = InkgraniteHost()
        assertEquals(InkgraniteStage.Empty, h.stage)
        assertEquals(0f, h.state.weight, 1e-4f)
        assertFalse(h.state.clogged)
        assertEquals(1, h.state.spec.stratumCount)
        assertEquals(0f, h.state.spec.inkTextureDensity, 1e-4f)
    }

    @Test
    fun `set strata seeds condition and lands ready`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        assertEquals(InkgraniteStage.Ready, h.stage)
        assertEquals(6, h.state.spec.stratumCount)
        assertEquals(0.25f, h.state.weight, 1e-4f)
    }

    @Test
    fun `strata out of range clamps to bounds`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(0))
        assertEquals(1, h.state.spec.stratumCount)
        h.dispatch(InkgraniteEvent.SetStrata(20))
        assertEquals(12, h.state.spec.stratumCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkgraniteMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `density out of range clamps to bounds`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(-0.2f))
        assertEquals(0f, h.state.spec.inkTextureDensity, 1e-4f)
        h.dispatch(InkgraniteEvent.SetDensity(1.5f))
        assertEquals(1f, h.state.spec.inkTextureDensity, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `dense ink flags clogged and counts it`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(0.95f))
        assertEquals(0.725f, h.state.weight, 1e-4f)
        assertTrue(h.state.clogged)
        assertEquals(1, h.stats.cloggedCount)
        assertEquals(InkgraniteMark.CLOGGED, h.lastMark)
        assertEquals(InkgraniteStage.Degraded, h.stage)
    }

    @Test
    fun `set density before strata set is rejected and stays empty`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetDensity(0.5f))
        assertEquals(InkgraniteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgraniteMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.inkTextureDensity, 1e-4f)
    }

    @Test
    fun `repeating same strata and density is idempotent and keeps state`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(0.5f))
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkgraniteMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.spec.inkTextureDensity, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped strata still counts clamped not idempotent`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(0))
        h.dispatch(InkgraniteEvent.SetStrata(0))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `density at exactly ninety percent does not clog`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(0.9f))
        assertEquals(0.7f, h.state.weight, 1e-4f)
        assertFalse(h.state.clogged)
        assertEquals(0, h.stats.cloggedCount)
    }

    @Test
    fun `weight blends strata and density terms`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(0.5f))
        assertEquals(0.5f, h.state.weight, 1e-4f)
    }

    @Test
    fun `max terms reach full weight`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(12))
        h.dispatch(InkgraniteEvent.SetDensity(1f))
        assertEquals(1f, h.state.weight, 1e-4f)
        assertFalse(h.state.clogged)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(1))
        h.dispatch(InkgraniteEvent.SetDensity(0.95f))
        h.dispatch(InkgraniteEvent.Reset)
        assertEquals(InkgraniteStage.Empty, h.stage)
        assertFalse(h.state.clogged)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite density enters failed and later events are rejected`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(Float.NaN))
        assertEquals(InkgraniteStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkgraniteEvent.SetStrata(7))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgraniteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset can escape from failed back to empty`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(Float.POSITIVE_INFINITY))
        assertEquals(InkgraniteStage.Failed, h.stage)
        h.dispatch(InkgraniteEvent.Reset)
        assertEquals(InkgraniteStage.Empty, h.stage)
        assertTrue(h.reason == null)
    }

    @Test
    fun `single stratum with zero density keeps minimal weight`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(1))
        h.dispatch(InkgraniteEvent.SetDensity(0f))
        assertEquals(0.0417f, h.state.weight, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(0))
        h.dispatch(InkgraniteEvent.SetStrata(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkgraniteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names density field`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(Float.NaN))
        assertTrue(h.reason!!.contains("密度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkgraniteHost()
        h.dispatch(InkgraniteEvent.SetStrata(6))
        h.dispatch(InkgraniteEvent.SetDensity(Float.POSITIVE_INFINITY))
        h.dispatch(InkgraniteEvent.Reset)
        assertEquals(InkgraniteStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkgraniteMark.PLAIN, h.lastMark)
    }
}
