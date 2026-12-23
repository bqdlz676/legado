package io.legado.app.core.readingmap.hotblur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hotblur 子包单测：三抽头加权扩散、系数归一、边界收缩、脏值归零、越界忽略与非法参数裁决。
 * 纯 JVM；只写不跑，编译留待云端 CI。浮点比较统一用 1e-9 容差：扩散值为加权除法结果，
 * 不能按精确等值断言（容差覆盖浮点除法规整误差）。
 */
class HotBlurTest {

    private companion object {
        /** 浮点等值容差：加权除法的规整误差在 1e-9 量级。 */
        const val EPS: Double = 1e-9
    }

    private fun cellOf(grid: BlurGrid, col: Int, row: Int): BlurCell =
        grid.cells.first { it.col == col && it.row == row }

    @Test
    fun `内格单样本中抽头摊薄`() {
        val grid = BlurSpread.spread(3, 1, listOf(BlurSample(1, 0, 10.0)))
        assertEquals(1, grid.cells.size)
        assertEquals(5.0, cellOf(grid, 1, 0).value, EPS)   // 0.5*10，左右邻格为 0
    }

    @Test
    fun `边界收缩不压暗靠边格`() {
        val grid = BlurSpread.spread(2, 1, listOf(
            BlurSample(0, 0, 10.0),
            BlurSample(1, 0, 10.0),
        ))
        assertEquals(2, grid.cells.size)
        assertEquals(10.0, cellOf(grid, 0, 0).value, EPS)  // 缺左邻，0.75 权重重新归一
        assertEquals(10.0, cellOf(grid, 1, 0).value, EPS)  // 缺右邻，同理
    }

    @Test
    fun `靠边格单侧邻格为零时按剩余权重归一`() {
        val grid = BlurSpread.spread(3, 1, listOf(BlurSample(0, 0, 10.0)))
        assertEquals(1, grid.cells.size)
        assertEquals(20.0 / 3.0, cellOf(grid, 0, 0).value, EPS)  // 5.0 / 0.75
    }

    @Test
    fun `等权三抽头归一到三分之一`() {
        val kernel = BlurKernel(1.0, 1.0, 1.0)
        assertEquals(1.0 / 3.0, kernel.weights[0], EPS)
        assertEquals(1.0 / 3.0, kernel.weights[1], EPS)
        assertEquals(1.0 / 3.0, kernel.weights[2], EPS)
        assertEquals(1.0, kernel.weights.sum(), EPS)
        val grid = BlurSpread.spread(3, 1, listOf(BlurSample(1, 0, 9.0)), kernel)
        assertEquals(3.0, cellOf(grid, 1, 0).value, EPS)
    }

    @Test
    fun `负值与非有限输入按零入扩散`() {
        val grid = BlurSpread.spread(2, 1, listOf(
            BlurSample(0, 0, -5.0),
            BlurSample(1, 0, Double.NaN),
        ))
        assertEquals(2, grid.cells.size)
        assertTrue(grid.cells.all { it.value <= EPS })
    }

    @Test
    fun `越界行列下标忽略不进成品`() {
        val grid = BlurSpread.spread(3, 2, listOf(
            BlurSample(5, 0, 10.0),
            BlurSample(0, -1, 10.0),
        ))
        assertTrue(grid.cells.isEmpty())
    }

    @Test
    fun `同格重复输入取较大值`() {
        val grid = BlurSpread.spread(3, 1, listOf(
            BlurSample(0, 0, 3.0),
            BlurSample(0, 0, 7.0),
        ))
        assertEquals(1, grid.cells.size)
        assertEquals(14.0 / 3.0, cellOf(grid, 0, 0).value, EPS)  // 7*0.5 / 0.75
    }

    @Test
    fun `纵向不扩散跨行互不混叠`() {
        val grid = BlurSpread.spread(1, 2, listOf(
            BlurSample(0, 0, 10.0),
            BlurSample(0, 1, 10.0),
        ))
        assertEquals(2, grid.cells.size)
        assertEquals(10.0, cellOf(grid, 0, 0).value, EPS)
        assertEquals(10.0, cellOf(grid, 0, 1).value, EPS)
    }

    @Test
    fun `空输入成品为空`() {
        val grid = BlurSpread.spread(3, 3, emptyList())
        assertTrue(grid.cells.isEmpty())
    }

    @Test
    fun `负系数核与全零核非法`() {
        assertThrows(IllegalArgumentException::class.java) { BlurKernel(-1.0, 1.0, 1.0) }
        assertThrows(IllegalArgumentException::class.java) { BlurKernel(0.0, 0.0, 0.0) }
    }

    @Test
    fun `网格尺寸非法裁决`() {
        assertThrows(IllegalArgumentException::class.java) {
            BlurSpread.spread(0, 1, listOf(BlurSample(0, 0, 1.0)))
        }
    }
}
