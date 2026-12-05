package io.legado.app.core.a2.sphere2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sphere2 三件（Tile / Neighbor / SphereStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：Web Mercator，纬度硬顶 ±85.0511°，层级 0..22；经度越界
 * 圆周归一标 wrapped；纬度越界钳制标 clamped；层级越界判 invalid 取 0；邻居横向绕回
 * 标 wrapX，纵向出极点行标 pole 返回自身占位。每条用例标注「改坏哪条规则会让它红」。
 */
class Sphere2Test {

    /** 正常：z=0 全幅单瓦片，任意合法经纬度落 0/0。 */
    @Test
    fun zoomZeroIsSingleTile() {
        val tile = TileMapper.tile(116.39, 39.9, 0)
        assertEquals(0, tile.z)
        assertEquals(0, tile.x)
        assertEquals(0, tile.y)
        assertFalse(tile.invalid)
    }

    /** 正常：赤道经度 0° 在 z=1 落 x=1，赤道 y=1。 */
    @Test
    fun equatorZeroLonEastHalf() {
        val tile = TileMapper.tile(0.0, 0.0, 1)
        assertEquals(1, tile.x)
        assertEquals(1, tile.y)
        assertFalse(tile.wrapped)
        assertFalse(tile.clamped)
    }

    /** 越界：经度 190° 归一到 -170° 一侧，标 wrapped。 */
    @Test
    fun lonBeyond180Wraps() {
        val tile = TileMapper.tile(190.0, 0.0, 1)
        assertTrue(tile.wrapped)
        assertEquals(0, tile.x)
    }

    /** 越界：负经度 -200° 归一到 160°，标 wrapped。 */
    @Test
    fun negativeLonWraps() {
        val tile = TileMapper.tile(-200.0, 0.0, 1)
        assertTrue(tile.wrapped)
        assertEquals(1, tile.x)
    }

    /** 越界：纬度 90° 超出墨卡托带，钳到边界标 clamped，瓦片行不越界。 */
    @Test
    fun northLatitudeClamped() {
        val tile = TileMapper.tile(0.0, 90.0, 2)
        assertTrue(tile.clamped)
        assertEquals(0, tile.y)
        assertFalse(tile.invalid)
    }

    /** 越界：纬度 -90° 同样钳制，落到最底行。 */
    @Test
    fun southLatitudeClamped() {
        val tile = TileMapper.tile(0.0, -90.0, 2)
        assertTrue(tile.clamped)
        val n = 1 shl 2
        assertEquals(n - 1, tile.y)
    }

    /** 非法：层级 -1 判 invalid，返回 0/0/0 占位。 */
    @Test
    fun negativeZoomIsInvalid() {
        val tile = TileMapper.tile(0.0, 0.0, -1)
        assertTrue(tile.invalid)
        assertEquals(0, tile.z)
        assertEquals(0, tile.x)
        assertEquals(0, tile.y)
    }

    /** 非法：层级 23 越过硬顶判 invalid。 */
    @Test
    fun zoomAboveMaxIsInvalid() {
        val tile = TileMapper.tile(0.0, 0.0, 23)
        assertTrue(tile.invalid)
    }

    /** 非法：经度或纬度为 NaN 判 invalid，不产生 NaN 瓦片号。 */
    @Test
    fun nanInputIsInvalid() {
        val tile = TileMapper.tile(Double.NaN, 0.0, 3)
        assertTrue(tile.invalid)
    }

    /** 正常：z=1 最西片向东邻居为 x=1，不绕回。 */
    @Test
    fun eastNeighborDoesNotWrap() {
        val entries = NeighborGrid.neighbors(1, 0, 1)
        val east = entries.first { it.direction == NeighborGrid.EAST }
        assertEquals(1, east.x)
        assertFalse(east.wrapX)
        assertFalse(east.pole)
    }

    /** 边界：z=1 最西片向西邻居跨反子午线绕到 x=1，标 wrapX。 */
    @Test
    fun westNeighborWrapsAcrossAntimeridian() {
        val entries = NeighborGrid.neighbors(1, 0, 1)
        val west = entries.first { it.direction == NeighborGrid.WEST }
        assertEquals(1, west.x)
        assertTrue(west.wrapX)
    }

    /** 极点：z=2 最北行 y=0 的北邻居出极点行，标 pole 返回自身占位。 */
    @Test
    fun northRowNeighborIsPolePlaceholder() {
        val entries = NeighborGrid.neighbors(2, 2, 0)
        val north = entries.first { it.direction == NeighborGrid.NORTH }
        assertTrue(north.pole)
        assertEquals(0, north.y)
        val northEast = entries.first { it.direction == NeighborGrid.NORTH_EAST }
        assertTrue(northEast.pole)
    }

    /** 极点：最南行南邻居同样标 pole 占位。 */
    @Test
    fun southRowNeighborIsPolePlaceholder() {
        val entries = NeighborGrid.neighbors(2, 2, 3)
        val south = entries.first { it.direction == NeighborGrid.SOUTH }
        assertTrue(south.pole)
        assertEquals(3, south.y)
    }

    /** 正常：画像累计 clamped / wrapped / invalid，平均面积与经度跨度正确。 */
    @Test
    fun statsAccumulatesMarksAndCoverage() {
        val recorder = SphereStatsRecorder()
        val ok = TileMapper.tile(0.0, 0.0, 2)
        val clamped = TileMapper.tile(0.0, 90.0, 2)
        val bad = TileMapper.tile(0.0, 0.0, -1)
        recorder.recordTile(ok)
        recorder.recordTile(clamped)
        recorder.recordTile(bad)
        recorder.recordNeighbors(NeighborGrid.neighbors(1, 0, 0))
        val stats = recorder.snapshot()
        assertEquals(3, stats.convertCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(0, stats.wrappedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(3, stats.poleCount)
        // 西、西北、西南三个方位均跨反子午线绕回，wrapX 共 3。
        assertEquals(3, stats.wrapXCount)
        assertTrue(stats.avgTileArea > 0.0)
        assertTrue(stats.coverageLonSpan > 0.0)
    }

    /** 边界：空基线计数归零、平均面积与跨度均为 0。 */
    @Test
    fun emptyBaselineIsAllZero() {
        val empty = SphereStats.Empty
        assertEquals(0L, empty.convertCount)
        assertEquals(0.0, empty.avgTileArea, 1e-9)
        assertEquals(0.0, empty.coverageLonSpan, 1e-9)
    }
}
