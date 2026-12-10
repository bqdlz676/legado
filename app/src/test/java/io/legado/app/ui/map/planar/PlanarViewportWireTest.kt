package io.legado.app.ui.map.planar

import io.legado.app.core.host.mercscale.MercscaleResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 平面视口接线验收（W905）：驱动链路口径与 `PlaceMapActivity` 视口分支一致——
 * 中心经纬 + 缩放档先 [MercatorTilePipeline.tileAt] 定瓦片，再 [MercatorTilePipeline.scale]
 * 出地面分辨率 / 比例尺档；反算回环与非法输入收口另测。
 *
 * 本件不触 Android / Compose 类型；Activity 侧 JSON 打包属壳层，真机链路待云端 CI。
 */
class PlanarViewportWireTest {

    private val pipeline = MercatorTilePipeline()
    private val stamp = 1733548800000L

    // ─────────────────────────── 视口中心经纬 → 瓦片号 ───────────────────────────

    @Test
    fun viewportCenterResolvesCenterTileAtZoom8() {
        // 点位分支典型输入：长安 34.34N / 108.94E，点实体缩放档 8。
        val result = pipeline.tileAt(34.34, 108.94, 8, stamp)
        assertTrue(result is PipelineTileResult.Ready)
        val tile = (result as PipelineTileResult.Ready).tile
        assertEquals(8, tile.coord.z)
        assertEquals(1 shl 8, tile.tileCount)
        assertTrue(tile.innerPx in 0..255)
        assertTrue(tile.innerPy in 0..255)
    }

    @Test
    fun worldBranchResolvesCenterTileAtZoom5() {
        // 世界历史地名分支预设缩放档 5；原点经纬正算世界像素 (4096, 4096)，恰压瓦片角缝
        // （innerPx/innerPy 双 0），按定位契约落 Degraded 拼缝态，世界像素随态回传。
        val result = pipeline.tileAt(0.0, 0.0, 5, stamp)
        assertTrue(result is PipelineTileResult.Degraded)
        val degraded = result as PipelineTileResult.Degraded
        assertEquals("merc.tile.tile_boundary", degraded.reasonKey)
        assertEquals("merc.tile.sug_align_seam", degraded.suggestionKey)
        assertEquals(4096L, degraded.worldX)
        assertEquals(4096L, degraded.worldY)
    }

    // ─────────────────────────── 缩放变化 → 比例尺 ───────────────────────────

    @Test
    fun scaleGetsFinerAsZoomClimbs() {
        // 同一视口宽 / 同一 dpi：缩放档每升一级，每像素代表地面距离减半。
        val at10 = pipeline.scale(10, 96, 360, stamp)
        val at12 = pipeline.scale(12, 96, 360, stamp)
        val at16 = pipeline.scale(16, 96, 360, stamp)
        assertTrue(at10 is MercscaleResult.Ready)
        assertTrue(at12 is MercscaleResult.Ready)
        assertTrue(at16 is MercscaleResult.Ready)
        val mpp10 = (at10 as MercscaleResult.Ready).metersPerPixel
        val mpp12 = (at12 as MercscaleResult.Ready).metersPerPixel
        val mpp16 = (at16 as MercscaleResult.Ready).metersPerPixel
        assertTrue("z10 每像素米数应大于 z12", mpp10 > mpp12)
        assertTrue("z12 每像素米数应大于 z16", mpp12 > mpp16)
        // 两级缩放的分辨率比应在 4 倍量级（整数取整留 ±1 余量）；z16 已压到个位数米，
        // 取整误差占比变大，12→16 只保单调，不绑倍数。
        assertTrue(mpp10 / mpp12 in 3L..5L)
    }

    @Test
    fun scaleReadyCarriesBarAndSpanDescriptors() {
        val result = pipeline.scale(16, 96, 360, stamp)
        assertTrue(result is MercscaleResult.Ready)
        val ready = result as MercscaleResult.Ready
        assertEquals(2L, ready.metersPerPixel)
        assertEquals(200, ready.barMeters)
        assertEquals(100L, ready.barPx)
        assertEquals(720L, ready.viewSpanMeters)
    }

    // ─────────────────────────── 反算回环与非法输入 ───────────────────────────

    @Test
    fun tileThenBackRoundTripsViewportGeo() {
        val lat = 34.34
        val lng = 108.94
        val forward = pipeline.tileAt(lat, lng, 8, stamp)
        assertTrue(forward is PipelineTileResult.Ready)
        val tile = (forward as PipelineTileResult.Ready).tile

        val back = pipeline.geoAt(tile.worldX, tile.worldY, 8, stamp)
        assertTrue(back is PipelineGeoResult.Ready)
        val ready = back as PipelineGeoResult.Ready
        assertTrue(kotlin.math.abs(ready.lngDeg - lng) < 0.05)
        assertTrue(kotlin.math.abs(ready.latDeg - lat) < 0.05)
    }

    @Test
    fun illegalInputsFallThroughToFailedStage() {
        // 负缩放档：瓦片定位 Failed code 1；dpi 非正：比例尺 Failed code 2。
        val badTile = pipeline.tileAt(0.0, 0.0, -1, stamp)
        assertTrue(badTile is PipelineTileResult.Failed)
        assertEquals(1, (badTile as PipelineTileResult.Failed).code)

        val badScale = pipeline.scale(10, 0, 360, stamp)
        assertTrue(badScale is MercscaleResult.Failed)
        assertEquals(2, (badScale as MercscaleResult.Failed).code)
    }
}
