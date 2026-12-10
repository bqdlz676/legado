package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TableLayoutPlanner] 表格列宽分配规划单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：两列等宽直排、两列不等宽权重分配、三列含可压缩列、可压缩列压到最小列宽、最小宽之和超
 * 可用宽转横向滚动并回报差额、可用宽为 0 / 为负拒绝、列数为 0 拒绝、列数超上限拒绝、内容宽负
 * 拒绝、单列占满、单元格单行、单元格多行、幂等、压缩档总占用宽等于可用宽、大样本抽样不变量、
 * 确定序、不可压缩列超宽转滚动、事件序列收尾、阈值常量集中。单测只写不跑，留 B 段云端 CI 执行。
 */
class TableLayoutPlannerTest {

    /** 构造一列模型；默认可压缩，内容宽按格计。 */
    private fun col(
        width: Float,
        compressible: Boolean = true,
        cells: List<Float> = emptyList(),
    ): TableColumn = TableColumn(width, compressible, cells)

    /** 取已分配分支；类型不符即失败，等价类型断言。 */
    private fun allocated(state: TableLayoutState): TableLayoutState.Allocated =
        state as TableLayoutState.Allocated

    /** 取横向滚动分支；类型不符即失败。 */
    private fun scroll(state: TableLayoutState): TableLayoutState.NeedsHorizontalScroll =
        state as TableLayoutState.NeedsHorizontalScroll

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: TableLayoutState): TableLayoutState.Rejected =
        state as TableLayoutState.Rejected

    /** 按下标取分配结果。 */
    private fun allocOf(state: TableLayoutState.Allocated, index: Int): ColumnAllocation =
        state.allocations.first { it.columnIndex == index }

    @Test
    fun `两列等宽自然宽直排不压缩`() {
        val state = TableLayoutPlanner.plan(listOf(col(4f), col(4f)), 10f)
        val allocated = allocated(state)
        assertFalse(allocated.overWidth)
        assertEquals(2, allocated.allocations.size)
        assertEquals(4f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(4f, allocOf(allocated, 1).allocatedCells, 1e-6f)
        assertFalse(allocOf(allocated, 0).compressed)
        assertEquals(8f, allocated.totalOccupiedCells, 1e-6f)
    }

    @Test
    fun `两列不等宽超宽按需求权重分配`() {
        // 自然总宽 8 超可用 6；可压缩列基线各 2 格，额外预算 2 格按需求宽 4:0 分给首列。
        val state = TableLayoutPlanner.plan(listOf(col(6f), col(2f)), 6f)
        val allocated = allocated(state)
        assertTrue(allocated.overWidth)
        assertEquals(4f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(2f, allocOf(allocated, 1).allocatedCells, 1e-6f)
        assertTrue(allocOf(allocated, 0).compressed)
        assertFalse(allocOf(allocated, 1).compressed)
    }

    @Test
    fun `三列含不可压缩列先预留自然宽`() {
        // 不可压缩列 5 格先预留；剩余 5 格在两可压缩列间均分（基线各 2 + 额外 0.5）。
        val state = TableLayoutPlanner.plan(
            listOf(col(5f, compressible = false), col(3f), col(3f)),
            10f,
        )
        val allocated = allocated(state)
        assertEquals(5f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertFalse(allocOf(allocated, 0).compressed)
        assertEquals(allocOf(allocated, 1).allocatedCells, allocOf(allocated, 2).allocatedCells, 1e-6f)
        assertEquals(10f, allocated.totalOccupiedCells, 1e-6f)
    }

    @Test
    fun `可压缩列压到最小列宽不再往下压`() {
        val state = TableLayoutPlanner.plan(listOf(col(10f), col(2f)), 4f)
        val allocated = allocated(state)
        val min = TableLayoutThresholds.MIN_COLUMN_CELLS.toFloat()
        allocated.allocations.forEach { allocation ->
            assertTrue(allocation.allocatedCells >= min - 1e-6f)
        }
        assertEquals(min, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertTrue(allocOf(allocated, 0).compressed)
    }

    @Test
    fun `最小列宽之和超可用宽转横向滚动并回报差额`() {
        val state = TableLayoutPlanner.plan(listOf(col(6f), col(6f), col(6f)), 4f)
        val scroll = scroll(state)
        val minTotal = 3 * TableLayoutThresholds.MIN_COLUMN_CELLS
        assertEquals(minTotal.toFloat(), scroll.minimumTotalCells, 1e-6f)
        assertEquals(4f, scroll.availableCells, 1e-6f)
        assertEquals((minTotal - 4).toFloat(), scroll.deficitCells, 1e-6f)
        assertTrue(scroll.deficitCells > 0f)
        assertTrue(scroll.reason.isNotBlank())
    }

    @Test
    fun `可用宽度为零拒绝`() {
        val state = TableLayoutPlanner.plan(listOf(col(4f)), 0f)
        val rejected = rejected(state)
        assertEquals(TableLayoutRejectReason.WIDTH_NOT_POSITIVE, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `可用宽度为负拒绝`() {
        val state = TableLayoutPlanner.plan(listOf(col(4f)), -1.5f)
        val rejected = rejected(state)
        assertEquals(TableLayoutRejectReason.WIDTH_NOT_POSITIVE, rejected.reasonCode)
        assertTrue(rejected.reason.contains("-1.5"))
    }

    @Test
    fun `列数为零拒绝`() {
        val state = TableLayoutPlanner.plan(emptyList(), 10f)
        val rejected = rejected(state)
        assertEquals(TableLayoutRejectReason.NO_COLUMNS, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `列数超上限拒绝`() {
        val columns = List(TableLayoutThresholds.MAX_COLUMNS + 1) { col(3f) }
        val state = TableLayoutPlanner.plan(columns, 30f)
        val rejected = rejected(state)
        assertEquals(TableLayoutRejectReason.COLUMN_LIMIT_EXCEEDED, rejected.reasonCode)
        assertTrue(rejected.reason.contains(TableLayoutThresholds.MAX_COLUMNS.toString()))
    }

    @Test
    fun `内容宽度为负拒绝并回源列序`() {
        val state = TableLayoutPlanner.plan(listOf(col(4f), col(-3f)), 10f)
        val rejected = rejected(state)
        assertEquals(TableLayoutRejectReason.NEGATIVE_CONTENT_WIDTH, rejected.reasonCode)
        assertTrue(rejected.reason.contains("1"))
        assertTrue(rejected.reason.contains("-3"))
    }

    @Test
    fun `单列占满可用宽直排落位`() {
        val state = TableLayoutPlanner.plan(listOf(col(8f)), 8f)
        val allocated = allocated(state)
        assertEquals(1, allocated.allocations.size)
        assertEquals(8f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(8f, allocated.totalOccupiedCells, 1e-6f)
        assertFalse(allocated.overWidth)
    }

    @Test
    fun `单元格内容宽不超列宽换行数为一`() {
        val state = TableLayoutPlanner.plan(listOf(col(4f, cells = listOf(4f))), 4f)
        val allocated = allocated(state)
        assertEquals(1, allocated.wraps.size)
        assertEquals(1, allocated.wraps.first().lineCount)
    }

    @Test
    fun `单元格内容宽超列宽估算多行`() {
        // 单列自然宽 6、可用 3，落位宽 3；内容宽 6 折成 2 行。
        val state = TableLayoutPlanner.plan(listOf(col(6f, cells = listOf(6f))), 3f)
        val allocated = allocated(state)
        assertEquals(1, allocated.wraps.size)
        assertEquals(2, allocated.wraps.first().lineCount)
    }

    @Test
    fun `同输入重复规划状态与事件逐项相等幂等`() {
        val input = listOf(col(5f, compressible = false), col(3f), col(3f))
        val first = TableLayoutPlanner.planWithEvents(input, 10f)
        val second = TableLayoutPlanner.planWithEvents(input, 10f)
        assertEquals(first.state, second.state)
        assertEquals(first.events.size, second.events.size)
        first.events.zip(second.events).forEach { (a, b) -> assertEquals(a, b) }
    }

    @Test
    fun `压缩档总占用宽等于可用宽`() {
        val state = TableLayoutPlanner.plan(listOf(col(6f), col(2f)), 6f)
        val allocated = allocated(state)
        assertTrue(allocated.overWidth)
        assertEquals(6f, allocated.totalOccupiedCells, 1e-6f)
    }

    @Test
    fun `大样本抽样非拒绝结果满足列宽与换行不变量`() {
        val widths = listOf(1f, 2f, 3f, 5f, 8f)
        val budgets = listOf(4f, 6f, 8f, 10f)
        var checked = 0
        budgets.forEach { budget ->
            widths.forEach { first ->
                widths.forEach { second ->
                    val input = listOf(col(first), col(second))
                    val state = TableLayoutPlanner.plan(input, budget)
                    if (state is TableLayoutState.Rejected || state is TableLayoutState.NeedsHorizontalScroll) {
                        return@forEach
                    }
                    val allocated = allocated(state)
                    val min = TableLayoutThresholds.MIN_COLUMN_CELLS.toFloat()
                    allocated.allocations.forEach { allocation ->
                        assertTrue(allocation.allocatedCells >= min - 1e-6f)
                        assertTrue(allocation.allocatedCells <= budget + 1e-6f)
                    }
                    assertTrue(allocated.totalOccupiedCells <= budget + 1e-6f)
                    allocated.wraps.forEach { wrap ->
                        assertTrue(wrap.lineCount >= 1)
                        assertTrue(wrap.columnIndex in 0..1)
                    }
                    checked++
                }
            }
        }
        assertTrue(checked > 0)
    }

    @Test
    fun `分配列序固定为输入列序不依赖哈希序`() {
        val input = listOf(col(7f, compressible = false), col(2f), col(4f))
        val outcome = TableLayoutPlanner.planWithEvents(input, 12f)
        val allocated = allocated(outcome.state)
        assertEquals(listOf(0, 1, 2), allocated.allocations.map { it.columnIndex })
        val again = TableLayoutPlanner.plan(input, 12f)
        assertEquals(allocated.outcomeWidths(), allocated(again).outcomeWidths())
    }

    @Test
    fun `不可压缩列自然宽超可用宽转横向滚动`() {
        val state = TableLayoutPlanner.plan(listOf(col(10f, compressible = false)), 6f)
        val scroll = scroll(state)
        assertEquals(10f, scroll.minimumTotalCells, 1e-6f)
        assertEquals(4f, scroll.deficitCells, 1e-6f)
        assertTrue(scroll.reason.isNotBlank())
    }

    @Test
    fun `事件序列以落定事件收尾且携带同一状态`() {
        val outcome = TableLayoutPlanner.planWithEvents(listOf(col(4f), col(4f)), 10f)
        assertTrue(outcome.events.isNotEmpty())
        val last = outcome.events.last()
        assertTrue(last is TableLayoutEvent.DecisionRecorded)
        assertEquals(outcome.state, (last as TableLayoutEvent.DecisionRecorded).state)
    }

    @Test
    fun `阈值常量集中在阈值件`() {
        assertEquals(2, TableLayoutThresholds.MIN_COLUMN_CELLS)
        assertEquals(20, TableLayoutThresholds.MAX_COLUMNS)
        assertEquals(1e-6f, TableLayoutThresholds.SQUEEZE_EPSILON, 1e-12f)
    }

    /** 取分配宽序列，供确定序对照。 */
    private fun TableLayoutState.Allocated.outcomeWidths(): List<Float> =
        allocations.map { it.allocatedCells }
}
