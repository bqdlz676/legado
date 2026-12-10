package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TablePageSplitter] 表格跨页排布单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：单页装下、两页换页、三页换页、表头重复次数等于页数、恰好装满一页不换、单行超整页
 * 拒绝、表头行数 0 拒绝、页面高 0 / 负拒绝、行高 0 拒绝、行号非正拒绝、行数超上限拒绝、
 * 页数超上限拒绝、幂等、一行一页、表头占高计入、大样本抽样不变量、确定序、表头合计超页高
 * 拒绝、扣表头后新页首行放不下拒绝、事件序列收尾、阈值常量集中、表头行数越界拒绝。
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class TablePageSplitterTest {

    /** 构造一行模型；默认非表头行。 */
    private fun row(index: Int, height: Float, isHeader: Boolean = false): TablePageRow =
        TablePageRow(rowIndex = index, heightCells = height, isHeader = isHeader)

    /** 构造一张表：前段 [headerCount] 行表头（等高 [headerHeight]），后接数据行高序列。 */
    private fun table(
        headerCount: Int,
        dataHeights: List<Float>,
        headerHeight: Float = 2f,
    ): List<TablePageRow> {
        val header = List(headerCount) { row(it, headerHeight, isHeader = true) }
        val data = dataHeights.mapIndexed { k, h -> row(headerCount + k, h) }
        return header + data
    }

    /** 取已分页分支；类型不符即失败，等价类型断言。 */
    private fun paged(state: TablePageState): TablePageState.Paged =
        state as TablePageState.Paged

    /** 取单页分支；类型不符即失败。 */
    private fun single(state: TablePageState): TablePageState.SinglePage =
        state as TablePageState.SinglePage

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: TablePageState): TablePageState.Rejected =
        state as TablePageState.Rejected

    @Test
    fun `单页容下全部行落单页态`() {
        // 表头 2 + 3 数据行各 2 = 8 格，整页可用 10 格，未换页。
        val state = TablePageSplitter.split(table(1, listOf(2f, 2f, 2f)), 10f, 1)
        val page = single(state)
        assertEquals(4, page.rowCount)
        assertEquals(listOf(0, 1, 2, 3), page.rowIndices)
        assertEquals(8f, page.occupiedCells, 1e-6f)
    }

    @Test
    fun `两页装不下换页成分页态`() {
        // 表头 2 + 6 数据行各 2；首页装 4 条数据行（占满 10），余 2 条换次页。
        val state = TablePageSplitter.split(table(1, List(6) { 2f }), 10f, 1)
        val pages = paged(state)
        assertEquals(2, pages.pageCount)
        assertEquals(2, pages.intervals.size)
        val first = pages.intervals[0]
        val second = pages.intervals[1]
        assertEquals(1, first.startRowIndex)
        assertEquals(5, first.endRowExclusive)
        assertFalse(first.headerRepeated)
        assertTrue(second.headerRepeated)
        assertEquals(5, second.startRowIndex)
        assertEquals(7, second.endRowExclusive)
        assertEquals(10f, first.occupiedCells, 1e-6f)
        assertEquals(6f, second.occupiedCells, 1e-6f)
    }

    @Test
    fun `三页连续换页`() {
        // 10 条数据行各 2 格，每页 4 条：4 / 4 / 2 落三页。
        val state = TablePageSplitter.split(table(1, List(10) { 2f }), 10f, 1)
        val pages = paged(state)
        assertEquals(3, pages.pageCount)
        assertEquals(listOf(4, 4, 2), pages.intervals.map { it.endRowExclusive - it.startRowIndex })
    }

    @Test
    fun `表头重复次数等于页数`() {
        val state = TablePageSplitter.split(table(1, List(10) { 2f }), 10f, 1)
        val pages = paged(state)
        assertEquals(pages.pageCount, pages.headerRepeatCount)
        assertEquals(pages.intervals.size, pages.headerRepeatCount)
        assertTrue(pages.intervals.drop(1).all { it.headerRepeated })
    }

    @Test
    fun `恰好装满一页不换页`() {
        // 表头 2 + 4 数据行各 2 = 10 格，与可用高相等，容差内判装下，不落分页态。
        val state = TablePageSplitter.split(table(1, List(4) { 2f }), 10f, 1)
        val page = single(state)
        assertEquals(5, page.rowCount)
        assertEquals(10f, page.occupiedCells, 1e-6f)
    }

    @Test
    fun `单行超整页高拒绝并回报该行`() {
        val state = TablePageSplitter.split(table(1, listOf(12f)), 10f, 1)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.ROW_TALLER_THAN_PAGE, reject.reasonCode)
        assertTrue(reject.reason.contains("行 1"))
        assertTrue(reject.reason.isNotBlank())
    }

    @Test
    fun `表头行数为零拒绝`() {
        val state = TablePageSplitter.split(table(1, listOf(2f)), 10f, headerRowCount = 0)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.NO_HEADER_ROWS, reject.reasonCode)
    }

    @Test
    fun `页面高为零拒绝`() {
        val state = TablePageSplitter.split(table(1, listOf(2f)), 0f, 1)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.PAGE_HEIGHT_NOT_POSITIVE, reject.reasonCode)
    }

    @Test
    fun `页面高为负拒绝`() {
        val state = TablePageSplitter.split(table(1, listOf(2f)), -3f, 1)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.PAGE_HEIGHT_NOT_POSITIVE, reject.reasonCode)
    }

    @Test
    fun `行高为零拒绝`() {
        val state = TablePageSplitter.split(table(1, listOf(0f)), 10f, 1)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.ROW_HEIGHT_NOT_POSITIVE, reject.reasonCode)
    }

    @Test
    fun `行号非正拒绝`() {
        val input = listOf(row(0, 2f, isHeader = true), row(-1, 2f))
        val state = TablePageSplitter.split(input, 10f, 1)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.ROW_INDEX_INVALID, reject.reasonCode)
    }

    @Test
    fun `行数超上限拒绝`() {
        val config = TablePageSplitter.SplitConfig(maxRows = 3)
        // 表头 1 + 数据 3 = 4 行，超上限 3。
        val state = TablePageSplitter.split(table(1, List(3) { 2f }), 10f, 1, config)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.ROW_LIMIT_EXCEEDED, reject.reasonCode)
    }

    @Test
    fun `页数超上限拒绝`() {
        val config = TablePageSplitter.SplitConfig(maxPages = 2)
        // 10 条数据行需三页，第二页装完后换第三页触及页数上限。
        val state = TablePageSplitter.split(table(1, List(10) { 2f }), 10f, 1, config)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.PAGE_LIMIT_EXCEEDED, reject.reasonCode)
    }

    @Test
    fun `重复排布结果逐项相等幂等`() {
        val input = table(1, List(6) { 2f })
        val first = TablePageSplitter.splitWithEvents(input, 10f, 1)
        val second = TablePageSplitter.splitWithEvents(input, 10f, 1)
        assertEquals(first.state, second.state)
        assertEquals(first.events, second.events)
    }

    @Test
    fun `一行一页各页单条数据行`() {
        // 整页可用 7，表头 2，数据行 5：每页只能落一条数据行，三条数据行落三页。
        val state = TablePageSplitter.split(table(1, List(3) { 5f }), 7f, 1)
        val pages = paged(state)
        assertEquals(3, pages.pageCount)
        pages.intervals.forEach { interval ->
            assertEquals(1, interval.endRowExclusive - interval.startRowIndex)
            assertEquals(7f, interval.occupiedCells, 1e-6f)
        }
    }

    @Test
    fun `表头占高计入本页已占高`() {
        val state = TablePageSplitter.split(table(1, List(4) { 2f }), 10f, 1)
        val page = single(state)
        // 表头 2 + 4 数据行各 2；表头占高在已占高内，不含表头则只剩 8 格。
        assertEquals(10f, page.occupiedCells, 1e-6f)
        assertTrue(page.occupiedCells > 8f)
    }

    @Test
    fun `大样本抽样满足占高与行区间不变量`() {
        val heights = listOf(1f, 2f, 3f, 5f)
        val budgets = listOf(5f, 8f, 12f)
        var checked = 0
        budgets.forEach { budget ->
            heights.forEach { h ->
                (1..4).forEach { n ->
                    val input = table(1, List(n) { h }, headerHeight = 2f)
                    val state = TablePageSplitter.split(input, budget, 1)
                    when (state) {
                        is TablePageState.Rejected -> return@forEach
                        is TablePageState.SinglePage -> {
                            assertEquals(input.size, state.rowCount)
                            assertEquals(input.map { it.rowIndex }, state.rowIndices)
                            assertTrue(state.occupiedCells <= budget + 1e-6f)
                        }
                        is TablePageState.Paged -> {
                            assertEquals(state.intervals.size, state.pageCount)
                            assertEquals(state.pageCount, state.headerRepeatCount)
                            state.intervals.forEach { interval ->
                                assertTrue(interval.occupiedCells <= budget + 1e-6f)
                                assertTrue(interval.endRowExclusive >= interval.startRowIndex)
                            }
                            val covered = state.intervals.flatMap {
                                (it.startRowIndex until it.endRowExclusive).toList()
                            }
                            assertEquals((1 until input.size).toList(), covered)
                        }
                    }
                    checked++
                }
            }
        }
        assertTrue(checked > 0)
    }

    @Test
    fun `行序固定为输入行序不依赖哈希序`() {
        val input = table(1, listOf(3f, 1f, 2f, 4f, 2f))
        val outcome = TablePageSplitter.splitWithEvents(input, 10f, 1)
        val again = TablePageSplitter.split(input, 10f, 1)
        when (outcome.state) {
            is TablePageState.SinglePage -> {
                assertEquals(input.map { it.rowIndex }, single(outcome.state).rowIndices)
                assertEquals(outcome.state, again)
            }
            is TablePageState.Paged -> {
                val firstOrder = paged(outcome.state).intervals.flatMap {
                    (it.startRowIndex until it.endRowExclusive).toList()
                }
                assertEquals((1 until input.size).toList(), firstOrder)
                assertEquals(outcome.state, again)
            }
            is TablePageState.Rejected -> error("抽样输入不应被拒绝")
        }
    }

    @Test
    fun `表头合计超整页高拒绝`() {
        // 表头一行 8 格 > 整页可用 7 格；表头整组放不下。
        val input = listOf(row(0, 8f, isHeader = true), row(1, 1f))
        val state = TablePageSplitter.split(input, 7f, 1)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.ROW_TALLER_THAN_PAGE, reject.reasonCode)
        assertTrue(reject.reason.contains("表头"))
    }

    @Test
    fun `扣除表头后新页首行仍放不下拒绝`() {
        // 表头 4 + 数据行 5 = 9 > 整页 8；行本身未超整页高，但扣表头后新页也容不下。
        val state = TablePageSplitter.split(table(1, listOf(5f), headerHeight = 4f), 8f, 1)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.ROW_TALLER_THAN_PAGE, reject.reasonCode)
    }

    @Test
    fun `事件序列以落定事件收尾且携带同一状态`() {
        val outcome = TablePageSplitter.splitWithEvents(table(1, List(6) { 2f }), 10f, 1)
        assertTrue(outcome.events.isNotEmpty())
        val last = outcome.events.last()
        assertTrue(last is TablePageEvent.DecisionRecorded)
        assertEquals(outcome.state, (last as TablePageEvent.DecisionRecorded).state)
    }

    @Test
    fun `阈值常量集中在阈值件`() {
        assertEquals(200, TablePageThresholds.MAX_ROWS)
        assertEquals(12, TablePageThresholds.MAX_PAGES)
        assertEquals(1e-6f, TablePageThresholds.HEIGHT_EPSILON, 1e-12f)
    }

    @Test
    fun `表头行数越界拒绝`() {
        val state = TablePageSplitter.split(table(1, listOf(2f)), 10f, headerRowCount = 5)
        val reject = rejected(state)
        assertEquals(TablePageRejectReason.NO_HEADER_ROWS, reject.reasonCode)
    }
}
