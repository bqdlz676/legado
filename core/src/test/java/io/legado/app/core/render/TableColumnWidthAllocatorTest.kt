package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TableColumnWidthAllocator] 表格列宽分配单测（纯 JVM，只用 org.junit，不引 Android /
 * androidx / ui 类型）。
 *
 * 覆盖：等字符数比例落位、不等字符数 2:1 比例分配、单列占满、三列比例与字符数一致、比例份额
 * 跌破下限回退等分、等分各列宽相等、最小宽总和超总宽落 Insufficient 并回报差额、总宽为零 /
 * 为负拒绝、列数为零拒绝、列数超上限拒绝、字符数为负拒绝、字符数为零拒绝、比例 / 等分两档
 * 总占用等于可用宽、落位宽不低于最小下限、残差在容差内、幂等、列序固定、事件收尾、阈值常量、
 * 回退事件记录、口径标记。单测只写不跑，留 B 段云端 CI 执行。
 */
class TableColumnWidthAllocatorTest {

    /** 构造一列输入模型；字符数按整数计。 */
    private fun col(chars: Int): TableColumnWidthInput = TableColumnWidthInput(chars)

    /** 取已分配分支；类型不符即失败，等价类型断言。 */
    private fun allocated(state: TableColumnWidthState): TableColumnWidthState.Allocated =
        state as TableColumnWidthState.Allocated

