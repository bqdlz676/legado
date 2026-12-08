package io.legado.app.core.host.readingpergula2

import io.legado.app.core.host.readingpergula2.Readingpergula2Event
import io.legado.app.core.host.readingpergula2.Readingpergula2Host
import io.legado.app.core.host.readingpergula2.Readingpergula2Mark
import io.legado.app.core.host.readingpergula2.Readingpergula2Stage
import io.legado.app.core.host.readingpergula2.Readingpergula2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凉棚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingpergula2HostTest {

    @Test
    fun `fresh host starts empty with zero shade and not sagging`() {
        val h = Readingpergula2Host()
        assertEquals(Readingpergula2Stage.Empty, h.stage)
        assertEquals(0f, h.state.shade, 1e-6f)
        assertFalse(h.state.sagging)
    }

    @Test
    fun `set bays lands ready with configured bays`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(4))
        assertEquals(Readingpergula2Stage.Ready, h.stage)
        assertEquals(4, h.state.spec.bays)
    }

    @Test
    fun `full bays and full canvas computes full shade`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(8))
        h.dispatch(Readingpergula2Event.SetCanvas(100))
        assertEquals(1f, h.state.shade, 1e-6f)
    }

    @Test
    fun `single bay and bare canvas computes low shade`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(1))
        h.dispatch(Readingpergula2Event.SetCanvas(0))
        assertEquals(0.0375f, h.state.shade, 1e-4f)
    }

    @Test
    fun `four bays and half canvas computes half shade`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(4))
        h.dispatch(Readingpergula2Event.SetCanvas(50))
        assertEquals(0.5f, h.state.shade, 1e-6f)
    }

    @Test
    fun `seven bays marks sagging and counts`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(7))
        h.dispatch(Readingpergula2Event.SetCanvas(50))
        assertTrue(h.state.sagging)
        assertEquals(1, h.stats.saggingCount)
        // lastMark 只记最近一条事件处置：帆布 50 合规落地后覆盖上一条间数的 SAGGING 标记；
        // 下坠状态仍由 state.sagging 回读保持，阶段仍 Degraded。
        assertEquals(Readingpergula2Mark.PLAIN, h.lastMark)
        assertEquals(Readingpergula2Stage.Degraded, h.stage)
    }

    @Test
    fun `six bays stays not sagging`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(6))
        h.dispatch(Readingpergula2Event.SetCanvas(50))
        assertFalse(h.state.sagging)
        assertEquals(0, h.stats.saggingCount)
    }

    @Test
    fun `bays below one and above eight both clamp`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(0))
        assertEquals(1, h.state.spec.bays)
        h.dispatch(Readingpergula2Event.SetBays(12))
        assertEquals(8, h.state.spec.bays)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingpergula2Stage.Degraded, h.stage)
    }

    @Test
    fun `canvas below zero and above hundred both clamp`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(4))
        h.dispatch(Readingpergula2Event.SetCanvas(-10))
        assertEquals(0, h.state.spec.canvasPct)
        h.dispatch(Readingpergula2Event.SetCanvas(130))
        assertEquals(100, h.state.spec.canvasPct)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `canvas before bays is rejected and stays empty`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetCanvas(50))
        assertEquals(Readingpergula2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingpergula2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same bays is idempotent and state unchanged`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(4))
        val before = h.state.shade
        h.dispatch(Readingpergula2Event.SetBays(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingpergula2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.shade, 1e-6f)
        assertEquals(4, h.state.spec.bays)
    }

    @Test
    fun `repeated same canvas is idempotent`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(4))
        h.dispatch(Readingpergula2Event.SetCanvas(50))
        h.dispatch(Readingpergula2Event.SetCanvas(50))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(50, h.state.spec.canvasPct)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(0))
        h.dispatch(Readingpergula2Event.SetCanvas(130))
        h.dispatch(Readingpergula2Event.Reset)
        assertEquals(Readingpergula2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.bays)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingpergula2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设间数 + 设覆盖率两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(4))
        h.dispatch(Readingpergula2Event.SetCanvas(50))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅间数 8、帆布未设取 0，遮阴 = 0 + 8/8×0.3 = 0.3；间数 > 6 判下坠。
    @Test
    fun `bays only blends zero canvas part`() {
        val h = Readingpergula2Host()
        h.dispatch(Readingpergula2Event.SetBays(8))
        assertEquals(0.3f, h.state.shade, 1e-4f)
        assertTrue(h.state.sagging)
    }
}
