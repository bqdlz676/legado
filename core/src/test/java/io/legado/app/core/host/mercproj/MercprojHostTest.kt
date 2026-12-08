package io.legado.app.core.host.mercproj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨卡托投影正反算契约：边界经纬、边界缩放档、反算回环与非法输入逐项断言。
 * 实测数值由查表定点表预计算后回写；纬度边界 0 / ±45 / ±85 单独断言。
 */
class MercprojHostTest {

    private val host = MercprojHost()
    private val stamp = 1733548800000L

    @Test
    fun forwardEquatorZeroLandsCenter() {
        val r = host.forward(MercprojFwdInput(0L, 0L, 0, stamp))
        assertTrue(r is MercprojResult.Ready)
        val ready = r as MercprojResult.Ready
        assertEquals(128L, ready.x)
        assertEquals(128L, ready.y)
    }

    @Test
    fun forwardLonPositive45PixelX() {
        val r = host.forward(MercprojFwdInput(45_000_000L, 0L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(160L, ready.x)
        assertEquals(128L, ready.y)
    }

    @Test
    fun forwardLonNegative45PixelX() {
        val r = host.forward(MercprojFwdInput(-45_000_000L, 0L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(96L, ready.x)
        assertEquals(128L, ready.y)
    }

    @Test
    fun forwardLatNorth45PixelY() {
        val r = host.forward(MercprojFwdInput(0L, 45_000_000L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(128L, ready.x)
        assertEquals(110L, ready.y)
    }

    @Test
    fun forwardLatSouth45PixelY() {
        val r = host.forward(MercprojFwdInput(0L, -45_000_000L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(128L, ready.x)
        assertEquals(146L, ready.y)
    }

    @Test
    fun forwardLatNorth85PixelYBoundary() {
        val r = host.forward(MercprojFwdInput(0L, 85_000_000L, 0, stamp))
        assertTrue(r is MercprojResult.Degraded)
        val degraded = r as MercprojResult.Degraded
        assertEquals(128L, degraded.x)
        assertEquals(64L, degraded.y)
    }

    @Test
    fun forwardLatSouth85PixelYBoundary() {
        val r = host.forward(MercprojFwdInput(0L, -85_000_000L, 0, stamp))
        assertTrue(r is MercprojResult.Degraded)
        val degraded = r as MercprojResult.Degraded
        assertEquals(128L, degraded.x)
        assertEquals(192L, degraded.y)
    }

    @Test
    fun forwardLonEastEdgePixelX() {
        val r = host.forward(MercprojFwdInput(180_000_000L, 0L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(256L, ready.x)
        assertEquals(128L, ready.y)
    }

    @Test
    fun forwardLonWestEdgePixelX() {
        val r = host.forward(MercprojFwdInput(-180_000_000L, 0L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(0L, ready.x)
        assertEquals(128L, ready.y)
    }

    @Test
    fun forwardZoom3Lat45Pixels() {
        val r = host.forward(MercprojFwdInput(45_000_000L, 45_000_000L, 3, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(1280L, ready.x)
        assertEquals(880L, ready.y)
    }

    @Test
    fun forwardZoom3LatNorth85Pixels() {
        val r = host.forward(MercprojFwdInput(0L, 85_000_000L, 3, stamp))
        val degraded = r as MercprojResult.Degraded
        assertEquals(1024L, degraded.x)
        assertEquals(514L, degraded.y)
    }

    @Test
    fun forwardZoom3LatSouth85Pixels() {
        val r = host.forward(MercprojFwdInput(0L, -85_000_000L, 3, stamp))
        val degraded = r as MercprojResult.Degraded
        assertEquals(1024L, degraded.x)
        assertEquals(1534L, degraded.y)
    }

    @Test
    fun backEquatorToZeroLonLat() {
        val r = host.back(MercprojBackInput(128L, 128L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(0L, ready.lonMicro)
        assertEquals(0L, ready.latMicro)
    }

    @Test
    fun backPixel45NorthRoundTrip() {
        val r = host.back(MercprojBackInput(160L, 110L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(45_000_000L, ready.lonMicro)
        assertEquals(45_088_714L, ready.latMicro)
    }

    @Test
    fun backPixel45SouthRoundTrip() {
        val r = host.back(MercprojBackInput(96L, 146L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(-45_000_000L, ready.lonMicro)
        assertEquals(-45_088_714L, ready.latMicro)
    }

    @Test
    fun backPixelNorth85Boundary() {
        val r = host.back(MercprojBackInput(128L, 64L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(0L, ready.lonMicro)
        assertEquals(85_000_000L, ready.latMicro)
    }

    @Test
    fun backPixelSouth85Boundary() {
        val r = host.back(MercprojBackInput(128L, 192L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(0L, ready.lonMicro)
        assertEquals(-85_000_000L, ready.latMicro)
    }

    @Test
    fun backLonEastEdge() {
        val r = host.back(MercprojBackInput(256L, 128L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(180_000_000L, ready.lonMicro)
        assertEquals(0L, ready.latMicro)
    }

    @Test
    fun backLonWestEdge() {
        val r = host.back(MercprojBackInput(0L, 128L, 0, stamp))
        val ready = r as MercprojResult.Ready
        assertEquals(-180_000_000L, ready.lonMicro)
        assertEquals(0L, ready.latMicro)
    }

    @Test
    fun invalidZoomNegativeFails() {
        val r = host.forward(MercprojFwdInput(0L, 0L, -1, stamp))
        assertTrue(r is MercprojResult.Failed)
        assertEquals(1, (r as MercprojResult.Failed).code)
    }

    @Test
    fun invalidZoomOver20Fails() {
        val r = host.forward(MercprojFwdInput(0L, 0L, 21, stamp))
        assertTrue(r is MercprojResult.Failed)
        assertEquals(1, (r as MercprojResult.Failed).code)
    }

    @Test
    fun invalidLonOutOfRangeFails() {
        val r = host.forward(MercprojFwdInput(180_000_001L, 0L, 0, stamp))
        assertTrue(r is MercprojResult.Failed)
        assertEquals(2, (r as MercprojResult.Failed).code)
    }

    @Test
    fun invalidLatOutOfRangeFails() {
        val r = host.forward(MercprojFwdInput(0L, 85_000_001L, 0, stamp))
        assertTrue(r is MercprojResult.Failed)
        assertEquals(3, (r as MercprojResult.Failed).code)
    }

    @Test
    fun backNegativePixelFails() {
        val r = host.back(MercprojBackInput(-1L, 128L, 0, stamp))
        assertTrue(r is MercprojResult.Failed)
        assertEquals(4, (r as MercprojResult.Failed).code)
    }

    @Test
    fun backOutOfCanvasFails() {
        val r = host.back(MercprojBackInput(257L, 128L, 0, stamp))
        assertTrue(r is MercprojResult.Failed)
        assertEquals(4, (r as MercprojResult.Failed).code)
    }

    @Test
    fun nowMsEchoedBackThroughResult() {
        val r = host.forward(MercprojFwdInput(0L, 0L, 0, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as MercprojResult.Ready).nowMs)
    }

    @Test
    fun reasonOfAndSuggestionOfPickStateKeys() {
        val ready = host.forward(MercprojFwdInput(0L, 0L, 0, stamp))
        val failed = host.forward(MercprojFwdInput(0L, 85_000_001L, 0, stamp))
        assertEquals("merc.proj.ok_title", host.reasonOf(ready))
        assertEquals("merc.proj.lat_out_of_range", host.reasonOf(failed))
        assertEquals("merc.proj.sug_none", host.suggestionOf(ready))
        assertEquals("merc.proj.sug_check_lat", host.suggestionOf(failed))
    }

    @Test
    fun statsOfMapsReadyAndFailed() {
        val ready = host.forward(MercprojFwdInput(0L, 0L, 0, stamp))
        val failed = host.forward(MercprojFwdInput(0L, 85_000_001L, 0, stamp))
        assertEquals(1, MercprojStats.of(ready).readyCount)
        assertEquals(1, MercprojStats.of(failed).failedCount)
        assertEquals("Ready", MercprojStats.stateOf(ready))
        assertEquals("Failed", MercprojStats.stateOf(failed))
    }
}
