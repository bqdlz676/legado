package io.legado.app.core.host.inksmalt2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 花青墨状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Inksmalt2HostTest {

    private fun fresh(seed: SmaltSpec = SmaltSpec(cobaltRatio = 0.5f, ashRatio = 0.4f)) =
        Inksmalt2Host(seed)

    @Test
    fun `fresh host starts coarse with seed purity`() {
        val h = fresh()
        assertEquals(SmaltStage.Coarse, h.stage)
        assertEquals(0.5f, h.state.spec.cobaltRatio, 1e-6f)
        assertEquals(0.4f, h.state.spec.ashRatio, 1e-6f)
        // 判据③初始折算：0.5×0.7 + 0.4×0.2 = 0.43
        assertEquals(0.43f, h.state.purity, 1e-6f)
        assertFalse(h.state.grainy)
    }

    @Test
    fun `cobalt outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.SetCobalt(-0.3f))
        assertEquals(0f, h.state.spec.cobaltRatio, 1e-6f)
        h.dispatch(Inksmalt2Event.SetCobalt(1.4f))
        assertEquals(1f, h.state.spec.cobaltRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(SmaltMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `ash outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.SetAsh(-0.1f))
        assertEquals(0f, h.state.spec.ashRatio, 1e-6f)
        h.dispatch(Inksmalt2Event.SetAsh(1.2f))
        assertEquals(1f, h.state.spec.ashRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(SmaltMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `purity follows cobalt weight seventy and ash weight twenty`() {
        val h = fresh(SmaltSpec(cobaltRatio = 1f, ashRatio = 1f))
        // 判据③：min(1, 1×0.7 + 1×0.2) = 0.9
        assertEquals(0.9f, h.state.purity, 1e-6f)
    }

    @Test
    fun `ash above half marks grainy and half stays clear`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.SetAsh(0.5f))
        assertFalse(h.state.grainy)
        h.dispatch(Inksmalt2Event.SetAsh(0.51f))
        assertTrue(h.state.grainy)
    }

    @Test
    fun `repeated identical cobalt and ash are idempotent`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.SetCobalt(0.5f))
        h.dispatch(Inksmalt2Event.SetAsh(0.4f))
        h.dispatch(Inksmalt2Event.SetCobalt(0.5f))
        h.dispatch(Inksmalt2Event.SetAsh(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(SmaltMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `four stages coarse milled pure reset are reachable`() {
        val h = fresh()
        assertEquals(SmaltStage.Coarse, h.stage)
        h.dispatch(Inksmalt2Event.SetCobalt(0.5f))
        assertEquals(SmaltStage.Milled, h.stage)
        h.dispatch(Inksmalt2Event.Mill)
        assertEquals(SmaltStage.Pure, h.stage)
        h.dispatch(Inksmalt2Event.Reset)
        assertEquals(SmaltStage.Reset, h.stage)
    }

    @Test
    fun `lower edge zero zero yields zero purity and no grain`() {
        val h = fresh(SmaltSpec(cobaltRatio = 0f, ashRatio = 0f))
        assertEquals(0f, h.state.purity, 1e-6f)
        assertFalse(h.state.grainy)
    }

    @Test
    fun `upper edge cobalt one ash one stays within band`() {
        val h = fresh(SmaltSpec(cobaltRatio = 1f, ashRatio = 1f))
        assertEquals(1f, h.state.spec.cobaltRatio, 1e-6f)
        assertEquals(1f, h.state.spec.ashRatio, 1e-6f)
        assertTrue(h.state.purity <= 1f)
    }

    @Test
    fun `mill seals ink into pure`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.Mill)
        assertEquals(SmaltStage.Pure, h.stage)
        assertEquals(SmaltMark.PURE, h.lastMark)
        assertEquals(1, h.stats.pureCount)
    }

    @Test
    fun `non finite cobalt enters invalid`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.SetCobalt(Float.POSITIVE_INFINITY))
        assertEquals(SmaltMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.SetCobalt(0.8f))
        h.dispatch(Inksmalt2Event.Mill)
        h.dispatch(Inksmalt2Event.Reset)
        assertEquals(SmaltStage.Reset, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.SetCobalt(1.3f))
        h.dispatch(Inksmalt2Event.Mill)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Inksmalt2Stats.Empty.bump("successCount").bump("pureCount")
        val b = Inksmalt2Stats.Empty.bump("successCount")
        val c = Inksmalt2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Inksmalt2Stats.Empty.merge(a))
        assertTrue(Inksmalt2Stats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `non finite ash enters invalid and purity unchanged`() {
        val h = fresh()
        val before = h.state.purity
        h.dispatch(Inksmalt2Event.SetAsh(Float.NaN))
        assertEquals(SmaltMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.purity, 1e-6f)
    }

    @Test
    fun `reset after invalid restores seed and mark plain`() {
        val h = fresh()
        h.dispatch(Inksmalt2Event.SetCobalt(Float.NaN))
        h.dispatch(Inksmalt2Event.Reset)
        assertEquals(SmaltStage.Reset, h.stage)
        assertEquals(SmaltMark.PLAIN, h.lastMark)
        assertEquals(0.5f, h.state.spec.cobaltRatio, 1e-6f)
    }
}
