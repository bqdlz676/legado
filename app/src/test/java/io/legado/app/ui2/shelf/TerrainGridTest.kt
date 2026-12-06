package io.legado.app.ui2.shelf

import io.legado.app.ui2.shelf.terrain.TerrainGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地形网格纯函数单测：确定性、边界夹取、取值区间、采样行口径、relief 全平。
 */
class TerrainGridTest {

    private val grid = TerrainGrid(columns = 8, rows = 10)

    @Test
    fun `same coordinates return identical height`() {
        val first = grid.heightAt(3, 4, 0.5f)
        val second = grid.heightAt(3, 4, 0.5f)
        assertEquals(first, second, 1e-6f)
    }

    @Test
    fun `different coordinates produce more than one height`() {
        val values = buildList {
            repeat(80) { add(grid.heightAt(it % 8, it / 8, 1f)) }
        }
        assertTrue(values.distinct().size > 1)
    }

    @Test
    fun `negative column clamps without throwing`() {
        val h = grid.heightAt(-3, 4, 0.8f)
        assertTrue(h in 0f..1f)
    }

    @Test
    fun `column at columns bound clamps`() {
        val h = grid.heightAt(8, 4, 0.8f)
        assertTrue(h in 0f..1f)
    }

    @Test
    fun `negative row clamps without throwing`() {
        val h = grid.heightAt(3, -2, 0.8f)
        assertTrue(h in 0f..1f)
    }

    @Test
    fun `row at rows bound clamps`() {
        val h = grid.heightAt(3, 10, 0.8f)
        assertTrue(h in 0f..1f)
    }

    @Test
    fun `every sampled height stays in 0 to 1`() {
        repeat(80) {
            val h = grid.heightAt(it % 8, it / 8, 1f)
            assertTrue(h >= 0f && h <= 1f)
        }
    }

    @Test
    fun `sample row length equals columns`() {
        assertEquals(8, grid.sampleRow(4, 0.5f).size)
    }

    @Test
    fun `sample row entries match heightAt per column`() {
        val row = grid.sampleRow(6, 0.7f)
        row.forEachIndexed { col, value ->
            assertEquals(value, grid.heightAt(col, 6, 0.7f), 1e-6f)
        }
    }

    @Test
    fun `zero relief yields perfectly flat row`() {
        grid.sampleRow(4, 0f).forEach { assertEquals(0f, it, 1e-6f) }
    }

    @Test
    fun `full relief still stays within range`() {
        grid.sampleRow(4, 1f).forEach { assertTrue(it in 0f..1f) }
    }

    @Test
    fun `height is nondecreasing in relief`() {
        val low = grid.heightAt(2, 5, 0.25f)
        val high = grid.heightAt(2, 5, 0.75f)
        assertTrue(high >= low)
    }

    @Test
    fun `sample row clamps out of range row and keeps length`() {
        val row = grid.sampleRow(-99, 0.6f)
        assertEquals(8, row.size)
        row.forEach { assertTrue(it in 0f..1f) }
    }

    @Test
    fun `separate instance with same dimensions is deterministic`() {
        val other = TerrainGrid(columns = 8, rows = 10)
        assertEquals(
            grid.heightAt(5, 7, 0.9f),
            other.heightAt(5, 7, 0.9f),
            1e-6f,
        )
    }
}
