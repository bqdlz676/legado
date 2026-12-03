package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TableLayoutPlanner] 决策表回归 pin 测试（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [TableLayoutPlannerTest] 已覆盖直排 / 权重压缩 / 横向滚动与四类拒绝；
 * 本件只对既有测试未显式钉住的空单元格清单兜底、自然总宽恰好相等边界、零宽列、负宽列序、
 * 校验通过事件与列内单元格序补回归钉住。沿用既有实现，不新增口径；不引入新语义，只钉既有
 * 行为（W22）。每条断言注释回源到被 pin 的源码行号。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/render/TableLayoutPlanner.kt
 *  - core/src/main/java/io/legado/app/core/render/TableLayoutState.kt
 *  - core/src/main/java/io/legado/app/core/render/TablePageState.kt（跨件只读对照；
 *    该状态机归属 [core.render.TablePageSplitter]，其决策表已由既有 TablePageSplitterTest 覆盖，
 *    本件不重复钉，见报告交接段说明）
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class RenderPinTableLayoutPlannerTest {

    /** 构造一列模型；默认可压缩，内容宽按格计。 */
    private fun col(
        width: Float,
        compressible: Boolean = true,
        cells: List<Float> = emptyList(),
    ): TableColumn = TableColumn(width, compressible, cells)

    /** 取已分配分支；类型不符即失败，等价类型断言。 */
    private fun allocated(state: TableLayoutState): TableLayoutState.Allocated =
        state as TableLayoutState.Allocated

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: TableLayoutState): TableLayoutState.Rejected =
        state as TableLayoutState.Rejected

    /** 按下标取分配结果。 */
    private fun allocOf(state: TableLayoutState.Allocated, index: Int): ColumnAllocation =
        state.allocations.first { it.columnIndex == index }

    @Test
    fun `单元格清单为空按自然宽出兜底换行条目`() {
        // 被 pin：空内容清单兜底 TableLayoutPlanner.kt:170-171；换行估算 TableLayoutPlanner.kt:175-184。
        val state = TableLayoutPlanner.plan(listOf(col(4f)), 4f)
        val allocated = allocated(state)
        assertEquals(1, allocated.wraps.size)
        val wrap = allocated.wraps.first()
        assertEquals(0, wrap.cellIndex)
        assertEquals(4f, wrap.contentCells, 1e-6f)
        assertEquals(1, wrap.lineCount)
    }

    @Test
    fun `自然总宽恰等于可用宽直排不压缩`() {
        // 被 pin：超宽判定容差 TableLayoutPlanner.kt:148-150；直排档 TableLayoutPlanner.kt:151-160。
        val state = TableLayoutPlanner.plan(listOf(col(4f), col(4f)), 8f)
        val allocated = allocated(state)
        assertFalse(allocated.overWidth)
        assertEquals(4f, allocOf(allocated, 0).allocatedCells, 1e-6f)
        assertEquals(4f, allocOf(allocated, 1).allocatedCells, 1e-6f)
        assertEquals(8f, allocated.totalOccupiedCells, 1e-6f)
    }

    @Test
    fun `零内容宽列直排落位换行兜底一行`() {
        // 被 pin：直排自然宽落位 TableLayoutPlanner.kt:153-160；列宽非正兜底行数
        // TableLayoutPlanner.kt:257-258。沿用既有实现，不新增口径。
        val state = TableLayoutPlanner.plan(listOf(col(0f), col(3f)), 5f)
        val allocated = allocated(state)
        val first = allocOf(allocated, 0)
        assertEquals(0f, first.allocatedCells, 1e-6f)
        assertFalse(first.compressed)
        val firstWrap = allocated.wraps.first { it.columnIndex == 0 }
        assertEquals(1, firstWrap.lineCount)
    }

    @Test
    fun `首列内容宽为负拒绝并回源列序与实测值`() {
        // 被 pin：负值逐列定位 TableLayoutPlanner.kt:112-121；原因串回源列序与实测宽 L116。
        val state = TableLayoutPlanner.plan(listOf(col(-1f), col(3f)), 10f)
        val rejected = rejected(state)
        assertEquals(TableLayoutRejectReason.NEGATIVE_CONTENT_WIDTH, rejected.reasonCode)
        assertTrue(rejected.reason.contains("0"))
        assertTrue(rejected.reason.contains("-1"))
    }

    @Test
    fun `合法输入记录校验通过事件`() {
        // 被 pin：校验通过事件 TableLayoutPlanner.kt:122（ValidityChecked(true, null)）。
        val outcome = TableLayoutPlanner.planWithEvents(listOf(col(4f), col(4f)), 10f)
        val checked = outcome.events.filterIsInstance<TableLayoutEvent.ValidityChecked>()
        assertEquals(1, checked.size)
        assertTrue(checked.first().valid)
    }

    @Test
    fun `一列多单元格按列内序回报换行结果`() {
        // 被 pin：单元格遍历与换行事件 TableLayoutPlanner.kt:175-183；换行数向上取整
        // TableLayoutPlanner.kt:257-261。
        val state = TableLayoutPlanner.plan(
            listOf(col(6f, cells = listOf(2f, 12f))),
            6f,
        )
        val allocated = allocated(state)
        assertEquals(2, allocated.wraps.size)
        assertEquals(0, allocated.wraps[0].cellIndex)
        assertEquals(1, allocated.wraps[0].lineCount)
        assertEquals(1, allocated.wraps[1].cellIndex)
        assertEquals(2, allocated.wraps[1].lineCount)
    }

    @Test
    fun `同输入重复规划分配与事件逐项相等幂等`() {
        // 被 pin：纯函数幂等口径 TableLayoutPlanner.kt:21-22；全量入口 TableLayoutPlanner.kt:76-80。
        val input = listOf(col(5f, compressible = false), col(3f), col(3f))
        val first = TableLayoutPlanner.planWithEvents(input, 10f)
        val second = TableLayoutPlanner.planWithEvents(input, 10f)
        assertEquals(first.state, second.state)
        assertEquals(first.events.size, second.events.size)
        first.events.zip(second.events).forEach { (a, b) -> assertEquals(a, b) }
    }
}
