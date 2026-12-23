package io.legado.app.core.compute.card.watermark.tile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * tile 子包单测：行列取整不越界、旋转档选择、署名区剔除规则、格数快照与占比。
 * 纯 JVM，只用 org.junit，不引 kotlin.test。
 */
class WatermarkTileTest {

    @Test
    fun `lattice covers canvas with rounded rows and last cell stays inside`() {
        // 红点：行列未向上取整铺满，或末格右边 / 底边越出画布，本断言红。
        val lattice = TileLattices.build(300, 400)
        assertEquals(5, lattice.columns)
        assertEquals(7, lattice.rows)
        assertEquals(35, lattice.cells.size)
        assertTrue(lattice.pitchXPx >= TileLattices.MIN_PITCH_PX)
        assertTrue(lattice.pitchYPx >= TileLattices.MIN_PITCH_PX)
        lattice.cells.forEach { cell ->
            assertTrue(cell.x >= 0)
            assertTrue(cell.y >= 0)
            assertTrue(cell.x + cell.width <= 300)
            assertTrue(cell.y + cell.height <= 400)
        }
        val last = lattice.cells.last()
        assertEquals(300, last.x + last.width)
        assertEquals(400, last.y + last.height)
    }

    @Test
    fun `rotate picks nearest fixed bucket by aspect ratio`() {
        // 红点：倾角算反长宽，或挑出三档之外的角度，本断言红。
        assertEquals(45, TileRotates.pick(300, 300).degrees)
        assertEquals(30, TileRotates.pick(600, 300).degrees)
        assertEquals(60, TileRotates.pick(300, 600).degrees)
        assertTrue(TileRotates.BUCKETS.contains(TileRotates.pick(300, 400).degrees))
    }

    @Test
    fun `skip removes cells overlapping signature band`() {
        // 红点：相交格未剔除，或保留格里混进相交格，本断言红。
        val lattice = TileLattices.build(300, 400)
        val sign = RectBox(0, 360, 300, 40)
        val result = TileSkips.filter(lattice.cells, sign)
        assertEquals(35, result.keptCount + result.skippedCount)
        assertTrue(result.skippedCount > 0)
        result.kept.forEach { cell ->
            assertFalse(TileSkips.intersects(RectBox(cell.x, cell.y, cell.width, cell.height), sign))
        }
    }

    @Test
    fun `skip keeps all cells when signature rect is disjoint`() {
        val lattice = TileLattices.build(300, 400)
        val outside = RectBox(-100, -100, 50, 50)
        val result = TileSkips.filter(lattice.cells, outside)
        assertEquals(35, result.keptCount)
        assertEquals(0, result.skippedCount)
    }

    @Test
    fun `tile count snapshot keeps split and guards zero divide`() {
        // 红点：保留 / 剔除拆账不符，空网格除零，或剔除格超过总格，本断言红。
        val count = TileCount.from(35, 8)
        assertEquals(35, count.totalCells)
        assertEquals(27, count.keptCells)
        assertEquals(8, count.skippedCells)
        assertEquals(8f / 35f, count.skippedRatio, 1e-6f)

        assertEquals(0, TileCount.EMPTY.totalCells)
        assertEquals(0f, TileCount.EMPTY.skippedRatio, 1e-6f)

        val coerced = TileCount.from(10, 15)
        assertEquals(10, coerced.skippedCells)
        assertEquals(0, coerced.keptCells)
    }
}
