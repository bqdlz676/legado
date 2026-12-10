package io.legado.app.core.host.shelfregion

import io.legado.app.core.host.shelfregion.RegionHit
import io.legado.app.core.host.shelfregion.RegionMark
import io.legado.app.core.host.shelfregion.RegionStage
import io.legado.app.core.host.shelfregion.ShelfregionEvent
import io.legado.app.core.host.shelfregion.ShelfregionHost
import io.legado.app.core.host.shelfregion.ShelfregionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架区域命中单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfregionHostTest {

    private fun host() = ShelfregionHost()

    private fun readyGrid(h: ShelfregionHost, count: Int = 6) {
        h.dispatch(
            ShelfregionEvent.GridReady(
                columns = 3,
                rows = 2,
                cellWidth = 100,
                cellHeight = 140,
                gap = 12,
                padding = 16,
                count = count,
            ),
        )
    }

    @Test
    fun `initial state empty`() {
        val h = host()
        assertEquals(RegionStage.Empty, h.stage)
    }

    @Test
    fun `tap first cell hits index zero`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 66, y = 86))
        val hit = h.state.hit as RegionHit.Hit
        assertEquals(0, hit.index)
        assertEquals(0, hit.row)
        assertEquals(0, hit.col)
        assertEquals(RegionMark.HIT, h.lastMark)
        assertEquals(RegionStage.Ready, h.stage)
        assertEquals(1, h.stats.hitCount)
    }

    @Test
    fun `tap middle cell hits index one`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 178, y = 86))
        val hit = h.state.hit as RegionHit.Hit
        // innerX=178-16=162，col=162/(100+12)=1；row=0；index=row×3+col=1。
        assertEquals(1, hit.index)
        assertEquals(1, hit.col)
    }

    @Test
    fun `tap last cell hits index five`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 290, y = 238))
        val hit = h.state.hit as RegionHit.Hit
        assertEquals(5, hit.index)
        assertEquals(1, hit.row)
        assertEquals(2, hit.col)
    }

    @Test
    fun `tap second row first col hits index three`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 66, y = 238))
        val hit = h.state.hit as RegionHit.Hit
        assertEquals(3, hit.index)
        assertEquals(1, hit.row)
        assertEquals(0, hit.col)
    }

    @Test
    fun `negative coordinate out of bounds`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = -4, y = 86))
        val miss = h.state.hit as RegionHit.Miss
        assertEquals(ShelfregionHost.REASON_OUT_OF_BOUNDS, miss.reason)
        assertEquals(RegionMark.OUT_OF_BOUNDS, h.lastMark)
        assertEquals(1, h.stats.outOfBoundsCount)
        assertEquals(RegionStage.Degraded, h.stage)
    }

    @Test
    fun `beyond columns out of bounds`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 352, y = 86))
        val miss = h.state.hit as RegionHit.Miss
        assertEquals(ShelfregionHost.REASON_OUT_OF_BOUNDS, miss.reason)
        assertEquals(RegionStage.Degraded, h.stage)
    }

    @Test
    fun `gap strip reports gap miss`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 122, y = 86))
        val miss = h.state.hit as RegionHit.Miss
        assertEquals(ShelfregionHost.REASON_GAP, miss.reason)
        assertEquals(RegionMark.MISS, h.lastMark)
    }

    @Test
    fun `empty slot miss when index beyond count`() {
        val h = host()
        readyGrid(h, count = 2)
        h.dispatch(ShelfregionEvent.Tap(x = 290, y = 86))
        val miss = h.state.hit as RegionHit.Miss
        assertEquals(ShelfregionHost.REASON_EMPTY_SLOT, miss.reason)
    }

    @Test
    fun `tap before grid ready reports no grid`() {
        val h = host()
        h.dispatch(ShelfregionEvent.Tap(x = 66, y = 86))
        val miss = h.state.hit as RegionHit.Miss
        assertEquals(ShelfregionHost.REASON_NO_GRID, miss.reason)
        assertEquals(RegionStage.Empty, h.stage)
    }

    @Test
    fun `invalid grid geometry failed`() {
        val h = host()
        h.dispatch(
            ShelfregionEvent.GridReady(
                columns = 3,
                rows = 2,
                cellWidth = 0,
                cellHeight = 140,
                gap = 12,
                padding = 16,
                count = 6,
            ),
        )
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RegionMark.INVALID, h.lastMark)
        assertEquals(RegionStage.Failed, h.stage)
    }

    @Test
    fun `reset restores empty state`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 66, y = 86))
        h.dispatch(ShelfregionEvent.Reset)
        assertEquals(RegionStage.Empty, h.stage)
        assertTrue(h.state.hit is RegionHit.Miss)
    }

    @Test
    fun `stats snapshot and empty stats`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 66, y = 86))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["tapTotal"])
        val empty = ShelfregionStats.Empty
        assertEquals(0, empty.tapTotal)
        assertTrue(empty.snapshot().values.all { it == 0 })
    }

    // 主路径：卡内右边界内侧（x=115，remX=99）仍命中首格 col 0，不进间隙。
    @Test
    fun `inside cell right edge still hits`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 115, y = 86))
        val hit = h.state.hit as RegionHit.Hit
        assertEquals(0, hit.col)
        assertEquals(0, hit.index)
        assertEquals(RegionMark.HIT, h.lastMark)
    }

    // 边界：间隙条带起点（x=116，remX=100）记间隙未命中，等号归属间隙。
    @Test
    fun `gap strip start reports gap miss`() {
        val h = host()
        readyGrid(h)
        h.dispatch(ShelfregionEvent.Tap(x = 116, y = 86))
        val miss = h.state.hit as RegionHit.Miss
        assertEquals(ShelfregionHost.REASON_GAP, miss.reason)
        assertEquals(RegionMark.MISS, h.lastMark)
    }
}
