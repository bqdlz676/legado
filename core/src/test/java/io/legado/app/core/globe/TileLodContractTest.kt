package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 底图分级与瓦片裁切单测：单瓦 / 多瓦视口、缩放换档、优先级排序、边缘预取一圈、
 * 缺瓦降级父级、全缺占位、缩放越界、视口宽 0、经纬越界、权重和为一 / 非法、
 * 确定性、编号不重复、空表拒入、极区退化。
 */
class TileLodContractTest {

    /** 全表装入 z 级全部瓦片（2^z × 2^z）。 */
    private fun fullTable(z: Int): TileTable {
        val cols = 1 shl z
        val set = HashSet<GlobeTileCoord>()
        for (x in 0 until cols) {
            for (y in 0 until cols) {
                set += GlobeTileCoord(z, x, y)
            }
        }
        return TileTable(set)
    }

    private fun viewport(
        zoom: Int,
        widthPx: Int = 256,
        heightPx: Int = 256,
        lat: Double = 0.0,
        lng: Double = 0.0,
    ) = ViewportSpec(
        centerLat = lat,
        centerLng = lng,
        zoom = zoom,
        widthPx = widthPx,
        heightPx = heightPx,
    )

    private fun tilesOf(result: TileLodResult): List<PlannedTile> = when (result) {
        is TileLodResult.Tiled -> result.tiles
        is TileLodResult.Degraded -> result.tiles
        else -> emptyList()
    }

    private fun insufficient(result: TileLodResult): TileInsufficientReason {
        val r = result as? TileLodResult.InsufficientData
        assertNotNull("应 InsufficientData，实得 $result", r)
        return r!!.reason
    }

    // ─────────────────────────── 主路径 ───────────────────────────

    @Test
    fun `single tile viewport resolves one tiled entry`() {
        // z=0 整球一张瓦片；窄视口只命中根瓦片，无降级。
        val result = TileLodContract.plan(viewport(zoom = 0), fullTable(0))
        assertTrue("应 Tiled，实得 $result", result is TileLodResult.Tiled)
        val tiles = tilesOf(result)
        assertEquals(1, tiles.size)
        assertEquals(0, tiles.first().lod)
        assertFalse(tiles.first().degraded)
        assertEquals(0, tiles.first().priority)
    }

    @Test
    fun `multi tile viewport spreads several tiles`() {
        // z=2 整球 4×4；512×512 视口每轴跨 2 格，可见集 ≥4 张。
        val result = TileLodContract.plan(viewport(zoom = 2, widthPx = 512, heightPx = 512), fullTable(2))
        assertTrue("应 Tiled，实得 $result", result is TileLodResult.Tiled)
        val visible = tilesOf(result).filter { !it.prefetch }
        assertTrue("可见集应 ≥4 张，实得 ${visible.size}", visible.size >= 4)
        assertTrue("可见集应含预取环之外的瓦片", tilesOf(result).any { it.prefetch })
    }

    @Test
    fun `zoom change raises effective lod level`() {
        val low = TileLodContract.plan(viewport(zoom = 1), fullTable(1))
        val high = TileLodContract.plan(viewport(zoom = 3), fullTable(3))
        val lowTiled = low as? TileLodResult.Tiled
        val highTiled = high as? TileLodResult.Tiled
        assertNotNull("低倍应 Tiled", lowTiled)
        assertNotNull("高倍应 Tiled", highTiled)
        assertEquals(1, lowTiled!!.effectiveZoom)
        assertEquals(3, highTiled!!.effectiveZoom)
        assertTrue(highTiled.tiles.all { it.lod == 3 })
        assertTrue(lowTiled.tiles.all { it.lod == 1 })
    }

    @Test
    fun `priority orders center tile before outer tiles`() {
        val result = TileLodContract.plan(viewport(zoom = 2), fullTable(2))
        val tiles = tilesOf(result)
        assertEquals(0, tiles.first().priority)
        // 中心格 (2,2) 必须排首位；其后条目优先级序号严格递增。
        assertEquals(2, tiles.first().coord.x)
        assertEquals(2, tiles.first().coord.y)
        tiles.forEachIndexed { index, tile -> assertEquals(index, tile.priority) }
    }

    @Test
    fun `prefetch ring carries one extra border`() {
        // 单格可见视口：可见 1 张 prefetch=false；预取环一圈 8 张 prefetch=true。
        val result = TileLodContract.plan(viewport(zoom = 2), fullTable(2))
        val tiles = tilesOf(result)
        val visible = tiles.filter { !it.prefetch }
        val ring = tiles.filter { it.prefetch }
        assertEquals(1, visible.size)
        assertEquals(8, ring.size)
        assertTrue(ring.all { it.priority > visible.first().priority })
    }

    // ─────────────────────────── 降级与占位 ───────────────────────────

    @Test
    fun `missing tile degrades to parent level tile`() {
        // z=1 中心格 (1,1) 缺瓦；父级 z=0 根格 (0,0) 就绪 → 降级顶替。
        val parent = GlobeTileCoord(0, 0, 0)
        val table = TileTable(setOf(parent))
        val result = TileLodContract.plan(viewport(zoom = 1), table)
        assertTrue("应 Degraded，实得 $result", result is TileLodResult.Degraded)
        val degraded = result as TileLodResult.Degraded
        assertEquals(1, degraded.missing.size)
        assertEquals(1, degraded.missing.first().z)
        assertEquals(1, degraded.tiles.size)
        assertTrue(degraded.tiles.first().degraded)
        assertEquals(parent, degraded.tiles.first().coord)
        assertEquals(0, degraded.tiles.first().lod)
    }

