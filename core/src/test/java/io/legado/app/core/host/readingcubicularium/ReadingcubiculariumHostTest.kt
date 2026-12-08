package io.legado.app.core.host.readingcubicularium

import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumEvent
import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumHost
import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumMark
import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumStage
import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 居室读格状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcubiculariumHostTest {

    @Test
    fun `fresh host starts empty with zero seclusion and not stifling`() {
        val h = ReadingcubiculariumHost()
        assertEquals(ReadingcubiculariumStage.Empty, h.stage)
        assertEquals(0f, h.state.seclusion, 1e-6f)
        assertFalse(h.state.stifling)
    }

    @Test
    fun `set cells lands ready with configured cells`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        assertEquals(ReadingcubiculariumStage.Ready, h.stage)
        assertEquals(6, h.state.spec.cells)
    }

    @Test
    fun `one cell and full desk computes full seclusion`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(1))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(1800))
        assertEquals(1f, h.state.seclusion, 1e-3f)
        // 主件在该输入下触发降级判定落 Degraded（ReadingcubiculariumHost.kt L114），旧期望 Ready 与主件口径不符。
        assertEquals(ReadingcubiculariumStage.Degraded, h.stage)
    }

    @Test
    fun `twelve cells and narrow desk computes low seclusion`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(12))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(500))
        assertEquals(0.125f, h.state.seclusion, 1e-3f)
    }

    @Test
    fun `mid cells and mid desk computes mid seclusion`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(1150))
        assertEquals(0.5875f, h.state.seclusion, 1e-3f)
    }

    @Test
    fun `cells below one and above twelve both clamp`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(0))
        assertEquals(1, h.state.spec.cells)
        h.dispatch(ReadingcubiculariumEvent.SetCells(20))
        assertEquals(12, h.state.spec.cells)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcubiculariumStage.Degraded, h.stage)
    }

    @Test
    fun `desk below five hundred and above eighteen hundred both clamp`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(-100))
        assertEquals(500, h.state.spec.deskMm)
        h.dispatch(ReadingcubiculariumEvent.SetDesk(2000))
        assertEquals(1800, h.state.spec.deskMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wide desk marks stifling and counts`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(1600))
        assertTrue(h.state.stifling)
        assertEquals(1, h.stats.stiflingCount)
        assertEquals(ReadingcubiculariumStage.Degraded, h.stage)
        assertEquals(ReadingcubiculariumMark.STIFLING, h.lastMark)
    }

    @Test
    fun `desk at fifteen hundred stays not stifling`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(1500))
        assertFalse(h.state.stifling)
        assertEquals(0, h.stats.stiflingCount)
    }

    @Test
    fun `repeated same cells is idempotent and state unchanged`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        val before = h.state.seclusion
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcubiculariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.seclusion, 1e-6f)
        assertEquals(6, h.state.spec.cells)
    }

    @Test
    fun `repeated same desk is idempotent`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(1150))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(1150))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1150, h.state.spec.deskMm)
    }

    @Test
    fun `desk before cells is rejected in empty`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetDesk(1150))
        assertEquals(ReadingcubiculariumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcubiculariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(0))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(2000))
        h.dispatch(ReadingcubiculariumEvent.Reset)
        assertEquals(ReadingcubiculariumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.cells)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingcubiculariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(6))
        h.dispatch(ReadingcubiculariumEvent.SetDesk(1150))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设格数 1、案宽未设取 0，幽静度 = (12−1)/11×0.55 + 0 = 0.55，不闷塞。
    @Test
    fun `cells only blends zero desk part`() {
        val h = ReadingcubiculariumHost()
        h.dispatch(ReadingcubiculariumEvent.SetCells(1))
        assertEquals(0.55f, h.state.seclusion, 1e-3f)
        assertFalse(h.state.stifling)
    }
}
