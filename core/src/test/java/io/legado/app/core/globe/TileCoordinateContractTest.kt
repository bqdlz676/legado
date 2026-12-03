package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瓦片坐标契约单测：经纬度 ↔ 瓦片 ↔ 画布像素四向互转、八邻接枚举、经度回绕、
 * 负 / 超上限层级、除零边长、极区退化、非有限坐标、缺瓦片、拼缝容差内 / 外。
 */
class TileCoordinateContractTest {

    private fun <T> resolved(result: TileContractResult<T>): T {
        val r = result as? TileContractResult.Resolved<T>
        assertNotNull("应 Resolved，实得 $result", r)
        return r!!.value
    }

    private fun entryOf(
        entries: List<GlobeNeighborEntry>,
        dir: GlobeNeighborDir,
    ): GlobeNeighborEntry = entries.first { neighborDir(it) == dir }

    private fun neighborDir(entry: GlobeNeighborEntry): GlobeNeighborDir = when (entry) {
        is GlobeNeighborEntry.Present -> entry.dir
        is GlobeNeighborEntry.Absent -> entry.dir
    }

    // ─────────────────────────── 四向互转 ───────────────────────────

    @Test
    fun `geo to tile resolves equirectangular cell`() {
        // z=2 整球 4×4：赤道 0° 经线落在第 2 列第 2 行。
        val result = GlobeTileContract.tileAt(lat = 0.0, lng = 0.0, z = 2)
        val tile = resolved(result)
        assertEquals(2, tile.z)
        assertEquals(2, tile.x)
        assertEquals(2, tile.y)
    }

    @Test
    fun `tile to bounds matches geographic extent`() {
        // z=2：每格 90° 经向、45° 纬向；(x=2,y=2) 覆盖 [0,90] 经、[-45,0] 纬。
        val bounds = resolved(GlobeTileContract.tileBounds(GlobeTileCoord(2, 2, 2)))
        assertEquals(0.0, bounds.west.toDouble(), 1e-9)
        assertEquals(90.0, bounds.east.toDouble(), 1e-9)
        assertEquals(0.0, bounds.north.toDouble(), 1e-9)
        assertEquals(-45.0, bounds.south.toDouble(), 1e-9)
    }

    @Test
    fun `geo to pixel maps to global canvas pixel`() {
        // z=1 画布 2×256=512px；赤道 0° 经线落在画布正中心 (256, 256)。
        val pixel = resolved(GlobeTileContract.geoToPixel(lat = 0.0, lng = 0.0, z = 1, tilePx = 256))
        assertEquals(256.0, pixel.px.toDouble(), 1e-9)
        assertEquals(256.0, pixel.py.toDouble(), 1e-9)
        assertEquals(1, pixel.z)
        assertEquals(256, pixel.tilePx)
    }

    @Test
    fun `pixel to geo round trips back to coordinate`() {
        val geo = resolved(GlobeTileContract.pixelToGeo(px = 256.0, py = 256.0, z = 1, tilePx = 256))
        assertEquals(0.0, geo.first.toDouble(), 1e-9)
        assertEquals(0.0, geo.second.toDouble(), 1e-9)
    }

    @Test
    fun `pixel to tile round trips to same cell`() {
        // z=2 画布 1024px；(300,300) 落在第 1 列第 1 行瓦片内。
        val tile = resolved(GlobeTileContract.pixelToTile(px = 300.0, py = 300.0, z = 2, tilePx = 256))
        assertEquals(2, tile.z)
        assertEquals(1, tile.x)
        assertEquals(1, tile.y)
    }

    // ─────────────────────────── 邻接与回绕 ───────────────────────────

    @Test
    fun `neighbors enumerate eight directions with date line wrap`() {
        // z=1 起点 (0,0)：北 / 东北 / 西北行向越界 Absent；西向跨日界线回绕到列 1。
        val entries = resolved(GlobeTileContract.neighbors(GlobeTileCoord(1, 0, 0)))
        assertEquals(8, entries.size)

        val east = entryOf(entries, GlobeNeighborDir.E) as? GlobeNeighborEntry.Present
        assertNotNull("东向邻接应 Present，实得 ${entryOf(entries, GlobeNeighborDir.E)}", east)
        assertEquals(GlobeTileCoord(1, 1, 0), east!!.coord)

        val west = entryOf(entries, GlobeNeighborDir.W) as? GlobeNeighborEntry.Present
        assertNotNull("西向回绕邻接应 Present，实得 ${entryOf(entries, GlobeNeighborDir.W)}", west)
        assertEquals(GlobeTileCoord(1, 1, 0), west!!.coord)

        val south = entryOf(entries, GlobeNeighborDir.S) as? GlobeNeighborEntry.Present
        assertNotNull("南向邻接应 Present，实得 ${entryOf(entries, GlobeNeighborDir.S)}", south)
        assertEquals(GlobeTileCoord(1, 0, 1), south!!.coord)

        val north = entryOf(entries, GlobeNeighborDir.N) as? GlobeNeighborEntry.Absent
        assertNotNull("北向行向越界应 Absent，实得 ${entryOf(entries, GlobeNeighborDir.N)}", north)
        assertEquals(-1, north!!.coord.y)
        assertTrue(north.reason.isNotEmpty())
    }

