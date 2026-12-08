package io.legado.app.core.host.inkgridpaper

import io.legado.app.core.host.inkgridpaper.GridMark
import io.legado.app.core.host.inkgridpaper.GridStage
import io.legado.app.core.host.inkgridpaper.InkgridpaperEvent
import io.legado.app.core.host.inkgridpaper.InkgridpaperHost
import io.legado.app.core.host.inkgridpaper.InkgridpaperStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 稿纸格状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkgridpaperHostTest {

    private fun hostWithGrid(rows: Int = 4, cols: Int = 4): InkgridpaperHost {
        val h = InkgridpaperHost()
        h.dispatch(InkgridpaperEvent.Resize(rows, cols))
        return h
    }

    @Test
    fun `fresh host starts empty with no grid`() {
        val h = InkgridpaperHost()
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(0, h.state.spec.rows)
        assertEquals(0, h.state.spec.cols)
        assertEquals(0f, h.state.spec.linePx, 0f)
        assertFalse(h.state.visible)
    }

    @Test
    fun `clean resize lays grid and lands ready`() {
        val h = hostWithGrid(4, 4)
        assertEquals(GridStage.Ready, h.stage)
        assertEquals(4, h.state.spec.rows)
        assertEquals(4, h.state.spec.cols)
        assertEquals(1.0f, h.state.spec.linePx, 0f)
        assertTrue(h.state.visible)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0, h.stats.suppressedCount)
    }

    @Test
    fun `grid dimensions clamp to one sixty range both sides`() {
        val h = hostWithGrid(0, 70)
        assertEquals(1, h.state.spec.rows)
        assertEquals(60, h.state.spec.cols)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(GridStage.Degraded, h.stage)
    }

    @Test
    fun `line width below minimum clamps to half`() {
        val h = hostWithGrid(3, 3)
        h.dispatch(InkgridpaperEvent.SetLineWidth(0.1f))
        assertEquals(0.5f, h.state.spec.linePx, 0f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(GridMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `line width above maximum clamps to two`() {
        val h = hostWithGrid(3, 3)
        h.dispatch(InkgridpaperEvent.SetLineWidth(3.0f))
        assertEquals(2.0f, h.state.spec.linePx, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dense grid over one thousand two hundred suppresses visibility`() {
        val h = hostWithGrid(40, 40)
        assertFalse(h.state.visible)
        assertEquals(1, h.stats.suppressedCount)
        assertEquals(GridMark.SUPPRESSED, h.lastMark)
        assertEquals(GridStage.Degraded, h.stage)
    }

    @Test
    fun `product exactly one thousand two hundred stays visible`() {
        val h = hostWithGrid(30, 40)
        assertTrue(h.state.visible)
        assertEquals(0, h.stats.suppressedCount)
        assertEquals(GridStage.Ready, h.stage)
    }

    @Test
    fun `set visible true without size is rejected and counted`() {
        val h = InkgridpaperHost()
        h.dispatch(InkgridpaperEvent.SetVisible(true))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GridMark.REJECTED, h.lastMark)
        assertEquals(GridStage.Empty, h.stage)
    }

    @Test
    fun `set visible false without size is accepted and stays empty`() {
        val h = InkgridpaperHost()
        h.dispatch(InkgridpaperEvent.SetVisible(false))
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(GridStage.Empty, h.stage)
    }

    @Test
    fun `set visible true after size ready shows grid`() {
        val h = hostWithGrid(3, 3)
        h.dispatch(InkgridpaperEvent.SetVisible(true))
        assertTrue(h.state.visible)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `non finite line width lands failed with reason`() {
        val h = InkgridpaperHost()
        h.dispatch(InkgridpaperEvent.SetLineWidth(Float.NaN))
        assertEquals(GridStage.Failed, h.stage)
        assertNotNull(h.reason)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithGrid(0, 70)
        h.dispatch(InkgridpaperEvent.Reset)
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(0, h.state.spec.rows)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dense resize then small resize restores visibility`() {
        val h = hostWithGrid(40, 40)
        assertFalse(h.state.visible)
        h.dispatch(InkgridpaperEvent.Resize(5, 5))
        assertTrue(h.state.visible)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithGrid(0, 70)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkgridpaperStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names line width field`() {
        val h = InkgridpaperHost()
        h.dispatch(InkgridpaperEvent.SetLineWidth(Float.NaN))
        assertTrue(h.reason!!.contains("linePx"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkgridpaperHost()
        h.dispatch(InkgridpaperEvent.SetLineWidth(Float.POSITIVE_INFINITY))
        h.dispatch(InkgridpaperEvent.Reset)
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(GridMark.PLAIN, h.lastMark)
    }
}
