package io.legado.app.core.host.wmarktile

import io.legado.app.core.host.wmarktile.WmarktileEvent
import io.legado.app.core.host.wmarktile.WmarktileHost
import io.legado.app.core.host.wmarktile.WmarktileMark
import io.legado.app.core.host.wmarktile.WmarktileStage
import io.legado.app.core.host.wmarktile.WmarktileStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 平铺几何单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 行列数、总个数、裁边标记按整数口径钉死，除法前先判节拍非零。
 */
class WmarktileHostTest {

    private fun host() = WmarktileHost()

    @Test
    fun `fresh host starts empty with zero layout`() {
        val h = host()
        assertEquals(WmarktileStage.Empty, h.stage)
        assertEquals(0, h.state.cols)
        assertEquals(0, h.state.rows)
        assertEquals(0, h.state.total)
        assertFalse(h.state.clipped)
    }

    @Test
    fun `basic layout computes four by four with vertical leftover`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(300, 200, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(60, 40, 1L))
        h.dispatch(WmarktileEvent.SetGap(20, 10, 1L))
        assertEquals(4, h.state.cols)
        assertEquals(4, h.state.rows)
        assertEquals(16, h.state.total)
        assertTrue(h.state.clipped)
        assertEquals(WmarktileStage.Ready, h.stage)
    }

    @Test
    fun `exact fit in both directions needs no crop`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(300, 190, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(60, 40, 1L))
        h.dispatch(WmarktileEvent.SetGap(20, 10, 1L))
        assertEquals(4, h.state.cols)
        assertEquals(4, h.state.rows)
        assertEquals(16, h.state.total)
        assertFalse(h.state.clipped)
    }

    @Test
    fun `canvas smaller than one tile yields zero tiles and degrades`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(50, 50, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(60, 40, 1L))
        h.dispatch(WmarktileEvent.SetGap(20, 10, 1L))
        assertEquals(0, h.state.cols)
        assertEquals(0, h.state.total)
        assertEquals(WmarktileStage.Degraded, h.stage)
        assertEquals(WmarktileMark.ZERO_TILE, h.lastMark)
        // Canvas 首次 tileKnown=false 早退不计；TileSize、Gap 两次重算 cols=0 各计一次，共 2。
        assertEquals(2, h.stats.zeroTileCount)
    }

    @Test
    fun `negative canvas width fails with reason`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(-1, 200, 1L))
        assertEquals(WmarktileStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative canvas height fails`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(300, -8, 1L))
        assertEquals(WmarktileStage.Failed, h.stage)
        assertEquals(WmarktileMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero tile width fails`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetTileSize(0, 40, 1L))
        assertEquals(WmarktileStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative tile height fails`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetTileSize(60, -4, 1L))
        assertEquals(WmarktileStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative horizontal gap clamps to zero and counts clamped`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(300, 200, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(60, 40, 1L))
        h.dispatch(WmarktileEvent.SetGap(-5, 10, 1L))
        assertEquals(0, h.state.spec.gapX)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(WmarktileMark.CLAMPED, h.lastMark)
        assertEquals(WmarktileStage.Degraded, h.stage)
    }

    @Test
    fun `negative vertical gap clamps to zero`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(300, 200, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(60, 40, 1L))
        h.dispatch(WmarktileEvent.SetGap(20, -3, 1L))
        assertEquals(0, h.state.spec.gapY)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same canvas size is idempotent`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(300, 200, 1L))
        h.dispatch(WmarktileEvent.SetCanvas(300, 200, 2L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(WmarktileMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `failed stage rejects later layout events`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(-1, 200, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(60, 40, 1L))
        assertEquals(WmarktileStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WmarktileMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(300, 200, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(60, 40, 1L))
        h.dispatch(WmarktileEvent.Reset)
        assertEquals(WmarktileStage.Empty, h.stage)
        assertEquals(0, h.state.cols)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `zero gap uses tile size as pitch`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(120, 80, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(40, 40, 1L))
        h.dispatch(WmarktileEvent.SetGap(0, 0, 1L))
        assertEquals(3, h.state.cols)
        assertEquals(2, h.state.rows)
        assertEquals(6, h.state.total)
    }

    @Test
    fun `total count equals cols times rows`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(200, 160, 1L))
        h.dispatch(WmarktileEvent.SetTileSize(50, 40, 1L))
        h.dispatch(WmarktileEvent.SetGap(10, 10, 1L))
        assertEquals(3, h.state.cols)
        assertEquals(3, h.state.rows)
        assertEquals(9, h.state.total)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(WmarktileEvent.SetCanvas(300, 200, 1L))
        h.dispatch(WmarktileEvent.SetGap(-5, 10, 1L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = WmarktileStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
