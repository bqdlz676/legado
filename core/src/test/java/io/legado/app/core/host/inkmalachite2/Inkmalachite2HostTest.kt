package io.legado.app.core.host.inkmalachite2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 石绿墨状态机单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class Inkmalachite2HostTest {

    private fun fresh(seed: MalachiteSpec = MalachiteSpec(crushRatio = 0.5f, binderRatio = 0.3f)) =
        Inkmalachite2Host(seed)

    @Test
    fun `fresh host starts lumpy with seed verdure`() {
        val h = fresh()
        assertEquals(MalachiteStage.Lumpy, h.stage)
        assertFalse(h.state.caked)
        // 判据③初始口径：0.5×0.62 + 0.3×0.3 = 0.40
        assertEquals(0.40f, h.state.verdure, 1e-6f)
    }

    @Test
    fun `crush outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(MalachiteEvent.SetCrush(-0.2f))
        assertEquals(0f, h.state.spec.crushRatio, 1e-6f)
        h.dispatch(MalachiteEvent.SetCrush(1.3f))
        assertEquals(1f, h.state.spec.crushRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(MalachiteMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `binder outside zero one is clamped`() {
        val h = fresh()
        h.dispatch(MalachiteEvent.SetBinder(-0.1f))
        assertEquals(0f, h.state.spec.binderRatio, 1e-6f)
        h.dispatch(MalachiteEvent.SetBinder(1.2f))
        assertEquals(1f, h.state.spec.binderRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(MalachiteMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `verdure follows crush weight sixty two and binder weight thirty`() {
        val h = fresh(MalachiteSpec(crushRatio = 1f, binderRatio = 1f))
        // 判据③上沿：1×0.62 + 1×0.3 = 0.92
        assertEquals(0.92f, h.state.verdure, 1e-6f)
        val h2 = fresh(MalachiteSpec(crushRatio = 0f, binderRatio = 0f))
        assertEquals(0f, h2.state.verdure, 1e-6f)
    }

    @Test
    fun `cake under binder gate is rejected and stays loose`() {
        val h = fresh(MalachiteSpec(crushRatio = 0.8f, binderRatio = 0.1f))
        h.dispatch(MalachiteEvent.Cake)
        // 判据④：胶结比 0.1 < 0.15，结饼被挡回。
        assertFalse(h.state.caked)
        assertEquals(MalachiteMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `cake above binder gate reaches vivid`() {
        val h = fresh(MalachiteSpec(crushRatio = 0.8f, binderRatio = 0.3f))
        h.dispatch(MalachiteEvent.Cake)
        assertTrue(h.state.caked)
        assertEquals(MalachiteStage.Vivid, h.stage)
        assertEquals(MalachiteMark.VIVID, h.lastMark)
        assertEquals(1, h.stats.vividCount)
    }

    @Test
    fun `repeated identical params are idempotent`() {
        val h = fresh()
        h.dispatch(MalachiteEvent.SetCrush(0.5f))
        h.dispatch(MalachiteEvent.SetBinder(0.3f))
        h.dispatch(MalachiteEvent.SetCrush(0.5f))
        h.dispatch(MalachiteEvent.SetBinder(0.3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(MalachiteMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `four stages lumpy crushed vivid reset are reachable`() {
        val h = fresh(MalachiteSpec(crushRatio = 0.6f, binderRatio = 0.3f))
        assertEquals(MalachiteStage.Lumpy, h.stage)
        h.dispatch(MalachiteEvent.SetCrush(0.6f))
        assertEquals(MalachiteStage.Crushed, h.stage)
        h.dispatch(MalachiteEvent.Cake)
        assertEquals(MalachiteStage.Vivid, h.stage)
        h.dispatch(MalachiteEvent.Reset)
        assertEquals(MalachiteStage.Reset, h.stage)
    }

    @Test
    fun `lower edge zero zero yields minimal verdure`() {
        val h = fresh(MalachiteSpec(crushRatio = 0f, binderRatio = 0f))
        assertEquals(0f, h.state.verdure, 1e-6f)
        assertFalse(h.state.caked)
    }

    @Test
    fun `upper edge one one stays within band`() {
        val h = fresh(MalachiteSpec(crushRatio = 1f, binderRatio = 1f))
        assertTrue(h.state.verdure <= 1f)
        assertEquals(1f, h.state.spec.crushRatio, 1e-6f)
        assertEquals(1f, h.state.spec.binderRatio, 1e-6f)
    }

    @Test
    fun `non finite crush enters invalid`() {
        val h = fresh()
        h.dispatch(MalachiteEvent.SetCrush(Float.NaN))
        assertEquals(MalachiteMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `vivid host dropping binder under gate falls back to crushed`() {
        val h = fresh(MalachiteSpec(crushRatio = 0.8f, binderRatio = 0.3f))
        h.dispatch(MalachiteEvent.Cake)
        assertEquals(MalachiteStage.Vivid, h.stage)
        h.dispatch(MalachiteEvent.SetBinder(0.1f))
        // 二阶影响：胶比跌破闸门，结饼状态即时收口为 false，粘性态回落。
        assertFalse(h.state.caked)
        assertEquals(MalachiteStage.Crushed, h.stage)
    }

    @Test
    fun `reset restores seed but keeps accumulated stats`() {
        val h = fresh()
        h.dispatch(MalachiteEvent.SetCrush(0.8f))
        h.dispatch(MalachiteEvent.Cake)
        h.dispatch(MalachiteEvent.Reset)
        assertEquals(MalachiteStage.Reset, h.stage)
        assertFalse(h.state.caked)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and merge is associative`() {
        val h = fresh()
        h.dispatch(MalachiteEvent.SetCrush(1.3f))
        h.dispatch(MalachiteEvent.Cake)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val a = Inkmalachite2Stats.Empty.bump("successCount").bump("clampedCount")
        val b = Inkmalachite2Stats.Empty.bump("successCount")
        val c = Inkmalachite2Stats.Empty.bump("idempotentCount")
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a, Inkmalachite2Stats.Empty.merge(a))
        assertTrue(Inkmalachite2Stats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `non finite binder enters invalid`() {
        val h = fresh()
        h.dispatch(MalachiteEvent.SetBinder(Float.NaN))
        assertEquals(MalachiteMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertFalse(h.state.caked)
    }

    @Test
    fun `reset after invalid clears mark and restores seed`() {
        val h = fresh()
        h.dispatch(MalachiteEvent.SetCrush(Float.POSITIVE_INFINITY))
        h.dispatch(MalachiteEvent.Reset)
        assertEquals(MalachiteStage.Reset, h.stage)
        assertEquals(MalachiteMark.PLAIN, h.lastMark)
        assertEquals(0.5f, h.state.spec.crushRatio, 1e-6f)
        assertEquals(0.3f, h.state.spec.binderRatio, 1e-6f)
    }

    @Test
    fun `cake at binder gate point fifteen reaches vivid`() {
        val h = fresh(MalachiteSpec(crushRatio = 0.8f, binderRatio = 0.15f))
        h.dispatch(MalachiteEvent.Cake)
        assertTrue(h.state.caked)
        assertEquals(MalachiteStage.Vivid, h.stage)
    }
}
