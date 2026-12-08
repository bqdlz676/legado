package io.legado.app.core.host.merctile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瓦片定位契约：瓦片号 / 瓦片内像素 / 瓦片总数逐项断言，越界与边界分支各列一例。
 * 瓦片号结构复用 GlobeTileCoord，行列语义不另立一套。
 */
class MerctileHostTest {

    private val host = MerctileHost()
    private val stamp = 1733548800000L

    @Test
    fun locateReadyMiddleTile() {
        val r = host.locate(MerctileInput(300L, 700L, 3, stamp))
        assertTrue(r is MerctileResult.Ready)
        val ready = r as MerctileResult.Ready
        assertEquals(1, ready.coord.x)
        assertEquals(2, ready.coord.y)
        assertEquals(44, ready.innerPx)
        assertEquals(188, ready.innerPy)
        assertEquals(8, ready.tileCount)
    }

    @Test
    fun locateReadyLastTile() {
        val r = host.locate(MerctileInput(2047L, 2047L, 3, stamp))
        val ready = r as MerctileResult.Ready
        assertEquals(7, ready.coord.x)
        assertEquals(7, ready.coord.y)
        assertEquals(255, ready.innerPx)
        assertEquals(255, ready.innerPy)
        assertEquals(8, ready.tileCount)
    }

    @Test
    fun locateBoundaryPixelDegrades() {
        val r = host.locate(MerctileInput(256L, 256L, 3, stamp))
        assertTrue(r is MerctileResult.Degraded)
        val degraded = r as MerctileResult.Degraded
        assertEquals("merc.tile.tile_boundary", degraded.reasonKey)
        assertEquals("merc.tile.sug_align_seam", degraded.suggestionKey)
    }

    @Test
    fun locateOriginDegrades() {
        val r = host.locate(MerctileInput(0L, 0L, 0, stamp))
        assertTrue(r is MerctileResult.Degraded)
        assertEquals("merc.tile.tile_boundary", host.reasonOf(r))
    }

    @Test
    fun tileCountZoomZeroIsOne() {
        val r = host.locate(MerctileInput(255L, 255L, 0, stamp))
        val ready = r as MerctileResult.Ready
        assertEquals(1, ready.tileCount)
    }

    @Test
    fun tileCountZoomThreeIsEight() {
        val r = host.locate(MerctileInput(300L, 700L, 3, stamp))
        assertEquals(8, (r as MerctileResult.Ready).tileCount)
    }

    @Test
    fun invalidZoomNegativeFails() {
        val r = host.locate(MerctileInput(0L, 0L, -1, stamp))
        assertTrue(r is MerctileResult.Failed)
        assertEquals(1, (r as MerctileResult.Failed).code)
    }

    @Test
    fun invalidZoomOverContractMaxFails() {
        val r = host.locate(MerctileInput(0L, 0L, 19, stamp))
        assertTrue(r is MerctileResult.Failed)
        assertEquals(1, (r as MerctileResult.Failed).code)
    }

    @Test
    fun negativePixelXFails() {
        val r = host.locate(MerctileInput(-1L, 100L, 3, stamp))
        assertTrue(r is MerctileResult.Failed)
        assertEquals(2, (r as MerctileResult.Failed).code)
    }

    @Test
    fun negativePixelYFails() {
        val r = host.locate(MerctileInput(100L, -1L, 3, stamp))
        assertTrue(r is MerctileResult.Failed)
        assertEquals(2, (r as MerctileResult.Failed).code)
    }

    @Test
    fun tileXOutOfRangeFails() {
        val r = host.locate(MerctileInput(3000L, 100L, 3, stamp))
        assertTrue(r is MerctileResult.Failed)
        assertEquals(3, (r as MerctileResult.Failed).code)
    }

    @Test
    fun tileYOutOfRangeFails() {
        val r = host.locate(MerctileInput(100L, 3000L, 3, stamp))
        assertTrue(r is MerctileResult.Failed)
        assertEquals(3, (r as MerctileResult.Failed).code)
    }

    @Test
    fun nowMsEchoedBackThroughResult() {
        val r = host.locate(MerctileInput(300L, 700L, 3, stamp))
        assertEquals(stamp, host.snapshotMs(r))
    }

    @Test
    fun reasonOfPicksStateKey() {
        val ready = host.locate(MerctileInput(300L, 700L, 3, stamp))
        val failed = host.locate(MerctileInput(-1L, 100L, 3, stamp))
        assertEquals("merc.tile.ok_title", host.reasonOf(ready))
        assertEquals("merc.tile.pixel_negative", host.reasonOf(failed))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val ready = host.locate(MerctileInput(300L, 700L, 3, stamp))
        val failed = host.locate(MerctileInput(3000L, 100L, 3, stamp))
        assertEquals("merc.tile.sug_none", host.suggestionOf(ready))
        assertEquals("merc.tile.sug_check_tile", host.suggestionOf(failed))
    }

    @Test
    fun statsOfMapsReadyAndFailed() {
        val ready = host.locate(MerctileInput(300L, 700L, 3, stamp))
        val failed = host.locate(MerctileInput(-1L, 100L, 3, stamp))
        assertEquals(1, MerctileStats.of(ready).readyCount)
        assertEquals(1, MerctileStats.of(failed).failedCount)
        assertEquals("Ready", MerctileStats.stateOf(ready))
        assertEquals("Failed", MerctileStats.stateOf(failed))
    }

    @Test
    fun readyCoordCarriesZoomAndRowColumn() {
        val r = host.locate(MerctileInput(513L, 257L, 3, stamp))
        val ready = r as MerctileResult.Ready
        assertEquals(3, ready.coord.z)
        assertEquals(2, ready.coord.x)
        assertEquals(1, ready.coord.y)
    }

    @Test
    fun readyInnerPixelIsModuloTileEdge() {
        val r = host.locate(MerctileInput(700L, 511L, 3, stamp))
        val ready = r as MerctileResult.Ready
        assertEquals(188, ready.innerPx)
        assertEquals(255, ready.innerPy)
    }
}
