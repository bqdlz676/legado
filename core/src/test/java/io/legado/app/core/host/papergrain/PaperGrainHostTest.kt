package io.legado.app.core.host.papergrain

import io.legado.app.core.host.papergrain.GrainMark
import io.legado.app.core.host.papergrain.GrainStage
import io.legado.app.core.host.papergrain.PaperGrainEvent
import io.legado.app.core.host.papergrain.PaperGrainHost
import io.legado.app.core.host.papergrain.PaperGrainStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 宣纸纤维纹理状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PaperGrainHostTest {

    private fun hostWithScale(scale: Float = 1f, kind: String = "宣纸"): PaperGrainHost {
        val h = PaperGrainHost()
        h.dispatch(PaperGrainEvent.SetPaper(kind))
        h.dispatch(PaperGrainEvent.SetScale(scale))
        return h
    }

    @Test
    fun `fresh host starts empty with fallback visible state`() {
        val h = PaperGrainHost()
        assertEquals(GrainStage.Empty, h.stage)
        assertEquals(1f, h.state.spec.scale, 1e-4f)
        assertTrue(h.state.grainVisible)
        assertEquals(0, h.state.seed)
    }

    @Test
    fun `clean scale lands ready with inverse density`() {
        val h = hostWithScale(1.5f)
        assertEquals(GrainStage.Ready, h.stage)
        assertEquals(1.5f, h.state.spec.scale, 1e-4f)
        assertEquals(0.57f, h.state.spec.fiberDensity, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `scale clamps to zero five to three range both sides`() {
        val h = hostWithScale(9f)
        assertEquals(GrainStage.Degraded, h.stage)
        assertEquals(3f, h.state.spec.scale, 1e-4f)
        assertEquals(0.15f, h.state.spec.fiberDensity, 1e-4f)
        h.dispatch(PaperGrainEvent.SetScale(0.1f))
        assertEquals(0.5f, h.state.spec.scale, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `invalid paper kind falls back to xuan paper and counts invalid`() {
        val h = PaperGrainHost()
        h.dispatch(PaperGrainEvent.SetPaper("油纸"))
        assertEquals(0.50f, h.state.spec.contrast, 1e-4f)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(GrainStage.Degraded, h.stage)
        assertEquals(GrainMark.INVALID, h.lastMark)
    }

    @Test
    fun `all valid paper kinds are accepted with own contrast`() {
        val h = PaperGrainHost()
        h.dispatch(PaperGrainEvent.SetPaper("绢帛"))
        h.dispatch(PaperGrainEvent.SetScale(1f))
        assertEquals(0.58f, h.state.spec.contrast, 1e-4f)
        h.dispatch(PaperGrainEvent.SetPaper("竹简"))
        assertEquals(0.32f, h.state.spec.contrast, 1e-4f)
        h.dispatch(PaperGrainEvent.SetPaper("牛皮"))
        assertEquals(0.44f, h.state.spec.contrast, 1e-4f)
        assertEquals(GrainStage.Ready, h.stage)
    }

    @Test
    fun `lowest scale saturates density at upper bound`() {
        val h = hostWithScale(0.2f)
        assertEquals(0.85f, h.state.spec.fiberDensity, 1e-4f)
        assertEquals(1, h.stats.saturatedCount)
        assertEquals(GrainStage.Degraded, h.stage)
        assertEquals(GrainMark.SATURATED, h.lastMark)
    }

    @Test
    fun `scale at two point five suppresses grain visibility`() {
        val h = hostWithScale(2.5f)
        assertFalse(h.state.grainVisible)
        assertEquals(1, h.stats.suppressedCount)
        assertEquals(GrainMark.SUPPRESSED, h.lastMark)
    }

    @Test
    fun `scale below suppress threshold keeps grain visible`() {
        val h = hostWithScale(2.4f)
        assertTrue(h.state.grainVisible)
        assertEquals(0, h.stats.suppressedCount)
    }

    @Test
    fun `density decreases monotonically as scale grows`() {
        val low = hostWithScale(0.6f).state.spec.fiberDensity
        val mid = hostWithScale(1.5f).state.spec.fiberDensity
        val high = hostWithScale(2.9f).state.spec.fiberDensity
        assertTrue(low > mid)
        assertTrue(mid > high)
    }

    @Test
    fun `regen changes seed but keeps density and visibility`() {
        val h = hostWithScale(1.5f)
        val densityBefore = h.state.spec.fiberDensity
        h.dispatch(PaperGrainEvent.Regen(42))
        assertEquals(42, h.state.seed)
        assertEquals(densityBefore, h.state.spec.fiberDensity, 1e-4f)
        assertTrue(h.state.grainVisible)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithScale(9f)
        h.dispatch(PaperGrainEvent.Reset)
        assertEquals(GrainStage.Empty, h.stage)
        assertEquals(0, h.state.seed)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite scale enters failed and later events are rejected`() {
        val h = PaperGrainHost()
        h.dispatch(PaperGrainEvent.SetScale(Float.NaN))
        assertEquals(GrainStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(PaperGrainEvent.SetPaper("绢帛"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GrainMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithScale(0.2f)
        h.dispatch(PaperGrainEvent.SetPaper("油纸"))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["saturatedCount"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = PaperGrainStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `upper clamp leaves density at lower bound`() {
        val h = hostWithScale(30f)
        assertEquals(0.15f, h.state.spec.fiberDensity, 1e-4f)
        assertEquals(3f, h.state.spec.scale, 1e-4f)
        assertFalse(h.state.grainVisible)
    }

    @Test
    fun `ready leaves reason null and reset clears reason`() {
        val ready = hostWithScale(1.5f)
        assertEquals(GrainMark.PLAIN, ready.lastMark)
        assertEquals(null, ready.reason)

        ready.dispatch(PaperGrainEvent.Reset)
        assertEquals(null, ready.reason)
        assertEquals(0, ready.state.seed)
    }

    @Test
    fun `failed rejects later scale too`() {
        val h = PaperGrainHost()
        h.dispatch(PaperGrainEvent.SetScale(Float.NaN))
        h.dispatch(PaperGrainEvent.SetScale(1.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GrainMark.REJECTED, h.lastMark)
    }
}
