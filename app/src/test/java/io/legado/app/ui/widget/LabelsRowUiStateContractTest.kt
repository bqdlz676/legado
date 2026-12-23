package io.legado.app.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 分类标签条纯数据契约守门单测（R67 接线件）。
 *
 * 覆盖口径（纯 JVM，不实例化 Compose）：
 * - 流式换行、Row 方向、起点排布、交叉轴居中；横 / 纵间距常量均为 2dp；
 * - `selected` 与 `labels` 等长时原样保留；不等长时生产实现不抛异常，
 *   回退为与 labels 等长的全 false（按真实行为断言，不猜“应抛异常”）；
 * - 纯宽度模型 `estimateRowCount`：空表 0 行；宽度 ≤0 每行一条；够宽单行；过窄折行。
 *
 * 注：`LabelsFlowRow` 是 @Composable 薄桥，其横 / 纵 `spacedBy` 直接引用本件两个 dp 常量；
 * 组合节点级折行测量需 androidTest 环境，不在本件覆盖。
 */
class LabelsRowUiStateContractTest {

    @Test
    fun `from pins wrap row flexStart center and two dp gaps`() {
        val state = LabelsRowUiState.from(listOf("小说", "文学"))

        assertTrue(state.wrap)
        assertEquals(LabelsRowUiState.Direction.Row, state.direction)
        assertEquals(LabelsRowUiState.Justify.FlexStart, state.justifyContent)
        assertEquals(LabelsRowUiState.Align.Center, state.alignItems)
        assertEquals(2, LabelsRowUiState.TAG_GAP_DP)
        assertEquals(2, LabelsRowUiState.TAG_LINE_GAP_DP)
    }

    @Test
    fun `selected matching length is preserved`() {
        val state = LabelsRowUiState.from(listOf("a", "b"), listOf(true, false))

        assertEquals(listOf(true, false), state.selected)
    }

    @Test
    fun `selected mismatched length resets to all false of labels length`() {
        val state = LabelsRowUiState.from(listOf("a", "b"), listOf(true))

        assertEquals(2, state.selected.size)
        assertTrue(state.selected.all { !it })
    }

    @Test
    fun `estimate row count handles empty unbounded packed and wrapped rows`() {
        assertEquals(0, LabelsRowUiState.estimateRowCount(emptyList(), 100))
        assertEquals(
            3,
            LabelsRowUiState.estimateRowCount(listOf("a", "bb", "ccc"), 0),
        )
        // 单字宽 12dp、左右内距各 3dp：两枚两字 chip 宽 30，间隙 2dp，合计 62dp。
        assertEquals(1, LabelsRowUiState.estimateRowCount(listOf("ab", "cd"), 100))
        assertEquals(2, LabelsRowUiState.estimateRowCount(listOf("ab", "cd"), 40))
    }
}
