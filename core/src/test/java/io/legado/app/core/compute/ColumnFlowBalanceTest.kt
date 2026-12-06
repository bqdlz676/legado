package io.legado.app.core.compute

import io.legado.app.core.compute.ColumnFlowResult.Balanced
import io.legado.app.core.compute.ColumnFlowResult.InsufficientData
import io.legado.app.core.compute.ColumnFlowResult.SingleColumn
import io.legado.app.core.compute.ColumnFlowResult.Unbalanced
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ColumnFlowBalance] 多列流式排版列高平衡单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：顺次基线后整块迁移、最高列降 / 最低列抬、残差 = 最高 − 最低、
 * 容差内收敛、迭代上限硬截断、空序列 / 列数 ≤ 0 / 负块高 / 上限 ≤ 0 / 容差越界显式驳回、
 * 同输入确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ColumnFlowBalanceTest {

    /** 夹具构造：按给定块高生成段落块序列，块下标即入列顺序。 */
    private fun blocks(vararg heights: Int): List<BalanceBlock> =
        heights.map { BalanceBlock(heightCells = it, kind = FlowBlockKind.Paragraph) }

    private fun balancedOf(result: ColumnFlowResult): Balanced = result as Balanced
    private fun unbalancedOf(result: ColumnFlowResult): Unbalanced = result as Unbalanced
    private fun singleOf(result: ColumnFlowResult): SingleColumn = result as SingleColumn
    private fun insufficientOf(result: ColumnFlowResult): InsufficientData =
        result as InsufficientData

    /** 复刻基线切分（块数均分），用于对照平衡前后列高变化；与生产件 baselineCuts 同口径。 */
    private fun baselineHeights(heights: List<Int>, columnCount: Int): List<Int> {
        val base = heights.size / columnCount
        val remainder = heights.size % columnCount
        val out = ArrayList<Int>(columnCount)
        var cursor = 0
        for (column in 0 until columnCount) {
            val size = base + if (column < remainder) 1 else 0
            out += heights.subList(cursor, cursor + size).sum()
            cursor += size
        }
        return out
    }

    /** 把结果各列块下标摊平排序，供不漏不重校验。 */
    private fun flattenIndices(columns: List<ColumnAllocation>): List<Int> =
        columns.flatMap { it.blockIndices }.sorted()

    @Test
    fun `两列平衡等高序列直接收敛`() {
        // 红点：基线未按原序切分，或收敛判据把残差 > 容差也判 Balanced，列高 / 残差断言会红。
        val result = balancedOf(ColumnFlowBalance.balance(blocks(4, 4, 4, 4), columnCount = 2))
        assertEquals(2, result.columns.size)
        assertEquals(0, result.residual)
        assertEquals(8, result.columns[0].heightCells)
        assertEquals(8, result.columns[1].heightCells)
        assertEquals(listOf(0, 1, 2, 3), flattenIndices(result.columns))
    }

    @Test
    fun `三列平衡等高序列直接收敛`() {
        // 红点：列数传参被吞成两列，或三列块归属漏掉下标，列数 / 覆盖断言会红。
        val result = balancedOf(ColumnFlowBalance.balance(blocks(3, 3, 3, 3, 3, 3), columnCount = 3))
        assertEquals(3, result.columns.size)
        assertEquals(0, result.residual)
        result.columns.forEach { assertEquals(6, it.heightCells) }
        assertEquals(listOf(0, 1, 2, 3, 4, 5), flattenIndices(result.columns))
    }

    @Test
    fun `四列平衡等高序列直接收敛`() {
        // 红点：四列基线切分越界，或某列空列被计入，列高 / 覆盖断言会红。
        val result = balancedOf(ColumnFlowBalance.balance(blocks(2, 2, 2, 2, 2, 2, 2, 2), columnCount = 4))
        assertEquals(4, result.columns.size)
        assertEquals(0, result.residual)
        result.columns.forEach { assertEquals(4, it.heightCells) }
        assertEquals(List(8) { it }, flattenIndices(result.columns))
    }

    @Test
    fun `单列退化全部块归入唯一列`() {
        // 红点：列数 1 仍走多列迁移分支，或唯一列漏掉块，块数 / 覆盖断言会红。
        val result = singleOf(
            ColumnFlowBalance.balance(blocks(5, 3, 2), columnCount = 1),
        )
        assertEquals(1, result.columns.size)
        assertEquals(3, result.columns[0].blockCount)
        assertEquals(10, result.columns[0].heightCells)
        assertEquals(listOf(0, 1, 2), result.columns[0].blockIndices)
        assertTrue(result.reason.isNotBlank())
    }

    @Test
    fun `整块不可拆分各块不漏不重且列高等于块高之和`() {
        // 红点：迁移时把一个块切成两半进两列（块下标重复 / 缺失），或列高未按整块高度累计，
        // 覆盖与列高求和断言会红。
        val heights = listOf(8, 2, 2, 2)
        val result = balancedOf(ColumnFlowBalance.balance(blocks(*heights.toIntArray()), columnCount = 2))
        assertEquals(List(4) { it }, flattenIndices(result.columns))
        result.columns.forEach { column ->
            val sum = column.blockIndices.sumOf { heights[it] }
            assertEquals(sum, column.heightCells)
            assertEquals(column.blockIndices.size, column.blockCount)
            assertEquals(
                column.blockIndices.first()..column.blockIndices.last(),
                column.blockRange,
            )
        }
    }

    @Test
    fun `末列不满由前列末块回填前移`() {
        // 红点：回填方向写反（末列末块迁出），或整块不迁只切高度，末列块数 / 块下标断言会红。
        val heights = listOf(8, 2, 2, 2)
        val result = balancedOf(ColumnFlowBalance.balance(blocks(*heights.toIntArray()), columnCount = 2))
        val last = result.columns[1]
        // 基线两列各 2 块；回填后末列承接前列末块，块数 3，且含基线前列的第 1 块。
        assertEquals(3, last.blockCount)
        assertTrue(last.blockIndices.contains(1))
        assertEquals(listOf(1, 2, 3), last.blockIndices)
    }

    @Test
    fun `平衡后最高列高度低于基线最高列`() {
        // 红点：迁移只在列间来回振荡、最高列未被削低，结果最大列高 ≥ 基线最大值断言会红。
        val heights = listOf(8, 2, 2, 2)
        val baseline = baselineHeights(heights, columnCount = 2)
        val result = balancedOf(ColumnFlowBalance.balance(blocks(*heights.toIntArray()), columnCount = 2))
        val resultMax = result.columns.maxOf { it.heightCells }
        assertTrue(resultMax < baseline.max())
    }

    @Test
    fun `平衡后最低列高度高于基线最低列`() {
        // 红点：矮列未被抬升（只削高不补低），结果最小列高 ≤ 基线最小值断言会红。
        val heights = listOf(8, 2, 2, 2)
        val baseline = baselineHeights(heights, columnCount = 2)
        val result = balancedOf(ColumnFlowBalance.balance(blocks(*heights.toIntArray()), columnCount = 2))
        val resultMin = result.columns.minOf { it.heightCells }
        assertTrue(resultMin > baseline.min())
    }

    @Test
    fun `残差等于最高列高减最低列高`() {
        // 红点：残差口径写成列高差均值 / 最大值，或出现负值，与逐列重算值不符断言会红。
        val result = balancedOf(ColumnFlowBalance.balance(blocks(8, 2, 2, 2), columnCount = 2))
        val expected = result.columns.maxOf { it.heightCells } - result.columns.minOf { it.heightCells }
        assertEquals(expected, result.residual)
        assertTrue(result.residual >= 0)
    }

    @Test
    fun `残差落入容差内判收敛`() {
        // 红点：收敛判据漏用容差（残差 > 0 一律未平衡），或容差传参被忽略，状态断言会红。
        val result = balancedOf(
            ColumnFlowBalance.balance(
                blocks(8, 2, 2, 2),
                columnCount = 2,
                toleranceCells = 2,
            ),
        )
        assertTrue(result.residual <= 2)
    }

    @Test
    fun `达到迭代上限硬截断返回未平衡且不丢块`() {
        // 红点：上限截断被写成无限循环，或超限时丢块 / 空列，残差与覆盖断言会红。
        val result = unbalancedOf(
            ColumnFlowBalance.balance(
                blocks(10, 1, 1, 1, 1, 1),
                columnCount = 2,
                toleranceCells = 2,
                maxIterations = 1,
            ),
        )
        assertEquals(2, result.columns.size)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), flattenIndices(result.columns))
        assertEquals(7, result.residual)
        assertTrue(result.reason.contains("迭代上限"))
    }

    @Test
    fun `块列表为空返回数据不足`() {
        // 红点：空序列被兜底成单列 / 空 Balanced，状态与原因断言会红。
        val result = insufficientOf(ColumnFlowBalance.balance(emptyList(), columnCount = 2))
        assertTrue(result.reason.isNotBlank())
    }

    @Test
    fun `列数为零与负数均驳回`() {
        // 红点：列数 ≤ 0 被兜底成 1 列分配，状态 / 列清单断言会红。
        val zero = unbalancedOf(ColumnFlowBalance.balance(blocks(3, 3), columnCount = 0))
        assertTrue(zero.columns.isEmpty())
        assertTrue(zero.reason.contains("列数"))
        val negative = unbalancedOf(ColumnFlowBalance.balance(blocks(3, 3), columnCount = -2))
        assertTrue(negative.columns.isEmpty())
        assertTrue(negative.reason.contains("列数"))
    }

    @Test
    fun `块高为负显式驳回并定位下标`() {
        // 红点：负块高被当 0 入账参与平衡，状态 / 原因定位断言会红。
        val result = unbalancedOf(
            ColumnFlowBalance.balance(
                blocks(4, -1, 4),
                columnCount = 2,
            ),
        )
        assertTrue(result.columns.isEmpty())
        assertTrue(result.reason.contains("第 1 块"))
        assertTrue(result.reason.contains("负"))
    }

    @Test
    fun `迭代上限为零驳回`() {
        // 红点：上限 ≤ 0 被兜底成默认 32 轮继续跑，状态断言会红。
        val result = unbalancedOf(
            ColumnFlowBalance.balance(blocks(4, 4), columnCount = 2, maxIterations = 0),
        )
        assertTrue(result.columns.isEmpty())
        assertTrue(result.reason.contains("迭代上限"))
    }

    @Test
    fun `容差为负驳回`() {
        // 红点：负容差被夹成 0 继续收敛判定，状态断言会红。
        val result = unbalancedOf(
            ColumnFlowBalance.balance(blocks(4, 4), columnCount = 2, toleranceCells = -1),
        )
        assertTrue(result.columns.isEmpty())
        assertTrue(result.reason.contains("容差"))
    }

    @Test
    fun `容差超过内容总高驳回`() {
        // 红点：容差越界被静默放宽，状态断言会红。
        val result = unbalancedOf(
            ColumnFlowBalance.balance(blocks(3, 3), columnCount = 2, toleranceCells = 10),
        )
        assertTrue(result.columns.isEmpty())
        assertTrue(result.reason.contains("越界"))
    }

    @Test
    fun `同输入两次调用结果逐列一致确定性`() {
        // 红点：择优 tie-break 不稳定（依赖遍历顺序 / 哈希），两次结果块归属不一致断言会红。
        val first = ColumnFlowBalance.balance(blocks(6, 2, 2, 2, 2, 2), columnCount = 2)
        val second = ColumnFlowBalance.balance(blocks(6, 2, 2, 2, 2, 2), columnCount = 2)
        val firstBalanced = balancedOf(first)
        val secondBalanced = balancedOf(second)
        assertEquals(firstBalanced.residual, secondBalanced.residual)
        assertEquals(
            firstBalanced.columns.map { it.blockIndices },
            secondBalanced.columns.map { it.blockIndices },
        )
        assertEquals(
            firstBalanced.columns.map { it.heightCells },
            secondBalanced.columns.map { it.heightCells },
        )
    }

    @Test
    fun `全零高块残差为零收敛`() {
        // 红点：零高块被当无效数据驳回，或残差口径把 0 高列判成负高差，状态 / 残差断言会红。
        val result = balancedOf(ColumnFlowBalance.balance(blocks(0, 0, 0), columnCount = 2, toleranceCells = 0))
        assertEquals(0, result.residual)
        result.columns.forEach { assertEquals(0, it.heightCells) }
        assertEquals(listOf(0, 1, 2), flattenIndices(result.columns))
    }
}
