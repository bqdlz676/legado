package io.legado.app.core.text.layout.grid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版心与分栏网格内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑫：天头宽于地脚、负留白钳制、版心四边闭合、双栏宽距闭合、余数回补、
 * 双栏降级、三栏降级、竖排序号零在右、横排序号零在左、对页镜像对称、空版心返回空、
 * 统计与输入一致；附单栏通栏与版心中心点两条边界用例。
 * 夹具页面宽 360、高 600，基准留白 24；几何单位与生产件同系。
 */
class GridLayoutKernelTest {

    @Test
    fun `天头按倍率宽于地脚`() {
        val insets = PageInsets.of(360f, 600f, 24f)

        assertTrue(insets.top > insets.bottom)
        assertEquals(24f * PageInsets.TOP_OVER_BOTTOM_RATIO, insets.top, 0.001f)
        assertEquals(24f, insets.bottom, 0.001f)
    }

    @Test
    fun `负留白钳到零且版心不为负`() {
        val insets = PageInsets.of(360f, 600f, -10f)

        assertEquals(0f, insets.top, 0.001f)
        assertEquals(0f, insets.bottom, 0.001f)
        assertEquals(0f, insets.left, 0.001f)
        assertEquals(0f, insets.right, 0.001f)
        val area = requireNotNull(TextArea.fromInsets(360f, 600f, insets)) { "版心应在场" }
        assertTrue(area.width >= 0f && area.height >= 0f)

        // 超大留白同样钳制；钳后若退化为空版心，返回空而不吐负框。
        val tight = PageInsets.of(360f, 600f, 99999f)
        assertTrue(tight.clamped)
        val tightArea = TextArea.fromInsets(360f, 600f, tight)
        if (tightArea != null) {
            assertTrue(tightArea.width >= 0f && tightArea.height >= 0f)
        }
    }

    @Test
    fun `版心加四边等于页面尺寸`() {
        val insets = PageInsets.of(360f, 600f, 24f)
        val area = requireNotNull(TextArea.fromInsets(360f, 600f, insets)) { "版心应在场" }

        assertEquals(360f, area.width + insets.left + insets.right, 0.001f)
        assertEquals(600f, area.height + insets.top + insets.bottom, 0.001f)
    }

    @Test
    fun `双栏总宽加间距等于版心宽`() {
        val area = TextArea(0f, 0f, 312f, 542f)
        val grid = requireNotNull(ColumnGrid.of(area, ColumnChoice.DOUBLE, requestedGutter = 12f, minGutter = 8f)) { "双栏网格应在场" }

        var widthSum = 0f
        grid.columns.forEach { widthSum += it.width }
        assertEquals(312f, widthSum + grid.gutter, 0.01f)
    }

    @Test
    fun `余数回补后各栏宽之和等于栏位总宽`() {
        val area = TextArea(0f, 0f, 101f, 500f)
        val grid = requireNotNull(ColumnGrid.of(
            area,
            ColumnChoice.TRIPLE,
            requestedGutter = 8f,
            minGutter = 4f,
            remainderSide = RemainderSide.RIGHT,
        )) { "三栏网格应在场" }

        var widthSum = 0f
        grid.columns.forEach { widthSum += it.width }
        val columnTotal = 101f - grid.gutter * 2f
        assertEquals(columnTotal, widthSum, 0.01f)

        val base = columnTotal / 3f
        assertTrue(grid.columns.last().width >= base)
    }

    @Test
    fun `间距过小双栏降到单栏并标降级`() {
        val area = TextArea(0f, 0f, 100f, 500f)
        val grid = requireNotNull(ColumnGrid.of(
            area,
            ColumnChoice.DOUBLE,
            requestedGutter = 10f,
            minGutter = 30f,
            minColumnWidth = 40f,
        )) { "双栏降级网格应在场" }

        assertEquals(1, grid.actualColumnCount)
        assertTrue(grid.downgraded)
        assertEquals(1, grid.columns.size)
    }

    @Test
    fun `间距过小三栏同样降到单栏并标降级`() {
        val area = TextArea(0f, 0f, 100f, 500f)
        val grid = requireNotNull(ColumnGrid.of(
            area,
            ColumnChoice.TRIPLE,
            requestedGutter = 10f,
            minGutter = 30f,
            minColumnWidth = 40f,
        )) { "三栏降级网格应在场" }

        assertEquals(1, grid.actualColumnCount)
        assertTrue(grid.downgraded)
    }

    @Test
    fun `竖排列序号零落在最右沿`() {
        val area = TextArea(0f, 0f, 312f, 542f)
        val grid = requireNotNull(ColumnGrid.of(area, ColumnChoice.DOUBLE, requestedGutter = 12f, minGutter = 8f)) { "竖排网格应在场" }

        val vertical = Gutter.columnsOf(grid, WritingMode.VERTICAL)
        val zero = vertical.first { it.columnIndex == 0 }
        val other = vertical.first { it.columnIndex == 1 }

        assertEquals(zero.x, vertical.maxOf { it.x }, 0.001f)
        assertTrue(zero.x > other.x)
    }

