package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TableGridLayout] 表格排版网格纯函数单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：等宽列分配、最大内容宽、超版心按比例压缩、列内换行、行高取最大行数、
 * 表头标记、空单元格补位、纵向合并、横向溢出标记、行列空拒绝、列数不一致拒绝、版心宽 0 拒绝、
 * 字号非正拒绝、行列上限越界拒绝、全空白拒绝、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class TableGridLayoutTest {

    private fun spec(
        rows: List<List<String>>,
        width: Int = 40,
        fontSize: Float = 18f,
        header: Boolean = true,
        maxRows: Int = TableGridLayout.DEFAULT_MAX_ROWS,
        maxColumns: Int = TableGridLayout.DEFAULT_MAX_COLUMNS,
    ): TableGridSpec = TableGridSpec(rows, width, fontSize, header, maxRows, maxColumns)

    @Test
    fun `直排列宽按各列最大内容宽分配`() {
        // 红点：列宽未按各列最长内容分配，或直排被误判压缩 / 溢出，本断言红。
        val result = TableGridLayout.plan(
            spec(rows = listOf(listOf("姓名", "朝代"), listOf("李白", "唐"))),
        )
        assertTrue(result is TableGridResult.Laid)
        val grid = (result as TableGridResult.Laid).grid
        assertEquals(2, (result as TableGridResult.Laid).columns)
        // 内容宽 2 格 + 两侧内边距各 1 格 = 4 格。
        assertEquals(listOf(4, 4), grid.columnWidths)
    }

    @Test
    fun `列宽跟随该列最长单元格`() {
        // 红点：窄内容列被撑宽、宽内容列被压窄，本断言红。
        val result = TableGridLayout.plan(
            spec(rows = listOf(listOf("甲", "一二三四五"), listOf("甲乙", "丙"))),
        )
        assertTrue(result is TableGridResult.Laid)
        val widths = (result as TableGridResult.Laid).grid.columnWidths
        assertEquals(4, widths[0])
        assertEquals(7, widths[1])
        assertTrue(widths[1] > widths[0])
    }

    @Test
    fun `超版心按比例压缩列宽小于自然宽`() {
        // 红点：超版心未压缩仍按自然宽直排，或压缩后宽 ≥ 自然宽，本断言红。
        val result = TableGridLayout.plan(
            spec(
                rows = listOf(
                    listOf("一二三四五六", "七六五四三二", "甲乙丙丁戊己"),
                ),
                width = 10,
            ),
        )
        assertTrue(result is TableGridResult.Wrapped)
        val wrapped = result as TableGridResult.Wrapped
        val grid = wrapped.grid
        assertEquals(listOf(8, 8, 8), grid.naturalColumnWidths)
        assertTrue(grid.columnWidths.all { it < 8 })
        assertTrue(wrapped.reason.isNotBlank())
    }

    @Test
    fun `列内换行长文本折成多行`() {
        // 红点：长文本未折行仍按单行落位，或折行行数少于切块数，本断言红。
        val result = TableGridLayout.plan(
            spec(rows = listOf(listOf("一二三四五六七八", "一二三四五六七八")), width = 10),
        )
        assertTrue(result is TableGridResult.Wrapped)
        val cell = (result as TableGridResult.Wrapped).grid.rows[0].cells[0]
        assertTrue(cell.lines.size >= 2)
        assertEquals(cell.lines.size, cell.lineCount)
    }

    @Test
    fun `行高取本行各列最大行数`() {
        // 红点：行高取成首格行数 / 最小行数，短格长格被压平，本断言红。
        val result = TableGridLayout.plan(
            spec(rows = listOf(listOf("一二三四五六七八", "甲")), width = 12),
        )
        assertTrue(result is TableGridResult.Wrapped)
        val row = (result as TableGridResult.Wrapped).grid.rows[0]
        val tall = row.cells[0].lineCount
        val short = row.cells[1].lineCount
        assertTrue(tall > short)
        assertEquals(tall, row.lineCount)
    }

    @Test
    fun `首行标记为表头行`() {
        // 红点：表头标记丢失，或非首行被误标表头，本断言红。
        val result = TableGridLayout.plan(
            spec(rows = listOf(listOf("姓名", "朝代"), listOf("李白", "唐"))),
        )
        assertTrue(result is TableGridResult.Laid)
        val grid = (result as TableGridResult.Laid).grid
        assertTrue(grid.rows[0].header)
        assertTrue(grid.rows[0].cells.all { it.header })
        assertTrue(!grid.rows[1].header)
        assertTrue(grid.rows[1].cells.none { it.header })
    }

    @Test
    fun `空单元格补位一行不塌陷列位`() {
        // 红点：空格被挤掉行高、列位收缩，或网格列数变少，本断言红。
        val result = TableGridLayout.plan(
            spec(rows = listOf(listOf("姓名", "备注"), listOf("李白", ""))),
        )
        assertTrue(result is TableGridResult.Laid)
        val grid = (result as TableGridResult.Laid).grid
        assertEquals(2, grid.rows[1].cells.size)
        val blank = grid.rows[1].cells[1]
        assertEquals("", blank.text)
        assertTrue(blank.mergedUp)
        assertEquals(0, blank.lineCount)
        assertTrue(grid.rows[1].lineCount >= 1)
    }

    @Test
    fun `上一行留空按纵向合并处理`() {
        // 红点：留空格未并入上一格（mergedUp 丢失），或起点格 rowSpan 未累计续接格，本断言红。
        val result = TableGridLayout.plan(
            spec(
                rows = listOf(
                    listOf("项目", "说明"),
                    listOf("籍贯", "陇右"),
                    listOf("", "碎叶"),
                ),
            ),
        )
        assertTrue(result is TableGridResult.Laid)
        val rows = (result as TableGridResult.Laid).grid.rows
        val continuation = rows[2].cells[0]
        assertTrue(continuation.mergedUp)
        assertEquals(0, continuation.lineCount)
        val origin = rows[1].cells[0]
        assertTrue(!origin.mergedUp)
        assertEquals(2, origin.rowSpan)
    }

    @Test
    fun `连续留空整段并入同一起点格`() {
        // 红点：第二行以下的留空格未沿合并链回溯到起点，起点 rowSpan 少计续接格，本断言红。
        val result = TableGridLayout.plan(
            spec(
                rows = listOf(
                    listOf("项目", "说明"),
                    listOf("籍贯", "陇右"),
                    listOf("", "碎叶"),
                    listOf("", "安西"),
                ),
            ),
        )
        assertTrue(result is TableGridResult.Laid)
        val rows = (result as TableGridResult.Laid).grid.rows
        assertTrue(rows[2].cells[0].mergedUp)
        assertTrue(rows[3].cells[0].mergedUp)
        assertEquals(3, rows[1].cells[0].rowSpan)
        assertEquals(0, rows[3].cells[0].lineCount)
    }

    @Test
    fun `压不下的列横向溢出并挂截断标记`() {
        // 红点：地板宽超版心仍返回 Laid / Wrapped，或溢出列清单 / 截断标记丢失，本断言红。
        val result = TableGridLayout.plan(
            spec(
                rows = listOf(
                    listOf("甲乙丙丁", "乙丙丁戊", "丙丁戊己", "丁戊己庚", "戊己庚辛"),
                ),
                width = 5,
            ),
        )
        assertTrue(result is TableGridResult.Overflowed)
        val overflowed = result as TableGridResult.Overflowed
        assertTrue(overflowed.overflowedColumns.isNotEmpty())
        assertTrue(overflowed.reason.isNotBlank())
        val cells = overflowed.grid.rows[0].cells
        assertTrue(cells.any { it.truncated })
        assertTrue(cells.first { it.truncated }.lines.last().endsWith(TableGridLayout.OVERFLOW_MARKER))
    }

    @Test
    fun `空行列表返回数据不足`() {
        // 红点：空序列被排成空网格或抛异常，本断言红。
        val result = TableGridLayout.plan(spec(rows = emptyList()))
        assertTrue(result is TableGridResult.InsufficientData)
        assertTrue((result as TableGridResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `列数不一致返回数据不足`() {
        // 红点：不齐行被猜缺列补空后排入网格，本断言红。
        val result = TableGridLayout.plan(
            spec(rows = listOf(listOf("a", "b"), listOf("c"))),
        )
        assertTrue(result is TableGridResult.InsufficientData)
        val reason = (result as TableGridResult.InsufficientData).reason
        assertTrue(reason.contains("列数"))
    }

    @Test
    fun `版心宽非正返回数据不足`() {
        // 红点：版心宽 0 / 负值被静默按某默认宽兜底，本断言红。
        val zero = TableGridLayout.plan(spec(rows = listOf(listOf("a", "b")), width = 0))
        assertTrue(zero is TableGridResult.InsufficientData)
        val negative = TableGridLayout.plan(
            spec(rows = listOf(listOf("a", "b")), width = -3),
        )
        assertTrue(negative is TableGridResult.InsufficientData)
        assertTrue((negative as TableGridResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `字号为非正返回数据不足`() {
        // 红点：字号 0 / 负值被猜默认字号兜底，本断言红。
        val zero = TableGridLayout.plan(spec(rows = listOf(listOf("a", "b")), fontSize = 0f))
        assertTrue(zero is TableGridResult.InsufficientData)
        val negative = TableGridLayout.plan(
            spec(rows = listOf(listOf("a", "b")), fontSize = -1f),
        )
        assertTrue(negative is TableGridResult.InsufficientData)
        assertTrue((negative as TableGridResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `全空白表格返回数据不足`() {
        // 红点：全空格被排成占位网格，本断言红。
        val result = TableGridLayout.plan(spec(rows = listOf(listOf("", ""))))
        assertTrue(result is TableGridResult.InsufficientData)
        assertTrue((result as TableGridResult.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `行数超上限返回数据不足`() {
        // 红点：超上限行被静默截断后排入，本断言红。
        val result = TableGridLayout.plan(
            spec(
                rows = listOf(listOf("a", "b"), listOf("c", "d")),
                maxRows = 1,
            ),
        )
        assertTrue(result is TableGridResult.InsufficientData)
        val reason = (result as TableGridResult.InsufficientData).reason
        assertTrue(reason.contains("上限"))
    }

    @Test
    fun `列数超上限返回数据不足`() {
        // 红点：超上限列被静默折列后排入，本断言红。
        val result = TableGridLayout.plan(
            spec(rows = listOf(listOf("a", "b")), maxColumns = 1),
        )
        assertTrue(result is TableGridResult.InsufficientData)
        assertTrue((result as TableGridResult.InsufficientData).reason.contains("列数"))
    }

    @Test
    fun `同一规格两次排版结果确定一致`() {
        // 红点：排版含随机量 / 可变全局态，两次结果不等，本断言红。
        val rows = listOf(
            listOf("姓名", "朝代", "籍贯"),
            listOf("李白", "唐", "陇右"),
            listOf("杜甫", "唐", "巩县"),
        )
        val first = TableGridLayout.plan(spec(rows = rows, width = 14))
        val second = TableGridLayout.plan(spec(rows = rows, width = 14))
        assertEquals(first, second)
    }
}
