package io.legado.app.core.host.readingpulpitum3

import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Event
import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Host
import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Mark
import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Stage
import io.legado.app.core.host.readingpulpitum3.Readingpulpitum3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 台前壁状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingpulpitum3HostTest {

    @Test
    fun `fresh host starts empty with zero backdrop and not dwarfed`() {
        val h = Readingpulpitum3Host()
        assertEquals(Readingpulpitum3Stage.Empty, h.stage)
        assertEquals(0f, h.state.backdrop, 1e-6f)
        assertFalse(h.state.dwarfed)
    }

    @Test
    fun `set panels lands ready with configured panels`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        assertEquals(Readingpulpitum3Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.panels)
    }

    @Test
    fun `full panels and full height computes full backdrop`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(10))
        h.dispatch(Readingpulpitum3Event.SetHeight(3000))
        assertEquals(1f, h.state.backdrop, 1e-6f)
        assertEquals(Readingpulpitum3Stage.Ready, h.stage)
    }

    @Test
    fun `low panels and low height computes low backdrop`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(2))
        h.dispatch(Readingpulpitum3Event.SetHeight(600))
        assertEquals(0.2f, h.state.backdrop, 1e-6f)
    }

    @Test
    fun `mid values compute mid backdrop`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        h.dispatch(Readingpulpitum3Event.SetHeight(1800))
        assertEquals(0.6f, h.state.backdrop, 1e-6f)
    }

    @Test
    fun `panels below two and above ten both clamp`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(0))
        assertEquals(2, h.state.spec.panels)
        h.dispatch(Readingpulpitum3Event.SetPanels(12))
        assertEquals(10, h.state.spec.panels)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingpulpitum3Stage.Degraded, h.stage)
    }

    @Test
    fun `height below six hundred and above three thousand both clamp`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        h.dispatch(Readingpulpitum3Event.SetHeight(300))
        assertEquals(600, h.state.spec.heightMm)
        h.dispatch(Readingpulpitum3Event.SetHeight(4000))
        assertEquals(3000, h.state.spec.heightMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `height below one thousand marks dwarfed and counts`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        h.dispatch(Readingpulpitum3Event.SetHeight(900))
        assertTrue(h.state.dwarfed)
        assertEquals(1, h.stats.dwarfedCount)
        assertEquals(Readingpulpitum3Stage.Degraded, h.stage)
        assertEquals(Readingpulpitum3Mark.DWARFED, h.lastMark)
    }

    @Test
    fun `height at one thousand stays not dwarfed`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        h.dispatch(Readingpulpitum3Event.SetHeight(1000))
        assertFalse(h.state.dwarfed)
        assertEquals(0, h.stats.dwarfedCount)
    }

    @Test
    fun `repeated same panels is idempotent and state unchanged`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        val before = h.state.backdrop
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingpulpitum3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.backdrop, 1e-6f)
        assertEquals(6, h.state.spec.panels)
    }

    @Test
    fun `repeated same height is idempotent`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        h.dispatch(Readingpulpitum3Event.SetHeight(1800))
        h.dispatch(Readingpulpitum3Event.SetHeight(1800))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1800, h.state.spec.heightMm)
    }

    @Test
    fun `height before panels is rejected and stays empty`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetHeight(1800))
        assertEquals(Readingpulpitum3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingpulpitum3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `panels alone does not misjudge dwarfed`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(10))
        assertFalse(h.state.dwarfed)
        assertEquals(600, h.state.spec.heightMm)
        assertEquals(0, h.stats.dwarfedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(0))
        h.dispatch(Readingpulpitum3Event.SetHeight(4000))
        h.dispatch(Readingpulpitum3Event.Reset)
        assertEquals(Readingpulpitum3Stage.Empty, h.stage)
        assertEquals(2, h.state.spec.panels)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingpulpitum3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设板数 + 设壁高两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(6))
        h.dispatch(Readingpulpitum3Event.SetHeight(1800))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅板数 10、壁高未设取 600，背景 = 10/10×0.4 + 600/3000×0.6 = 0.52；壁高未设前不判过矮。
    @Test
    fun `panels only blends minimum height part`() {
        val h = Readingpulpitum3Host()
        h.dispatch(Readingpulpitum3Event.SetPanels(10))
        assertEquals(0.52f, h.state.backdrop, 1e-4f)
        assertFalse(h.state.dwarfed)
    }
}