    @Test
    fun `longitude wraps across date line into east edge column`() {
        // z=1：180° 经线 rawX=2 越出列界，取模回绕到列 0；179.9° 仍在列 1。
        val edge = resolved(GlobeTileContract.tileAt(lat = 0.0, lng = 180.0, z = 1))
        assertEquals(0, edge.x)
        val near = resolved(GlobeTileContract.tileAt(lat = 0.0, lng = 179.9, z = 1))
        assertEquals(1, near.x)
    }

    // ─────────────────────────── 层级 / 边长边界 ───────────────────────────

    @Test
    fun `negative zoom returns out of range`() {
        val result = GlobeTileContract.tileAt(lat = 0.0, lng = 0.0, z = -1)
        val oor = result as? TileContractResult.OutOfRange
        assertNotNull("负层级应 OutOfRange，实得 $result", oor)
        assertEquals("zoom", oor!!.dimension)
        assertEquals(-1.0, oor.requested, 0.0)
    }

    @Test
    fun `zoom above maximum returns out of range`() {
        val result = GlobeTileContract.tileCount(GlobeTileContract.MAX_ZOOM + 1)
        val oor = result as? TileContractResult.OutOfRange
        assertNotNull("超上限层级应 OutOfRange，实得 $result", oor)
        assertEquals("zoom", oor!!.dimension)
        assertEquals((GlobeTileContract.MAX_ZOOM + 1).toDouble(), oor.requested, 0.0)
    }

    @Test
    fun `zero tile pixel size returns out of range division guard`() {
        // tilePx=0 会让画布宽高除零，必须显式 OutOfRange，不静默换默认边长。
        val result = GlobeTileContract.geoToPixel(lat = 0.0, lng = 0.0, z = 1, tilePx = 0)
        val oor = result as? TileContractResult.OutOfRange
        assertNotNull("零边长应 OutOfRange，实得 $result", oor)
        assertEquals("tilePx", oor!!.dimension)
        assertEquals(0.0, oor.requested, 0.0)
    }

    // ─────────────────────────── 极区 / 非有限 / 缺瓦片 ───────────────────────────

    @Test
    fun `polar latitude returns insufficient data`() {
        val result = GlobeTileContract.tileAt(lat = 89.0, lng = 0.0, z = 2)
        val insufficient = result as? TileContractResult.InsufficientData
        assertNotNull("极区应 InsufficientData，实得 $result", insufficient)
        assertTrue(insufficient!!.reason.contains("极区"))
    }

    @Test
    fun `non finite coordinate returns insufficient data`() {
        val result = GlobeTileContract.tileAt(lat = Double.NaN, lng = 0.0, z = 2)
        val insufficient = result as? TileContractResult.InsufficientData
        assertNotNull("非有限坐标应 InsufficientData，实得 $result", insufficient)
        assertTrue(insufficient!!.reason.contains("非有限"))
    }

    @Test
    fun `missing tile lookup returns missing tile snapshot`() {
        val coord = GlobeTileCoord(2, 1, 1)
        val present = setOf(GlobeTileCoord(2, 0, 0))
        val result = GlobeTileContract.lookup(coord, present)
        val missing = result as? TileContractResult.MissingTile
        assertNotNull("未收录瓦片应 MissingTile，实得 $result", missing)
        assertEquals(coord, missing!!.coord)
    }

    // ─────────────────────────── 拼缝容差 ───────────────────────────

    @Test
    fun `seam check within tolerance matches`() {
        val check = resolved(GlobeTileContract.seamCheck(measuredGapPx = 0.3))
        assertTrue(check.matched)
        assertEquals(0.3, check.gapPx.toDouble(), 1e-9)
        assertEquals(GlobeTileContract.SEAM_TOLERANCE_PX, check.tolerancePx, 1e-9)
    }

    @Test
    fun `seam check outside tolerance fails`() {
        val check = resolved(GlobeTileContract.seamCheck(measuredGapPx = 1.2))
        assertFalse(check.matched)
        assertEquals(1.2, check.gapPx.toDouble(), 1e-9)
    }
}