    @Test
    fun `横排列序号零落在最左沿`() {
        val area = TextArea(0f, 0f, 312f, 542f)
        val grid = requireNotNull(ColumnGrid.of(area, ColumnChoice.DOUBLE, requestedGutter = 12f, minGutter = 8f)) { "横排网格应在场" }

        val horizontal = Gutter.columnsOf(grid, WritingMode.HORIZONTAL)
        val zero = horizontal.first { it.columnIndex == 0 }
        val other = horizontal.first { it.columnIndex == 1 }

        assertEquals(zero.x, horizontal.minOf { it.x }, 0.001f)
        assertTrue(zero.x < other.x)
    }

    @Test
    fun `对开页左右翻转后与首页对称`() {
        val pageWidth = 360f
        val rightRect = TextArea(24f, 33.6f, 312f, 542f)

        val mirrored = Gutter.mirrorFor(rightRect, pageWidth, PageLayoutSide.RIGHT)
        val leftRect = TextArea(24f, 33.6f, 312f, 542f)
        assertEquals(leftRect.x, mirrored.x, 0.001f)
        assertEquals(leftRect.width, mirrored.width, 0.001f)

        val back = Gutter.mirrorFor(mirrored, pageWidth, PageLayoutSide.LEFT)
        assertEquals(rightRect.x, back.x, 0.001f)
        assertEquals(rightRect.width, back.width, 0.001f)
        assertEquals(rightRect.y, back.y, 0.001f)
        assertEquals(rightRect.height, back.height, 0.001f)
    }

    @Test
    fun `零宽或负宽版心返回空而不抛`() {
        val insets = PageInsets.of(360f, 600f, 24f)

        assertNull(TextArea.fromInsets(0f, 600f, insets))
        assertNull(TextArea.fromInsets(-10f, 600f, insets))
        assertNull(ColumnGrid.of(null, ColumnChoice.SINGLE, 8f, 4f))

        val area = TextArea(10f, 10f, 20f, 40f)
        assertNull(area.inset(PageInsets.of(200f, 200f, 100f)))
    }

    @Test
    fun `统计快照与输入一致汇总计数吻合`() {
        val insets = PageInsets.of(360f, 600f, 24f)
        val area = requireNotNull(TextArea.fromInsets(360f, 600f, insets)) { "版心应在场" }
        val grid = requireNotNull(ColumnGrid.of(area, ColumnChoice.DOUBLE, requestedGutter = 12f, minGutter = 8f)) { "快照网格应在场" }
        val stats = GridStats.from(360f, 600f, insets, area, grid)

        assertEquals(33.6f, stats.top, 0.001f)
        assertEquals(24f, stats.bottom, 0.001f)
        assertEquals(2, stats.actualColumnCount)
        assertFalse(stats.insetClamped)
        assertFalse(stats.gridDowngraded)
        val expectedRatio = (area.width * area.height) / (360f * 600f)
        assertEquals(expectedRatio, stats.areaRatio, 0.001f)

        val clampedInsets = PageInsets.of(360f, 600f, -5f)
        val clampedArea = TextArea.fromInsets(360f, 600f, clampedInsets)
        val tightArea = TextArea(0f, 0f, 100f, 500f)
        val tightGrid = requireNotNull(ColumnGrid.of(tightArea, ColumnChoice.DOUBLE, 10f, 30f, 40f)) { "紧凑网格应在场" }

        val summary = GridStats.summarize(
            listOf(
                stats,
                GridStats.from(360f, 600f, clampedInsets, clampedArea, null),
                GridStats.from(100f, 500f, insets, tightArea, tightGrid),
            ),
        )

        assertEquals(3, summary.pageCount)
        assertEquals(1, summary.clampedPageCount)
        assertEquals(1, summary.downgradedPageCount)
        assertEquals(listOf(2, 0, 1), summary.columnCountByPage)
    }

    @Test
    fun `单栏网格通栏落位无栏间距`() {
        val area = TextArea(0f, 0f, 312f, 542f)
        val grid = requireNotNull(ColumnGrid.of(area, ColumnChoice.SINGLE, requestedGutter = 12f, minGutter = 8f)) { "单栏网格应在场" }

        assertEquals(1, grid.actualColumnCount)
        assertEquals(0f, grid.columns[0].x, 0.001f)
        assertEquals(312f, grid.columns[0].width, 0.001f)
    }

    @Test
    fun `版心中心点落在几何正中`() {
        val area = TextArea(24f, 33.6f, 312f, 542f)
        val (centerX, centerY) = area.centerOf()

        assertEquals(24f + 156f, centerX, 0.001f)
        assertEquals(33.6f + 271f, centerY, 0.001f)
    }
}
