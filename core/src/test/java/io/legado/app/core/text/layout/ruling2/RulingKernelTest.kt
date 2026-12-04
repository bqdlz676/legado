package io.legado.app.core.text.layout.ruling2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 界栏规划内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：切列、右起顺序、余数并入、余数单列、缝宽下限、overTight 回弹、
 * 界行不进天地、字号联动 rescale、未知型 assumed、非法栏宽 invalid、统计计数。
 * 夹具版心宽 280、栏宽 40、版心高 500、天头 40、地脚 40，单位 px。
 */
class RulingKernelTest {

    private val pageWidth = 280
    private val columnWidth = 40
    private val pageHeight = 500
    private val header = 40
    private val footer = 40

    @Test
    fun `切列整除时栏数与栏宽正确`() {
        // 280 / 40 整除，7 列，无余数标记。
        val columns = RulingColumn.split(pageWidth, columnWidth)

        assertEquals(7, columns.size)
        assertTrue(columns.all { it.widthPx == columnWidth })
        assertTrue(columns.none { it.merged || it.residual })
        assertEquals(pageWidth, columns.sumOf { it.widthPx })
    }

    @Test
    fun `竖排右起首列在右侧`() {
        val columns = RulingColumn.split(pageWidth, columnWidth)

        val first = columns.first()
        val last = columns.last()
        assertEquals(0, first.index)
        assertEquals(pageWidth, first.rightX)
        assertEquals(pageWidth - columnWidth, first.leftX)
        assertEquals(0, last.leftX)
        // 序号沿阅读序自右向左递增。
        assertEquals(6, last.index)
    }

    @Test
    fun `余数不足半栏并入末列标 merged`() {
        // 250 / 40：基础 6 列，余数 10，不足半栏 20，并入末列。
        val columns = RulingColumn.split(250, columnWidth)

        assertEquals(6, columns.size)
        val last = columns.last()
        assertTrue(last.merged)
        assertFalse(last.residual)
        assertEquals(50, last.widthPx)
        assertEquals(250, columns.sumOf { it.widthPx })
    }

    @Test
    fun `余数超过半栏单列标 residual`() {
        // 270 / 40：基础 6 列，余数 30，达到半栏 20，单列成末列。
        val columns = RulingColumn.split(270, columnWidth)

        assertEquals(7, columns.size)
        val last = columns.last()
        assertTrue(last.residual)
        assertFalse(last.merged)
        assertEquals(30, last.widthPx)
        assertEquals(270, columns.sumOf { it.widthPx })
    }

    @Test
    fun `缝宽低于下限回弹到下限常量`() {
        val tight = GutterPlan.settle(requestedPx = 1, lineWidthPx = 0)
        val wide = GutterPlan.settle(requestedPx = 99, lineWidthPx = 0)

        assertEquals(GutterPlan.MIN_GUTTER_PX, tight.settledPx)
        assertEquals(GutterPlan.MAX_GUTTER_PX, wide.settledPx)
    }

    @Test
    fun `压线标 overTight 并回弹到安全值`() {
        // 线宽 2：安全值 = max(下限, 线宽 + 1) = 3；申请 1 压线回弹。
        val pressed = GutterPlan.settle(requestedPx = 1, lineWidthPx = 2)
        val roomy = GutterPlan.settle(requestedPx = 5, lineWidthPx = 2)

        assertTrue(pressed.overTight)
        assertEquals(3, pressed.settledPx)
        assertFalse(roomy.overTight)
        assertEquals(5, roomy.settledPx)
    }

    @Test
    fun `界行线不进入天头地脚`() {
        val columns = RulingColumn.split(pageWidth, columnWidth)
        val grid = RulingGrid.of(
            columns = columns,
            pageHeightPx = pageHeight,
            headerPx = header,
            footerPx = footer,
            fontSizePx = 18,
            previousFontSizePx = 18,
        )

        assertEquals(7, grid.lines.size)
        assertTrue(grid.lines.all { it.topY >= header })
        assertTrue(grid.lines.all { it.bottomY <= pageHeight - footer })
        assertEquals(header, grid.lines.first().topY)
        assertEquals(pageHeight - footer, grid.lines.first().bottomY)
    }

    @Test
    fun `字号档变化标 rescale`() {
        val columns = RulingColumn.split(pageWidth, columnWidth)
        val changed = RulingGrid.of(
            columns = columns,
            pageHeightPx = pageHeight,
            headerPx = header,
            footerPx = footer,
            fontSizePx = 18,
            previousFontSizePx = 16,
        )
        val same = RulingGrid.of(
            columns = columns,
            pageHeightPx = pageHeight,
            headerPx = header,
            footerPx = footer,
            fontSizePx = 18,
            previousFontSizePx = 18,
        )

        assertTrue(changed.rescale)
        assertFalse(same.rescale)
    }

    @Test
    fun `未知界栏型回落素界标 assumed`() {
        val known = RuleStyle.resolve("wusi_bar")
        val unknown = RuleStyle.resolve("云锦栏")

        assertEquals(RulingKind.WUSI_BAR, known.kind)
        assertFalse(known.assumed)
        assertEquals(RulingKind.PLAIN, unknown.kind)
        assertTrue(unknown.assumed)
    }

    @Test
    fun `非法栏宽判 invalid 返空列表`() {
        assertTrue(RulingColumn.split(pageWidth, 0).isEmpty())
        assertTrue(RulingColumn.split(pageWidth, -4).isEmpty())
        assertTrue(RulingColumn.split(0, columnWidth).isEmpty())
    }

    @Test
    fun `统计计数与输入一致`() {
        val columns = RulingColumn.split(250, columnWidth)
        val gutter = GutterPlan.settle(requestedPx = 1, lineWidthPx = 2)
        val grid = RulingGrid.of(
            columns = columns,
            pageHeightPx = pageHeight,
            headerPx = header,
            footerPx = footer,
            fontSizePx = 18,
            previousFontSizePx = 16,
        )
        val stats = RulingStats.from(columns, grid, gutter)

        assertEquals(6, stats.columnCount)
        assertEquals(6, stats.lineCount)
        assertEquals(1, stats.mergedCount)
        assertEquals(0, stats.residualCount)
        assertEquals(1, stats.overTightCount)
        assertEquals(1, stats.rescaleCount)
        assertEquals(250 / 6, stats.averageColumnWidthPx)
        assertEquals(0, RulingStats.EMPTY.columnCount)
    }
}
