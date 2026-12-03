package io.legado.app.core.text.layout.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨页表格排布内核单测：列宽权重 / 下限 / 超宽换行、折行行高、表头重复、单行不跨页、
 * 超页高独占、合计行同页、空表兜底、统计一致。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class TablePagerKernelTest {

    private fun col(
        name: String,
        weight: Double = 1.0,
        minWidth: Int = 0,
        align: CellAlign = CellAlign.LEFT,
    ) = TableColumn(name, weight, minWidth, align)

    private fun model(
        columns: List<TableColumn>,
        body: List<TableRow>,
        header: List<TableRow> = emptyList(),
        footer: List<TableRow> = emptyList(),
    ) = TableModel(columns, body, header, footer)

    private fun spec(
        availableWidth: Int = 100,
        lineHeight: Int = 20,
        rowGap: Int = 0,
        charWidth: Int = 10,
    ) = TablePageSpec(availableWidth, lineHeight, rowGap, charWidth)

    /** ① 按 weight 分配列宽：2:1 权重、零下限，99 可用宽切成 66:33，x 累计正确。 */
    @Test
    fun `weight ratio splits remaining width`() {
        val widths = ColumnWidths.compute(
            available = 99,
            columns = listOf(col("A", weight = 2.0), col("B", weight = 1.0)),
            cellSamples = listOf(0, 0),
        )
        assertEquals(66, widths.widths[0].width)
        assertEquals(33, widths.widths[1].width)
        assertEquals(0, widths.widths[0].x)
        assertEquals(66, widths.widths[1].x)
    }

    /** ② minWidth 优先：可用宽 40、两列下限各 20，权重差不能把任一列压穿下限。 */
    @Test
    fun `min width floors beat weight`() {
        val widths = ColumnWidths.compute(
            available = 40,
            columns = listOf(col("A", weight = 100.0, minWidth = 20), col("B", weight = 1.0, minWidth = 20)),
            cellSamples = listOf(0, 0),
        )
        assertTrue(widths.widths[0].width >= 20)
        assertTrue(widths.widths[1].width >= 20)
        assertEquals(40, widths.widths.sumOf { it.width })
    }

    /** ③ 超宽标 overflowCols 且不裁字：样本远超内容宽，列名上报；原文整段透传到格内。 */
    @Test
    fun `overflow flagged without text truncation`() {
        val widths = ColumnWidths.compute(
            available = 100,
            columns = listOf(col("长文", minWidth = 20)),
            cellSamples = listOf(200),
        )
        assertTrue(widths.widths[0].overflow)
        assertEquals(listOf("长文"), widths.overflowCols)

        val longText = "一二三四五六七八九十"
        val result = TablePager().paginate(
            model(listOf(col("长文")), listOf(TableRow.rows(longText))),
            pageHeight = 200,
            spec = spec(availableWidth = 100),
        )
        val cell = result.pages.first().rows.first().cells.first()
        assertEquals(longText, cell.text)
        assertTrue(cell.wrapped)
    }

    /** ④ 换行行高增加：单行高 = 一行行高；折两行高 = 两行行高，wrapped 标记置位。 */
    @Test
    fun `wrapped row grows to multi line height`() {
        val short = TableRow.rows("短")
        val long = TableRow.rows("一二三四五六七八九十")
        val result = TablePager().paginate(
            model(listOf(col("A")), listOf(short, long)),
            pageHeight = 200,
            spec = spec(availableWidth = 100, lineHeight = 20),
        )
        val rows = result.pages.flatMap { it.rows }
        assertEquals(20, rows[0].height)
        assertFalse(rows[0].wrapped)
        assertTrue(rows[1].wrapped)
        assertEquals(40, rows[1].height)
    }

    /** ⑤ 表头每页重复：跨两页后，第二页表头带非空，角色仍为 HEADER，格数与首页一致。 */
    @Test
    fun `header repeats on every page`() {
        val header = listOf(TableRow.rows("纪年"))
        val body = List(5) { TableRow.rows("行$it") }
        val result = TablePager().paginate(
            model(listOf(col("A")), body, header = header),
            pageHeight = 50,
            spec = spec(availableWidth = 100, lineHeight = 20),
        )
        assertTrue(result.pageCount >= 2)
        result.pages.forEach { page ->
            assertEquals(1, page.header.size)
            assertEquals(RowRole.HEADER, page.header.first().role)
        }
        assertEquals(header[0].cells.size, result.pages.last().header.first().cellCount)
    }

    /** ⑥ 单行不跨页：每行整行落位，序号连续不缺不重；每页占用高不超页高。 */
    @Test
    fun `single row never split across pages`() {
        val body = List(10) { TableRow.rows("行$it") }
        val result = TablePager().paginate(
            model(listOf(col("A")), body),
            pageHeight = 45,
            spec = spec(availableWidth = 100, lineHeight = 20),
        )
        val ordinals = result.pages.flatMap { it.rows }.map { it.ordinal }
        assertEquals((0..9).toList(), ordinals)
        result.pages.forEach { page ->
            assertTrue(page.occupiedHeight <= 45)
            page.rows.forEach { row -> assertFalse(row.oversize) }
        }
    }

    /** ⑦ 超页高行独占一页并标 oversizeRow：该页只有它一行，页与行双标记置位。 */
    @Test
    fun `oversize row owns its page flagged`() {
        val short = TableRow.rows("短")
        val tall = TableRow.rows("一二三四五六七八九十")
        val result = TablePager().paginate(
            model(listOf(col("A")), listOf(short, tall)),
            pageHeight = 30,
            spec = spec(availableWidth = 100, lineHeight = 20),
        )
        val oversizePage = result.pages.first { it.oversize }
        assertEquals(1, oversizePage.rowCount)
        assertTrue(oversizePage.rows.first().oversize)
        assertEquals(40, oversizePage.rows.first().height)
    }

    /** ⑧ 合计行与末行同页：末条正文行与合计行落在同一页，合计不单独成页。 */
    @Test
    fun `footer stays with last body row`() {
        val body = List(3) { TableRow.rows("行$it") }
        val footer = listOf(TableRow.rows("合计"))
        val result = TablePager().paginate(
            model(listOf(col("A")), body, footer = footer),
            pageHeight = 60,
            spec = spec(availableWidth = 100, lineHeight = 20),
        )
        val lastPage = result.pages.last()
        val roles = lastPage.rows.map { it.role }
        assertTrue(roles.contains(RowRole.BODY))
        assertTrue(roles.contains(RowRole.FOOTER))
        assertEquals(RowRole.BODY, lastPage.rows.first().role)
        assertEquals(2, lastPage.rows.first().ordinal)
        assertEquals(RowRole.FOOTER, lastPage.rows.last().role)
    }

    /** ⑨ 空表不抛：零列零行直出零页，统计全零、超宽列名空。 */
    @Test
    fun `empty table does not throw`() {
        val result = TablePager().paginate(
            model(emptyList(), emptyList()),
            pageHeight = 100,
            spec = spec(),
        )
        assertEquals(0, result.pageCount)
        val stats = result.stats()
        assertEquals(0, stats.pageCount)
        assertEquals(0, stats.oversizeRowCount)
        assertEquals(0, stats.wrappedRowCount)
        assertEquals(0, stats.totalRows)
        assertTrue(stats.overflowCols.isEmpty())
    }

    /** ⑩ 统计与输入一致：页数、超行数、折行数、超宽列名与逐页手数一致。 */
    @Test
    fun `stats match placed result`() {
        val columns = listOf(col("A"), col("长", minWidth = 20))
        val body = listOf(
            TableRow.rows("一", "短"),
            TableRow.rows("二", "一二三四五六七八九十"),
            TableRow.rows("三", "中"),
        )
        val result = TablePager().paginate(
            model(columns, body),
            pageHeight = 200,
            spec = spec(availableWidth = 100, lineHeight = 20),
        )
        val allRows = result.pages.flatMap { it.header + it.rows }
        val expectOversize = allRows.count { it.oversize }
        val expectWrapped = allRows.count { it.wrapped }

        val stats = result.stats()
        assertEquals(result.pages.size, stats.pageCount)
        assertEquals(expectOversize, stats.oversizeRowCount)
        assertEquals(expectWrapped, stats.wrappedRowCount)
        assertEquals(result.columnWidths.overflowCols, stats.overflowCols)
        assertEquals(allRows.size, stats.totalRows)
    }

    /** 补充 ⑪ headerRepeat=false：仅首页带表头，后续页表头带为空。 */
    @Test
    fun `header omitted on later pages when repeat disabled`() {
        val header = listOf(TableRow.rows("纪年"))
        val body = List(5) { TableRow.rows("行$it") }
        val result = TablePager().paginate(
            model(listOf(col("A")), body, header = header),
            pageHeight = 50,
            headerRepeat = false,
            spec = spec(availableWidth = 100, lineHeight = 20),
        )
        assertTrue(result.pageCount >= 2)
        assertTrue(result.pages.first().header.isNotEmpty())
        result.pages.drop(1).forEach { assertTrue(it.header.isEmpty()) }
    }

    /** 补充 ⑫ 权重全 0：剩余宽均分，不除零、不塌列。 */
    @Test
    fun `zero weights split remainder equally`() {
        val widths = ColumnWidths.compute(
            available = 90,
            columns = listOf(col("A", weight = 0.0), col("B", weight = 0.0)),
            cellSamples = listOf(0, 0),
        )
        assertEquals(45, widths.widths[0].width)
        assertEquals(45, widths.widths[1].width)
    }
}
