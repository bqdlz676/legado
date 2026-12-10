package io.legado.app.core.host.shelfabacus2

import io.legado.app.core.host.shelfabacus2.Shelfabacus2Event
import io.legado.app.core.host.shelfabacus2.Shelfabacus2Host
import io.legado.app.core.host.shelfabacus2.Shelfabacus2Mark
import io.legado.app.core.host.shelfabacus2.Shelfabacus2Stage
import io.legado.app.core.host.shelfabacus2.Shelfabacus2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 算盘板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfabacus2HostTest {

    @Test
    fun `fresh host starts empty with zero spread and not gappy`() {
        val h = Shelfabacus2Host()
        assertEquals(Shelfabacus2Stage.Empty, h.stage)
        assertEquals(0f, h.state.spread, 1e-6f)
        assertFalse(h.state.gappy)
    }

    @Test
    fun `set panel lands ready with configured panel`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(450))
        assertEquals(Shelfabacus2Stage.Ready, h.stage)
        assertEquals(450, h.state.spec.panelMm)
    }

    @Test
    fun `full panel and nine coffers computes full spread`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(900))
        h.dispatch(Shelfabacus2Event.SetCoffers(9))
        assertEquals(1f, h.state.spread, 1e-6f)
        assertEquals(Shelfabacus2Stage.Ready, h.stage)
    }

    @Test
    fun `min panel and one coffer computes low spread`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(100))
        h.dispatch(Shelfabacus2Event.SetCoffers(1))
        assertEquals(0.1111f, h.state.spread, 1e-3f)
    }

    @Test
    fun `mid values compute mid spread`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(450))
        h.dispatch(Shelfabacus2Event.SetCoffers(4))
        assertEquals(0.4722f, h.state.spread, 1e-3f)
    }

    @Test
    fun `panel below hundred and above nine hundred both clamp`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(60))
        assertEquals(100, h.state.spec.panelMm)
        h.dispatch(Shelfabacus2Event.SetPanel(1200))
        assertEquals(900, h.state.spec.panelMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfabacus2Stage.Degraded, h.stage)
    }

    @Test
    fun `coffers below one and above nine both clamp`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(450))
        h.dispatch(Shelfabacus2Event.SetCoffers(0))
        assertEquals(1, h.state.spec.coffers)
        h.dispatch(Shelfabacus2Event.SetCoffers(12))
        assertEquals(9, h.state.spec.coffers)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `two coffers marks gappy and counts`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(900))
        h.dispatch(Shelfabacus2Event.SetCoffers(2))
        assertTrue(h.state.gappy)
        assertEquals(1, h.stats.gappyCount)
        assertEquals(Shelfabacus2Stage.Degraded, h.stage)
        assertEquals(Shelfabacus2Mark.GAPPY, h.lastMark)
    }

    @Test
    fun `three coffers stays not gappy`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(900))
        h.dispatch(Shelfabacus2Event.SetCoffers(3))
        assertFalse(h.state.gappy)
        assertEquals(0, h.stats.gappyCount)
    }

    @Test
    fun `repeated same panel is idempotent and state unchanged`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(450))
        val before = h.state.spread
        h.dispatch(Shelfabacus2Event.SetPanel(450))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfabacus2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.spread, 1e-6f)
        assertEquals(450, h.state.spec.panelMm)
    }

    @Test
    fun `repeated same coffers is idempotent`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(450))
        h.dispatch(Shelfabacus2Event.SetCoffers(4))
        h.dispatch(Shelfabacus2Event.SetCoffers(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(4, h.state.spec.coffers)
    }

    @Test
    fun `set coffers before panel is rejected`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetCoffers(4))
        assertEquals(Shelfabacus2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfabacus2Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.coffers)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(60))
        h.dispatch(Shelfabacus2Event.SetCoffers(12))
        h.dispatch(Shelfabacus2Event.Reset)
        assertEquals(Shelfabacus2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.panelMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(60))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfabacus2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：面板宽等于下限 100 不钳制，标记 PLAIN，稀疏格数段取零。
    @Test
    fun `panel equal lower bound clamps neither`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(100))
        assertEquals(100, h.state.spec.panelMm)
        assertEquals(Shelfabacus2Mark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0.0556f, h.state.spread, 1e-3f)
    }

    // 边界：格数等于上限 9 不钳制，不计 clamped。
    @Test
    fun `coffers equal upper bound clamps neither`() {
        val h = Shelfabacus2Host()
        h.dispatch(Shelfabacus2Event.SetPanel(450))
        h.dispatch(Shelfabacus2Event.SetCoffers(9))
        assertEquals(9, h.state.spec.coffers)
        assertEquals(0, h.stats.clampedCount)
        assertFalse(h.state.gappy)
    }
}
