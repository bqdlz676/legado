package io.legado.app.core.host.shelfcymatium2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 反曲线状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Shelfcymatium2HostTest {

    private fun fresh(seed: CymatiumSpec = CymatiumSpec(curveDepth = 0.5f, rollCount = 3)) =
        Shelfcymatium2Host(seed)

    @Test
    fun `fresh host starts plain with seed sweep`() {
        val h = fresh()
        assertEquals(CymatiumStage.Plain, h.stage)
        assertEquals(0.5f, h.state.spec.curveDepth, 1e-6f)
        assertEquals(3, h.state.spec.rollCount)
        assertEquals(0, h.state.rolls)
        // 判据③初始口径：0.5×0.8 + 0×0.04 = 0.4
        assertEquals(0.4f, h.state.sweep, 1e-6f)
    }

    @Test
    fun `depth outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(CymatiumEvent.SetCurve(-0.2f))
        assertEquals(0f, h.state.spec.curveDepth, 1e-6f)
        h.dispatch(CymatiumEvent.SetCurve(1.3f))
        assertEquals(1f, h.state.spec.curveDepth, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(CymatiumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `roll count outside one six is clamped`() {
        val h = fresh()
        h.dispatch(CymatiumEvent.SetRolls(0))
        assertEquals(1, h.state.spec.rollCount)
        h.dispatch(CymatiumEvent.SetRolls(7))
        assertEquals(6, h.state.spec.rollCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(CymatiumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `sweep follows depth weight eighty and rolls weight four`() {
        val h = fresh(CymatiumSpec(curveDepth = 1f, rollCount = 6))
        // 判据③：1×0.8 + 0×0.04 = 0.8
        assertEquals(0.8f, h.state.sweep, 1e-6f)
        val h2 = fresh(CymatiumSpec(curveDepth = 0.5f, rollCount = 6))
        repeat(5) { h2.dispatch(CymatiumEvent.Roll) }
        // 判据③：0.5×0.8 + 5×0.04 = 0.6
        assertEquals(5, h2.state.rolls)
        assertEquals(0.6f, h2.state.sweep, 1e-6f)
    }

    @Test
    fun `roll crosses eighty gate into swept`() {
        val h = fresh(CymatiumSpec(curveDepth = 1f, rollCount = 2))
        h.dispatch(CymatiumEvent.Roll)
        // 判据④：1×0.8 + 1×0.04 = 0.84 > 0.8，入 Swept
        assertEquals(1, h.state.rolls)
        assertEquals(0.84f, h.state.sweep, 1e-6f)
        assertEquals(CymatiumStage.Swept, h.stage)
        assertEquals(CymatiumMark.SWEPT, h.lastMark)
        assertEquals(1, h.stats.sweptCount)
    }

    @Test
    fun `roll below gate stays curved`() {
        val h = fresh(CymatiumSpec(curveDepth = 0.5f, rollCount = 2))
        h.dispatch(CymatiumEvent.Roll)
        assertFalse(h.state.sweep > 0.8f)
        assertEquals(CymatiumStage.Curved, h.stage)
    }

    @Test
    fun `repeated identical params are idempotent`() {
        val h = fresh()
        h.dispatch(CymatiumEvent.SetCurve(0.5f))
        h.dispatch(CymatiumEvent.SetRolls(3))
        h.dispatch(CymatiumEvent.SetCurve(0.5f))
        h.dispatch(CymatiumEvent.SetRolls(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(CymatiumMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `four stages plain curved swept reset are reachable`() {
        val h = fresh(CymatiumSpec(curveDepth = 1f, rollCount = 1))
        assertEquals(CymatiumStage.Plain, h.stage)
        h.dispatch(CymatiumEvent.SetCurve(1f))
        assertEquals(CymatiumStage.Curved, h.stage)
        h.dispatch(CymatiumEvent.Roll)
        assertEquals(CymatiumStage.Swept, h.stage)
        h.dispatch(CymatiumEvent.Reset)
        assertEquals(CymatiumStage.Reset, h.stage)
    }

    @Test
    fun `lower edge depth zero rolls zero yields minimal sweep`() {
        val h = fresh(CymatiumSpec(curveDepth = 0f, rollCount = 1))
        // 判据③下界：0×0.8 + 0×0.04 = 0
        assertEquals(0f, h.state.sweep, 1e-6f)
        assertEquals(0, h.state.rolls)
    }

    @Test
    fun `upper edge depth one rolls six stays within band`() {
        val h = fresh(CymatiumSpec(curveDepth = 1f, rollCount = 6))
        repeat(6) { h.dispatch(CymatiumEvent.Roll) }
        // 判据③上界：min(1, 1×0.8 + 6×0.04) = min(1, 1.04) = 1
        assertEquals(1f, h.state.sweep, 1e-6f)
        assertTrue(h.state.sweep <= 1f)
    }

    @Test
    fun `non finite depth enters invalid`() {
        val h = fresh()
        h.dispatch(CymatiumEvent.SetCurve(Float.NaN))
        assertEquals(CymatiumMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(CymatiumEvent.SetCurve(0.8f))
        h.dispatch(CymatiumEvent.Roll)
        h.dispatch(CymatiumEvent.Reset)
        assertEquals(CymatiumStage.Reset, h.stage)
        assertEquals(0, h.state.rolls)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(CymatiumEvent.SetCurve(1.3f))
        h.dispatch(CymatiumEvent.Roll)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Shelfcymatium2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Shelfcymatium2Stats.Empty.bump("successCount")
        val c = Shelfcymatium2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Shelfcymatium2Stats.Empty.merge(a))
        assertTrue(Shelfcymatium2Stats.Empty.snapshot().values.all { it == 0 })
    }
}
