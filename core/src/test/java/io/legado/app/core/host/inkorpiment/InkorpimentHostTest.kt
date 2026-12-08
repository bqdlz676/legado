package io.legado.app.core.host.inkorpiment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雌黄墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkorpimentHostTest {

    @Test
    fun `fresh host starts empty with zero tone and no flocculence`() {
        val h = InkorpimentHost()
        assertEquals(InkorpimentStage.Empty, h.stage)
        assertEquals(0f, h.state.yellowTone, 1e-4f)
        assertFalse(h.state.flocculent)
    }

    @Test
    fun `set orpiment seeds condition and lands ready`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        assertEquals(InkorpimentStage.Ready, h.stage)
        assertEquals(30f, h.state.spec.orpimentG, 1e-4f)
    }

    @Test
    fun `standard orpiment and glue compute half tone without flocculence`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(0.5f))
        // 30/60×0.7 + (1−0.5)×0.3 = 0.35 + 0.15 = 0.5，不判絮凝。
        assertEquals(0.5f, h.state.yellowTone, 1e-4f)
        assertFalse(h.state.flocculent)
        assertEquals(InkorpimentStage.Ready, h.stage)
    }

    @Test
    fun `orpiment below zero clamps to zero and above sixty clamps to sixty`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(-10f))
        assertEquals(0f, h.state.spec.orpimentG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkorpimentMark.CLAMPED, h.lastMark)
        assertEquals(InkorpimentStage.Degraded, h.stage)
        h.dispatch(InkorpimentEvent.SetOrpiment(80f))
        assertEquals(60f, h.state.spec.orpimentG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low glue clamps to zero and high glue clamps to one`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(-0.2f))
        assertEquals(0f, h.state.spec.glueDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkorpimentEvent.SetGlue(1.5f))
        assertEquals(1f, h.state.spec.glueDensity, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `glue above eighty five hundredths marks flocculent and degrades`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(0.9f))
        assertTrue(h.state.flocculent)
        assertEquals(1, h.stats.flocculentCount)
        assertEquals(InkorpimentMark.FLOCCULENT, h.lastMark)
        assertEquals(InkorpimentStage.Degraded, h.stage)
    }

    @Test
    fun `glue exactly eighty five hundredths does not flocculate`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(0.85f))
        assertFalse(h.state.flocculent)
        assertEquals(InkorpimentMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max orpiment and zero glue yield full tone`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(60f))
        h.dispatch(InkorpimentEvent.SetGlue(0f))
        assertEquals(1f, h.state.yellowTone, 1e-4f)
        assertFalse(h.state.flocculent)
    }

    @Test
    fun `zero orpiment and full glue yield empty tone`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(0f))
        h.dispatch(InkorpimentEvent.SetGlue(1f))
        assertEquals(0f, h.state.yellowTone, 1e-4f)
    }

    @Test
    fun `repeating same orpiment and glue is idempotent`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(0.5f))
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkorpimentMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.yellowTone, 1e-4f)
    }

    @Test
    fun `set glue before orpiment is rejected and stays empty`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetGlue(0.5f))
        assertEquals(InkorpimentStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkorpimentMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite orpiment enters failed and later events are rejected`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(Float.NaN))
        assertEquals(InkorpimentStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkorpimentMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite glue enters failed`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(Float.POSITIVE_INFINITY))
        assertEquals(InkorpimentStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(0.5f))
        h.dispatch(InkorpimentEvent.Reset)
        assertEquals(InkorpimentStage.Empty, h.stage)
        assertEquals(0f, h.state.yellowTone, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(-10f))
        h.dispatch(InkorpimentEvent.SetOrpiment(-10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkorpimentStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names orpiment field`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(Float.NaN))
        assertTrue(h.reason!!.contains("雌黄"))
    }

    @Test
    fun `failed reason names glue field`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(30f))
        h.dispatch(InkorpimentEvent.SetGlue(Float.NaN))
        assertTrue(h.reason!!.contains("胶比重"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkorpimentHost()
        h.dispatch(InkorpimentEvent.SetOrpiment(Float.POSITIVE_INFINITY))
        h.dispatch(InkorpimentEvent.Reset)
        assertEquals(InkorpimentStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkorpimentMark.PLAIN, h.lastMark)
    }
}
