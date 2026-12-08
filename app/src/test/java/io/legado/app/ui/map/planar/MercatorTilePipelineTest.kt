package io.legado.app.ui.map.planar

import io.legado.app.core.host.mercscale.MercscaleResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 平面墨卡托瓦片链接缝契约：经纬 → 世界像素 → 瓦片号、像素 → 经纬反算、缩放档 → 比例尺
 * 三段委托逐项断言；覆盖 z0 全表、z18 边界、±85 极点、整数 y 取整误差与反算回环。
 * 本测试只驱动 app 侧统一入口 [MercatorTilePipeline]，不重复 core 四包的边界用例。
 */
class MercatorTilePipelineTest {

    private val pipeline = MercatorTilePipeline()
    private val stamp = 1733548800000L

    // ─────────────────────────── z0 全表 ───────────────────────────

    @Test
    fun tileAtZoom0EverySamplePixelFallsInSingleTile() {
        // z0 整球一张瓦片：256×256 画布上逐格采样，Ready 瓦片号恒为 (0, 0)，瓦片总数 1；
        // 压经线 / 缝边界的采样点落 Degraded 属正常拼缝提示，不计失败。
        for (px in 0..256 step 16) {
            val lng = -180.0 + px * 360.0 / 256.0
            val result = pipeline.tileAt(0.0, lng, 0, stamp)
            when (result) {
                is PipelineTileResult.Ready -> {
                    assertEquals(0, result.tile.coord.z)
                    assertEquals(0, result.tile.coord.x)
                    assertEquals(0, result.tile.coord.y)
                    assertEquals(1, result.tile.tileCount)
                }
                is PipelineTileResult.Degraded -> Unit
                else -> error("z0 采样 lng=$lng 应定位成功或落拼缝，实际 $result")
            }
        }
    }

    @Test
    fun tileAtZoom0CenterPixelInnerOffset() {
        val result = pipeline.tileAt(0.0, 0.0, 0, stamp)
        assertTrue(result is PipelineTileResult.Ready)
        val tile = (result as PipelineTileResult.Ready).tile
        assertEquals(0, tile.coord.z)
        assertEquals(0, tile.coord.x)
        assertEquals(0, tile.coord.y)
        assertEquals(128, tile.innerPx)
        assertEquals(128, tile.innerPy)
    }

    // ─────────────────────────── z18 边界 ───────────────────────────

    @Test
    fun tileAtZoom18NearEdgeLandsLastTile() {
        val result = pipeline.tileAt(0.0, 179.0, 18, stamp)
        assertTrue(result is PipelineTileResult.Ready)
        val tile = (result as PipelineTileResult.Ready).tile
        assertEquals(18, tile.coord.z)
        assertEquals((1 shl 18) - 1, tile.coord.x)
        assertEquals((1 shl 18) - 1, tile.coord.y)
        assertTrue(tile.innerPx in 0..255)
        assertTrue(tile.innerPy in 0..255)
        assertEquals(1 shl 18, tile.tileCount)
    }

    @Test
    fun tileAtZoom18OriginPixelDegradesOnSeam() {
        val result = pipeline.tileAt(0.0, -180.0, 18, stamp)
        assertTrue(result is PipelineTileResult.Degraded)
        val degraded = result as PipelineTileResult.Degraded
        assertEquals("merc.tile.tile_boundary", degraded.reasonKey)
    }

    // ─────────────────────────── 纬度 ±85 极点 ───────────────────────────

    @Test
    fun tileAtLatNorth85DegradedAtPolarEdge() {
        val result = pipeline.tileAt(85.0, 0.0, 0, stamp)
        assertTrue(result is PipelineTileResult.Degraded)
        val degraded = result as PipelineTileResult.Degraded
        assertEquals("merc.proj.high_latitude", degraded.reasonKey)
        assertEquals(128L, degraded.worldX)
        assertEquals(64L, degraded.worldY)
    }

    @Test
    fun tileAtLatSouth85DegradedAtPolarEdge() {
        val result = pipeline.tileAt(-85.0, 0.0, 0, stamp)
        assertTrue(result is PipelineTileResult.Degraded)
        val degraded = result as PipelineTileResult.Degraded
        assertEquals(128L, degraded.worldX)
        assertEquals(192L, degraded.worldY)
    }

    @Test
    fun tileAtLatBeyondNorthPolarFails() {
        val result = pipeline.tileAt(85.000001, 0.0, 0, stamp)
        assertTrue(result is PipelineTileResult.Failed)
        assertEquals(3, (result as PipelineTileResult.Failed).code)
    }

    @Test
    fun tileAtLatBeyondSouthPolarFails() {
        val result = pipeline.tileAt(-85.000001, 0.0, 0, stamp)
        assertTrue(result is PipelineTileResult.Failed)
        assertEquals(3, (result as PipelineTileResult.Failed).code)
    }

