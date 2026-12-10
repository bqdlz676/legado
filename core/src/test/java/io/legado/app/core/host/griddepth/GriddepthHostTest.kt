package io.legado.app.core.host.griddepth

import io.legado.app.core.host.griddepth.GriddepthEvent
import io.legado.app.core.host.griddepth.GriddepthHost
import io.legado.app.core.host.griddepth.GriddepthMark
import io.legado.app.core.host.griddepth.GriddepthStage
import io.legado.app.core.host.griddepth.GriddepthStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压深纸厚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GriddepthHostTest {

    @Test
    fun `fresh host is empty with zero snapshot`() {
        val h = GriddepthHost()
        assertEquals(GriddepthStage.Empty, h.stage)
        assertEquals(0, h.state.raised)
        assertEquals(0, h.state.remaining)
        assertFalse(h.state.pierced)
    }

    @Test
    fun `safe depth below three fifths is ready with exact raised`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(3))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(GriddepthStage.Ready, h.stage)
        assertEquals(6, h.state.threshold)
        assertEquals(7, h.state.remaining)
        assertEquals(3, h.state.raised)
        assertFalse(h.state.pierced)
        assertEquals(6, h.state.suggestedDepth)
    }

    @Test
    fun `depth equal threshold stays clean boundary`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(6))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(GriddepthStage.Ready, h.stage)
        assertFalse(h.state.pierced)
        assertEquals(4, h.state.raised)
    }

    @Test
    fun `depth above three fifths pierces and degrades`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(7))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(GriddepthStage.Degraded, h.stage)
        assertTrue(h.state.pierced)
        assertEquals(3, h.state.remaining)
        assertEquals(3, h.state.raised)
        assertEquals(GriddepthMark.PIERCED, h.lastMark)
    }

    @Test
    fun `raised cannot exceed remaining paper`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(8))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(2, h.state.remaining)
        assertEquals(2, h.state.raised)
    }

    @Test
    fun `suggested depth floors to three fifths of paper`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(2))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(6, h.state.suggestedDepth)
    }

    @Test
    fun `depth equal paper leaves zero raised and pierces`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(10))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(0, h.state.remaining)
        assertEquals(0, h.state.raised)
        assertTrue(h.state.pierced)
        assertEquals(GriddepthStage.Degraded, h.stage)
    }

    @Test
    fun `depth through whole paper enters failed`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(12))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(GriddepthStage.Failed, h.stage)
        assertEquals(GriddepthHost.REASON_BREAKTHROUGH, h.reason)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `paper zero hits divide guard and fails`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(2))
        h.dispatch(GriddepthEvent.SetPaper(0))
        assertEquals(GriddepthStage.Failed, h.stage)
        assertEquals(GriddepthHost.REASON_PAPER_ILLEGAL, h.reason)
    }

    @Test
    fun `negative depth enters failed`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(-2))
        assertEquals(GriddepthStage.Failed, h.stage)
        assertEquals(GriddepthHost.REASON_DEPTH_NEGATIVE, h.reason)
    }

    @Test
    fun `depth before paper stays empty`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(3))
        assertEquals(GriddepthStage.Empty, h.stage)
        assertEquals(0, h.state.raised)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(3))
        h.dispatch(GriddepthEvent.SetPaper(10))
        h.dispatch(GriddepthEvent.Reset)
        assertEquals(GriddepthStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        // SetDepth、SetPaper 各计一次 successCount（Host.kt:99、:114）→ 2
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `events after failed are rejected and counted`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetPaper(0))
        h.dispatch(GriddepthEvent.SetDepth(3))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GriddepthMark.REJECTED, h.lastMark)
    }

    @Test
    fun `safe ready increments safe counter`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(2))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(1, h.stats.safeCount)
        assertEquals(0, h.stats.piercedCount)
    }

    @Test
    fun `pierce event increments pierced counter`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(9))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(1, h.stats.piercedCount)
    }

    @Test
    fun `remaining subtracts depth from paper`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(4))
        h.dispatch(GriddepthEvent.SetPaper(9))
        assertEquals(5, h.state.remaining)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(2))
        h.dispatch(GriddepthEvent.SetPaper(10))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["safeCount"])
        val emptySnap = GriddepthStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `spec view echoes current inputs`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(4))
        h.dispatch(GriddepthEvent.SetPaper(12))
        val spec = h.spec()
        assertEquals(4, spec.depth)
        assertEquals(12, spec.paper)
    }

    // 边界 · 纸厚极薄时建议压深回落到下限一。
    @Test
    fun `suggested depth floors to one on thin paper`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(0))
        h.dispatch(GriddepthEvent.SetPaper(1))
        assertEquals(0, h.state.threshold)
        assertEquals(1, h.state.suggestedDepth)
        assertEquals(1, h.state.remaining)
    }

    @Test
    fun `安全压穿穿透分项计数回查`() {
        val h = GriddepthHost()
        h.dispatch(GriddepthEvent.SetDepth(2))
        h.dispatch(GriddepthEvent.SetPaper(10))
        h.dispatch(GriddepthEvent.SetDepth(9))
        h.dispatch(GriddepthEvent.SetPaper(10))
        h.dispatch(GriddepthEvent.SetDepth(12))
        h.dispatch(GriddepthEvent.SetPaper(10))
        assertEquals(1, h.stats.safeCount)
        // depth=9 两次 recompute（SetDepth 9 / SetPaper 10）均 pierced=9>6，各 +1（Host.kt:149）→ 2
        assertEquals(2, h.stats.piercedCount)
        assertEquals(1, h.stats.failedCount)
    }
}