    /** 取最小宽超总宽分支；类型不符即失败。 */
    private fun insufficient(state: TableColumnWidthState): TableColumnWidthState.InsufficientMinimumWidth =
        state as TableColumnWidthState.InsufficientMinimumWidth

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: TableColumnWidthState): TableColumnWidthState.Rejected =
        state as TableColumnWidthState.Rejected

    /** 按下标取分配结果。 */
    private fun allocOf(state: TableColumnWidthState.Allocated, index: Int): TableColumnWidthAllocation =
        state.allocations.first { it.columnIndex == index }

    @Test
    fun `两列等字符数按比例各落一半`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(4), col(4)), 10f)
        val allocated = allocated(state)
        assertEquals(2, allocated.allocations.size)
        assertEquals(5f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(5f, allocOf(allocated, 1).allocatedCells, 1e-6f)
        assertEquals(TableColumnWidthMode.PROPORTIONAL, allocated.mode)
    }

    @Test
    fun `两列不等字符数按二比一比例分配`() {
        // 字符数 2:1，总宽 9；份额应为 6 与 3。
        val state = TableColumnWidthAllocator.plan(listOf(col(2), col(1)), 9f)
        val allocated = allocated(state)
        assertEquals(6f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(3f, allocOf(allocated, 1).allocatedCells, 1e-6f)
        assertTrue(allocOf(allocated, 0).allocatedCells > allocOf(allocated, 1).allocatedCells)
    }

    @Test
    fun `单列占满可用总宽`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(8)), 8f)
        val allocated = allocated(state)
        assertEquals(1, allocated.allocations.size)
        assertEquals(8f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(8f, allocated.totalOccupiedCells, 1e-6f)
    }

    @Test
    fun `三列比例份额与字符数比例一致`() {
        // 字符数 1:2:3，总宽 12；份额应为 2、4、6。
        val state = TableColumnWidthAllocator.plan(listOf(col(1), col(2), col(3)), 12f)
        val allocated = allocated(state)
        assertEquals(2f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(4f, allocOf(allocated, 1).allocatedCells, 1e-6f)
        assertEquals(6f, allocOf(allocated, 2).allocatedCells, 1e-6f)
    }

    @Test
    fun `比例份额跌破最小列宽下限回退等分`() {
        // 字符数 1:100，总宽 6；首列比例份额约 0.06 格，低于最小宽 2 格，触发等分回退。
        val state = TableColumnWidthAllocator.plan(listOf(col(1), col(100)), 6f)
        val allocated = allocated(state)
        assertEquals(TableColumnWidthMode.EQUAL_SPLIT, allocated.mode)
        assertEquals(3f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(3f, allocOf(allocated, 1).allocatedCells, 1e-6f)
    }

    @Test
    fun `回退等分时各列落位宽相等`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(1), col(100)), 6f)
        val allocated = allocated(state)
        assertEquals(
            allocOf(allocated, 0).allocatedCells,
            allocOf(allocated, 1).allocatedCells,
            1e-6f,
        )
    }

    @Test
    fun `最小宽总和超总宽落 Insufficient 并回报差额`() {
        // 三列最小宽各 2 格共 6 格，可用 4 格；差额 2 格。
        val state = TableColumnWidthAllocator.plan(listOf(col(3), col(3), col(3)), 4f)
        val insufficient = insufficient(state)
        val minTotal = 3 * TableColumnWidthThresholds.MIN_COLUMN_CELLS
        assertEquals(minTotal.toFloat(), insufficient.minimumTotalCells, 1e-6f)
        assertEquals(4f, insufficient.availableCells, 1e-6f)
        assertEquals((minTotal - 4).toFloat(), insufficient.deficitCells, 1e-6f)
        assertTrue(insufficient.deficitCells > 0f)
        assertTrue(insufficient.reason.isNotBlank())
    }

    @Test
    fun `可用总宽为零拒绝`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(4)), 0f)
        val rejected = rejected(state)
        assertEquals(TableColumnWidthRejectReason.WIDTH_NOT_POSITIVE, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `可用总宽为负拒绝并回源实测值`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(4)), -1.5f)
        val rejected = rejected(state)
        assertEquals(TableColumnWidthRejectReason.WIDTH_NOT_POSITIVE, rejected.reasonCode)
        assertTrue(rejected.reason.contains("-1.5"))
    }

    @Test
    fun `列数为零拒绝`() {
        val state = TableColumnWidthAllocator.plan(emptyList(), 10f)
        val rejected = rejected(state)
        assertEquals(TableColumnWidthRejectReason.NO_COLUMNS, rejected.reasonCode)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `列数超上限拒绝`() {
        val columns = List(TableColumnWidthThresholds.MAX_COLUMNS + 1) { col(3) }
        val state = TableColumnWidthAllocator.plan(columns, 30f)
        val rejected = rejected(state)
        assertEquals(TableColumnWidthRejectReason.COLUMN_LIMIT_EXCEEDED, rejected.reasonCode)
        assertTrue(rejected.reason.contains(TableColumnWidthThresholds.MAX_COLUMNS.toString()))
    }

    @Test
    fun `字符数为负拒绝并回源列序与实测值`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(4), col(-3)), 10f)
        val rejected = rejected(state)
        assertEquals(TableColumnWidthRejectReason.NEGATIVE_CONTENT_LENGTH, rejected.reasonCode)
        assertTrue(rejected.reason.contains("1"))
        assertTrue(rejected.reason.contains("-3"))
    }

    @Test
    fun `字符数为零拒绝`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(0), col(3)), 10f)
        val rejected = rejected(state)
        assertEquals(TableColumnWidthRejectReason.EMPTY_CONTENT_LENGTH, rejected.reasonCode)
        assertTrue(rejected.reason.contains("0"))
    }

    @Test
    fun `比例档总占用宽等于可用总宽`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(2), col(1)), 9f)
        val allocated = allocated(state)
        assertEquals(9f, allocated.totalOccupiedCells, 1e-6f)
        assertEquals(TableColumnWidthMode.PROPORTIONAL, allocated.mode)
    }

    @Test
    fun `等分档总占用宽等于可用总宽`() {
        val state = TableColumnWidthAllocator.plan(listOf(col(1), col(100)), 6f)
        val allocated = allocated(state)
        assertEquals(6f, allocated.totalOccupiedCells, 1e-6f)
    }

    @Test
    fun `合法分配各列落位宽不低于最小列宽`() {
        val widths = listOf(1, 2, 3, 5, 8)
        val budgets = listOf(6f, 8f, 10f)
        var checked = 0
        budgets.forEach { budget ->
            widths.forEach { first ->
                widths.forEach { second ->
                    val state = TableColumnWidthAllocator.plan(listOf(col(first), col(second)), budget)
                    if (state is TableColumnWidthState.Rejected ||
                        state is TableColumnWidthState.InsufficientMinimumWidth
                    ) {
                        return@forEach
                    }
                    val allocated = allocated(state)
                    val min = TableColumnWidthThresholds.MIN_COLUMN_CELLS.toFloat()
                    allocated.allocations.forEach { allocation ->
                        assertTrue(allocation.allocatedCells >= min - 1e-6f)
                        assertTrue(allocation.allocatedCells <= budget + 1e-6f)
                    }
                    checked++
                }
            }
        }
        assertTrue(checked > 0)
    }

    @Test
    fun `分配残差绝对值在浮点容差内`() {
        val inputs = listOf(
            listOf(col(4), col(4)),
            listOf(col(2), col(1)),
            listOf(col(1), col(2), col(3)),
            listOf(col(1), col(100)),
        )
        inputs.forEach { input ->
            val allocated = allocated(TableColumnWidthAllocator.plan(input, 10f))
            assertTrue(kotlin.math.abs(allocated.residualCells) <=
                TableColumnWidthThresholds.RESIDUAL_EPSILON + 1e-6f)
            assertEquals(10f, allocated.totalOccupiedCells, 1e-6f)
        }
    }

    @Test
    fun `同输入重复分配状态与事件逐项相等幂等`() {
        val input = listOf(col(5), col(3), col(3))
        val first = TableColumnWidthAllocator.planWithEvents(input, 10f)
        val second = TableColumnWidthAllocator.planWithEvents(input, 10f)
        assertEquals(first.state, second.state)
        assertEquals(first.events.size, second.events.size)
        first.events.zip(second.events).forEach { (a, b) -> assertEquals(a, b) }
    }

    @Test
    fun `分配列序固定为输入列序不依赖哈希序`() {
        val input = listOf(col(7), col(2), col(4))
        val outcome = TableColumnWidthAllocator.planWithEvents(input, 13f)
        val allocated = allocated(outcome.state)
        assertEquals(listOf(0, 1, 2), allocated.allocations.map { it.columnIndex })
        val again = allocated(TableColumnWidthAllocator.plan(input, 13f))
        assertEquals(
            allocated.allocations.map { it.allocatedCells },
            again.allocations.map { it.allocatedCells },
        )
    }

    @Test
    fun `事件序列以落定事件收尾且携带同一状态`() {
        val outcome = TableColumnWidthAllocator.planWithEvents(listOf(col(4), col(4)), 10f)
        assertTrue(outcome.events.isNotEmpty())
        val last = outcome.events.last()
        assertTrue(last is TableColumnWidthEvent.DecisionRecorded)
        assertEquals(outcome.state, (last as TableColumnWidthEvent.DecisionRecorded).state)
    }

    @Test
    fun `回退等分被记录为独立事件`() {
        val outcome = TableColumnWidthAllocator.planWithEvents(listOf(col(1), col(100)), 6f)
        val fallbacks = outcome.events.filterIsInstance<TableColumnWidthEvent.EqualSplitFallback>()
        assertEquals(1, fallbacks.size)
        assertTrue(fallbacks.first().reason.isNotBlank())
    }

    @Test
    fun `阈值常量集中在阈值件`() {
        assertEquals(2, TableColumnWidthThresholds.MIN_COLUMN_CELLS)
        assertEquals(20, TableColumnWidthThresholds.MAX_COLUMNS)
        assertEquals(1e-6f, TableColumnWidthThresholds.RESIDUAL_EPSILON, 1e-12f)
        assertEquals(0.15f, TableColumnWidthThresholds.ANCHORED_SHEET_DISMISS_FRACTION, 1e-12f)
    }
}