    // ─────────────────────────── 整数 y 取整误差 ───────────────────────────

    @Test
    fun innerPixelIsModuloTileEdgeWithoutSecondGridMath() {
        val result = pipeline.tileAt(45.0, 45.0, 3, stamp)
        assertTrue(result is PipelineTileResult.Ready)
        val tile = (result as PipelineTileResult.Ready).tile
        // core 正算 z3 经纬 45°：世界像素 (1280, 880)；瓦片内像素 = px % 256。
        assertEquals(1280, tile.worldX)
        assertEquals(880, tile.worldY)
        assertEquals(0, tile.innerPx)
        assertEquals(112, tile.innerPy)
    }

    @Test
    fun locateInnerPixelMatchesWorldPixelModuloTileSize() {
        val result = pipeline.tileAt(0.0, 90.0, 5, stamp)
        assertTrue(result is PipelineTileResult.Ready)
        val tile = (result as PipelineTileResult.Ready).tile
        assertEquals(tile.worldX.toInt() % 256, tile.innerPx)
        assertEquals(tile.worldY.toInt() % 256, tile.innerPy)
    }

    // ─────────────────────────── 反算回环 ───────────────────────────

    @Test
    fun forwardThenBackRoundTripKeepsLonLat() {
        val lat = 39.9
        val lng = 116.4
        val forward = pipeline.tileAt(lat, lng, 5, stamp)
        assertTrue(forward is PipelineTileResult.Ready)
        val tile = (forward as PipelineTileResult.Ready).tile

        val back = pipeline.geoAt(tile.worldX, tile.worldY, 5, stamp)
        assertTrue(back is PipelineGeoResult.Ready)
        val ready = back as PipelineGeoResult.Ready
        // 整数像素粒度内回环：世界宽 8192px，单像素经度跨度约 0.044°，容差取 0.05°。
        assertTrue(kotlin.math.abs(ready.lngDeg - lng) < 0.05)
        assertTrue(kotlin.math.abs(ready.latDeg - lat) < 0.05)
    }

    @Test
    fun backEquatorPixelReturnsZeroLonLat() {
        val back = pipeline.geoAt(128L, 128L, 0, stamp)
        assertTrue(back is PipelineGeoResult.Ready)
        val ready = back as PipelineGeoResult.Ready
        assertEquals(0L, ready.lonMicro)
        assertEquals(0L, ready.latMicro)
        assertEquals(0.0, ready.lngDeg, 1e-9)
        assertEquals(0.0, ready.latDeg, 1e-9)
    }

    @Test
    fun backEdgePixelsWrapToHorizon() {
        val east = pipeline.geoAt(256L, 128L, 0, stamp) as PipelineGeoResult.Ready
        assertEquals(180_000_000L, east.lonMicro)
        val west = pipeline.geoAt(0L, 128L, 0, stamp) as PipelineGeoResult.Ready
        assertEquals(-180_000_000L, west.lonMicro)
    }

    // ─────────────────────────── 比例尺（mercscale 委托）───────────────────────────

    @Test
    fun scaleReadyDelegatesGroundResolution() {
        val result = pipeline.scale(16, 96, 360, stamp)
        assertTrue(result is MercscaleResult.Ready)
        val ready = result as MercscaleResult.Ready
        assertEquals(2L, ready.metersPerPixel)
        assertEquals(200, ready.barMeters)
        assertEquals(100L, ready.barPx)
        assertEquals(720L, ready.viewSpanMeters)
    }

    @Test
    fun scaleInvalidZoomFails() {
        val result = pipeline.scale(21, 96, 360, stamp)
        assertTrue(result is MercscaleResult.Failed)
        assertEquals(1, (result as MercscaleResult.Failed).code)
    }

    @Test
    fun scaleInvalidDpiFails() {
        val result = pipeline.scale(10, 0, 360, stamp)
        assertTrue(result is MercscaleResult.Failed)
        assertEquals(2, (result as MercscaleResult.Failed).code)
    }

    // ─────────────────────────── 非法输入收口 ───────────────────────────

    @Test
    fun tileAtInvalidZoomNegativeFails() {
        val result = pipeline.tileAt(0.0, 0.0, -1, stamp)
        assertTrue(result is PipelineTileResult.Failed)
        assertEquals(1, (result as PipelineTileResult.Failed).code)
    }

    @Test
    fun geoAtNegativePixelFails() {
        val result = pipeline.geoAt(-1L, 128L, 0, stamp)
        assertTrue(result is PipelineGeoResult.Failed)
        assertEquals(4, (result as PipelineGeoResult.Failed).code)
    }
}