    @Test
    fun `all missing region falls back to placeholder geometry`() {
        // 表内只有 z=2 的 (0,0)，视口中心在 (2,2)；目标级与父级都不覆盖 → 占位。
        val table = TileTable(setOf(GlobeTileCoord(2, 0, 0)))
        val result = TileLodContract.plan(viewport(zoom = 2), table)
        assertTrue("应 Placeholder，实得 $result", result is TileLodResult.Placeholder)
        val placeholder = (result as TileLodResult.Placeholder).tiles
        assertEquals(1, placeholder.size)
        with(placeholder.first()) {
            assertTrue(west < centerLng && east > centerLng)
            assertTrue(north > centerLat && south < centerLat)
            assertTrue(approxCols >= 1)
        }
    }

    // ─────────────────────────── 边界拒入 ───────────────────────────

    @Test
    fun `zoom below hard range rejects`() {
        val result = TileLodContract.plan(viewport(zoom = -1), fullTable(0))
        assertEquals(TileInsufficientReason.ZOOM_OUT_OF_RANGE, insufficient(result))
    }

    @Test
    fun `zoom above hard range rejects`() {
        val result = TileLodContract.plan(viewport(zoom = 19), fullTable(0))
        assertEquals(TileInsufficientReason.ZOOM_OUT_OF_RANGE, insufficient(result))
    }

    @Test
    fun `viewport width zero rejects`() {
        val result = TileLodContract.plan(viewport(zoom = 1, widthPx = 0), fullTable(1))
        assertEquals(TileInsufficientReason.INVALID_VIEWPORT_SIZE, insufficient(result))
    }

    @Test
    fun `viewport height zero rejects`() {
        val result = TileLodContract.plan(viewport(zoom = 1, heightPx = 0), fullTable(1))
        assertEquals(TileInsufficientReason.INVALID_VIEWPORT_SIZE, insufficient(result))
    }

    @Test
    fun `latitude out of range rejects`() {
        val result = TileLodContract.plan(viewport(zoom = 1, lat = 95.0), fullTable(1))
        assertEquals(TileInsufficientReason.INVALID_COORD, insufficient(result))
    }

    @Test
    fun `longitude out of range rejects`() {
        val result = TileLodContract.plan(viewport(zoom = 1, lng = 190.0), fullTable(1))
        assertEquals(TileInsufficientReason.INVALID_COORD, insufficient(result))
    }

    @Test
    fun `polar latitude rejects as degenerate`() {
        val result = TileLodContract.plan(viewport(zoom = 1, lat = 88.0), fullTable(1))
        assertEquals(TileInsufficientReason.POLAR_DEGENERATE, insufficient(result))
    }

    @Test
    fun `empty tile table rejects before planning`() {
        val result = TileLodContract.plan(viewport(zoom = 1), TileTable(emptySet()))
        assertEquals(TileInsufficientReason.EMPTY_TILE_TABLE, insufficient(result))
    }

    @Test
    fun `blend weights summing to one are accepted`() {
        val blend = BlendWeights(current = 0.3, coarse = 0.7)
        val result = TileLodContract.plan(viewport(zoom = 1), fullTable(1), blend)
        assertTrue("合法权重应进入裁切，实得 $result", result is TileLodResult.Tiled)
        val entry = tilesOf(result).first()
        assertEquals(0.3, entry.blend.current, TileLodContract.WEIGHT_EPS)
        assertEquals(0.7, entry.blend.coarse, TileLodContract.WEIGHT_EPS)
    }

    @Test
    fun `invalid blend weight sum rejects`() {
        val result = TileLodContract.plan(
            viewport(zoom = 1),
            fullTable(1),
            BlendWeights(current = 0.3, coarse = 0.3),
        )
        assertEquals(TileInsufficientReason.INVALID_BLEND_WEIGHT, insufficient(result))
    }

    // ─────────────────────────── 确定性与去重 ───────────────────────────

    @Test
    fun `plan output is deterministic across repeated calls`() {
        val first = TileLodContract.plan(viewport(zoom = 2, widthPx = 512, heightPx = 512), fullTable(2))
        val second = TileLodContract.plan(viewport(zoom = 2, widthPx = 512, heightPx = 512), fullTable(2))
        assertEquals(first, second)
    }

    @Test
    fun `planned tile coords are unique`() {
        // 两个相邻缺瓦子格同退一个父格时，父级条目按坐标去重，不重复入表。
        val missingCenter = GlobeTileCoord(1, 1, 1)
        val table = TileTable(setOf(GlobeTileCoord(0, 0, 0)))
        val result = TileLodContract.plan(viewport(zoom = 1), table)
        val tiles = tilesOf(result)
        val coords = tiles.map { it.coord }
        assertEquals(coords.size, coords.distinct().size)
        assertTrue(missingCenter in (result as TileLodResult.Degraded).missing)
    }
}
