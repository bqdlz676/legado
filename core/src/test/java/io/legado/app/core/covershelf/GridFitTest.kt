package io.legado.app.core.covershelf

import io.legado.app.core.covershelf.gridfit.GridFitConstants
import io.legado.app.core.covershelf.gridfit.GridFitResult
import io.legado.app.core.covershelf.gridfit.GridFitShelf
import io.legado.app.core.covershelf.gridfit.GridFitSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GridFitSolver] 书架网格拟合单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：可行列数枚举、余数摊平相邻差 ≤1、宽度总和守恒、末行缺槽
 * 不占位、四类非法闸、确定性。每条用例标注「改坏哪条规则会让它红」。
 * 整数口径无浮点；涉及占比比较处若引入浮点，容差 1e-6（本批整数推演未触发）。
 */
class GridFitTest {

    /** 夹具快捷快照；常用值可覆写，其余走 600 宽 / 12 槽距 / 10 格 / 2..6 列。 */
    private fun shelf(
        shelfWidth: Int = 600,
        gutter: Int = 12,
        itemCount: Int = 10,
        minColumns: Int = 2,
        maxColumns: Int = 6,
    ) = GridFitShelf(shelfWidth, gutter, itemCount, minColumns, maxColumns)

    private fun computed(result: GridFitResult) = result as GridFitResult.Computed

    @Test
    fun `preferred three columns win when all candidates are equal width`() {
        // 红点：打分未向偏好列数靠拢，或可行列枚举漏列，列数断言会红。
        val result = GridFitSolver.fit(shelf())
        assertTrue(result is GridFitResult.Computed)
        assertEquals(3, computed(result).layout.columns)
    }

    @Test
    fun `column widths match column count and stay above minimum width`() {
        // 红点：列宽表长错配最小格宽被压破，表长 / 最小宽断言会红。
        val layout = computed(GridFitSolver.fit(shelf())).layout
        assertEquals(layout.columns, layout.columnWidths.size)
        layout.columnWidths.forEach { width ->
            assertTrue(width >= GridFitConstants.MIN_ITEM_WIDTH)
        }
    }

    @Test
    fun `adjacent column width difference never exceeds one after remainder spread`() {
        // 红点：余数摊平失效导致列宽差 ≥2，极差断言会红。
        val layout = computed(GridFitSolver.fit(shelf(shelfWidth = 430, gutter = 10, minColumns = 3, maxColumns = 3))).layout
        val spread = layout.columnWidths.max() - layout.columnWidths.min()
        assertTrue(spread <= 1)
    }

    @Test
    fun `forced three column shelf spreads two remainder pixels to first two columns`() {
        // 红点：余数未按前 r 列各加一分配，列宽序列断言会红。
        val layout = computed(GridFitSolver.fit(shelf(shelfWidth = 430, gutter = 10, minColumns = 3, maxColumns = 3))).layout
        assertEquals(listOf(137, 137, 136), layout.columnWidths)
    }

    @Test
    fun `width sum plus gutters conserves shelf width exactly`() {
        // 红点：摊平后宽度总和不守恒，宽和 + 槽距断言会红。
        val layout = computed(GridFitSolver.fit(shelf())).layout
        val gutterSum = (layout.columns - 1) * 12
        assertEquals(600, layout.columnWidths.sum() + gutterSum)
    }

    @Test
    fun `rows are ceiling of item count divided by columns`() {
        // 红点：行数取整口径错位，行数断言会红。
        val layout = computed(GridFitSolver.fit(shelf(itemCount = 10))).layout
        assertEquals(4, layout.rows)
    }

    @Test
    fun `last row count and spare slots are consistent with columns`() {
        // 红点：末行计数 / 缺槽数算错，末行与缺槽断言会红。
        val layout = computed(GridFitSolver.fit(shelf(itemCount = 10))).layout
        assertEquals(1, layout.lastRowCount)
        assertEquals(2, layout.spareSlots)
        assertEquals(layout.columns, layout.lastRowCount + layout.spareSlots)
    }

    @Test
    fun `last row spare slots never reserve placeholder covers`() {
        // 红点：缺槽被标成预留占位封面，占位标记断言会红。
        val layout = computed(GridFitSolver.fit(shelf(itemCount = 10))).layout
        assertFalse(layout.placeholdersReserved)
    }

    @Test
    fun `non positive shelf width goes to invalid input branch`() {
        // 红点：零宽 / 负宽被静默兜底成零宽排布，分支断言会红。
        val result = GridFitSolver.fit(shelf(shelfWidth = 0))
        assertTrue(result is GridFitResult.InvalidInput)
    }

    @Test
    fun `gutter below minimum goes to invalid input branch`() {
        // 红点：槽距越界被钳成下限静默收窄，分支断言会红。
        val result = GridFitSolver.fit(shelf(gutter = 4))
        assertTrue(result is GridFitResult.InvalidInput)
    }

    @Test
    fun `non positive item count goes to invalid input branch`() {
        // 红点：空架被排出零行网格，分支断言会红。
        val result = GridFitSolver.fit(shelf(itemCount = 0))
        assertTrue(result is GridFitResult.InvalidInput)
    }

    @Test
    fun `reversed column range goes to invalid input branch`() {
        // 红点：列数上下限颠倒被静默交换，分支断言会红。
        val result = GridFitSolver.fit(shelf(minColumns = 5, maxColumns = 3))
        assertTrue(result is GridFitResult.InvalidInput)
    }

    @Test
    fun `shelf too narrow for minimum cell goes to invalid input branch`() {
        // 红点：架宽装不下最小格宽仍压窄出列，分支断言会红。
        val result = GridFitSolver.fit(shelf(shelfWidth = 100, gutter = 8))
        assertTrue(result is GridFitResult.InvalidInput)
    }

    @Test
    fun `same shelf twice yields bitwise identical layout deterministically`() {
        // 红点：推演混入随机 / 时间抖动导致两次结果发散，相等断言会红。
        val input = shelf(itemCount = 7)
        assertEquals(GridFitSolver.fit(input), GridFitSolver.fit(input))
    }

    @Test
    fun `every feasible layout keeps last row count within one to columns`() {
        // 红点：末行计数越出 1..columns 闭区间，区间断言会红。
        listOf(3, 7, 11, 12).forEach { count ->
            val layout = computed(GridFitSolver.fit(shelf(itemCount = count))).layout
            assertTrue(layout.lastRowCount >= 1)
            assertTrue(layout.lastRowCount <= layout.columns)
        }
    }
}
