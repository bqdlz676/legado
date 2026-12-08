package io.legado.app.core.host.shelfregula

import io.legado.app.core.host.shelfregula.ShelfregulaEvent
import io.legado.app.core.host.shelfregula.ShelfregulaHost
import io.legado.app.core.host.shelfregula.ShelfregulaMark
import io.legado.app.core.host.shelfregula.ShelfregulaStage
import io.legado.app.core.host.shelfregula.ShelfregulaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 规线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfregulaHostTest {

    @Test
    fun `fresh host starts empty with zero division and no drift`() {
        val h = ShelfregulaHost()
        assertEquals(ShelfregulaStage.Empty, h.stage)
        assertEquals(0f, h.state.division, 1e-4f)
        assertFalse(h.state.drifted)
    }

    @Test
    fun `set line seeds condition and leaves host non empty`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        assertTrue(h.stage != ShelfregulaStage.Empty)
        assertEquals(12f, h.state.spec.lineWidthMm, 1e-4f)
    }

    @Test
    fun `full line and sixteen panels land ready without drift`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(24f))
        h.dispatch(ShelfregulaEvent.SetPanels(16))
        // 24/24×0.4 + 16/24×0.6 = 0.4 + 0.4 = 0.8；分格 16 不大于 16，不跑线。
        assertEquals(0.8f, h.state.division, 1e-4f)
        assertFalse(h.state.drifted)
        assertEquals(ShelfregulaStage.Ready, h.stage)
    }

    @Test
    fun `division blends line and panel parts`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        h.dispatch(ShelfregulaEvent.SetPanels(12))
        // 12/24×0.4 + 12/24×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.division, 1e-4f)
    }

    @Test
    fun `line below one clamps to one and counts clamped`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(0f))
        assertEquals(1f, h.state.spec.lineWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfregulaMark.CLAMPED, h.lastMark)
        assertEquals(ShelfregulaStage.Degraded, h.stage)
    }

    @Test
    fun `line above twenty four clamps to twenty four`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(30f))
        assertEquals(24f, h.state.spec.lineWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `panels below two clamps to two`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        h.dispatch(ShelfregulaEvent.SetPanels(1))
        assertEquals(2, h.state.spec.panelCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfregulaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `panels above twenty four clamps to twenty four`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        h.dispatch(ShelfregulaEvent.SetPanels(30))
        assertEquals(24, h.state.spec.panelCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seventeen panels are flagged drifted`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(24f))
        h.dispatch(ShelfregulaEvent.SetPanels(17))
        // 0.4 + 17/24×0.6 = 0.4 + 0.425 = 0.825。
        assertEquals(0.825f, h.state.division, 1e-4f)
        assertTrue(h.state.drifted)
        assertEquals(1, h.stats.driftedCount)
        assertEquals(ShelfregulaMark.DRIFTED, h.lastMark)
        assertEquals(ShelfregulaStage.Degraded, h.stage)
    }

    @Test
    fun `second line dispatch does not double count drifted`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(24f))
        h.dispatch(ShelfregulaEvent.SetPanels(17))
        assertEquals(1, h.stats.driftedCount)
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        assertEquals(1, h.stats.driftedCount)
    }

    @Test
    fun `sixteen panels are not drifted`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(24f))
        h.dispatch(ShelfregulaEvent.SetPanels(16))
        assertFalse(h.state.drifted)
        assertEquals(0, h.stats.driftedCount)
    }

    @Test
    fun `repeating same line and panels is idempotent`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        h.dispatch(ShelfregulaEvent.SetPanels(12))
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        h.dispatch(ShelfregulaEvent.SetPanels(12))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfregulaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.division, 1e-4f)
    }

    @Test
    fun `panels before line is rejected and stays empty`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetPanels(12))
        assertEquals(ShelfregulaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfregulaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite line fails and later actions are rejected`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(Float.NaN))
        assertEquals(ShelfregulaStage.Failed, h.stage)
        assertEquals(ShelfregulaMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
        h.dispatch(ShelfregulaEvent.SetPanels(12))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        h.dispatch(ShelfregulaEvent.SetPanels(12))
        h.dispatch(ShelfregulaEvent.Reset)
        assertEquals(ShelfregulaStage.Empty, h.stage)
        assertEquals(0f, h.state.division, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(30f))
        h.dispatch(ShelfregulaEvent.SetLine(12f))
        assertEquals(ShelfregulaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(30f))
        h.dispatch(ShelfregulaEvent.SetPanels(17))
        h.dispatch(ShelfregulaEvent.SetPanels(17))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["driftedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfregulaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：线宽等于下限 1mm 不钳制，回读线宽，标记 PLAIN，不计 clamped。
    @Test
    fun `line equal lower bound clamps neither`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(1f))
        assertEquals(1f, h.state.spec.lineWidthMm, 1e-4f)
        assertEquals(ShelfregulaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：分格数等于上限 24 不钳制，回读分格数，不计 clamped。
    @Test
    fun `panels equal upper bound clamps neither`() {
        val h = ShelfregulaHost()
        h.dispatch(ShelfregulaEvent.SetLine(24f))
        h.dispatch(ShelfregulaEvent.SetPanels(24))
        assertEquals(24, h.state.spec.panelCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
