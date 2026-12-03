package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PageResidualMeasurer] 分页剩余高度与尾页判定单测（纯 JVM，只用 org.junit，不引
 * Android / ui 类型）。
 *
 * 覆盖：单页装下、多块单页剩余高、超页整块换页、恰好装满尾页耗尽、页高 0 / 负拒绝、
 * 空序列拒绝、首块 / 后块超整页高拒绝、块高 0 / 负拒绝、块数超上限拒绝、尾页有余量、
 * 尾页耗尽、幂等、事件序列收尾、块下标随输入序、剩余高非负不变量、阈值常量锚点、
 * 拒绝原因非空。单测只写不跑，留 B 段云端 CI 执行。
 */
class PageResidualMeasurerTest {

    /** 取度量完成分支；类型不符即失败，等价类型断言。 */
    private fun measured(state: PageResidualState): PageResidualState.Measured =
        state as PageResidualState.Measured

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: PageResidualState): PageResidualState.Rejected =
        state as PageResidualState.Rejected

    @Test
    fun `single block fits one page`() {
        val state = PageResidualMeasurer.measure(blockHeights = listOf(4f), pageHeightCells = 10f)
        val result = measured(state)
        assertEquals(1, result.pages.size)
        assertEquals(4f, result.pages[0].occupiedCells, 1e-6f)
        assertEquals(6f, result.pages[0].residualCells, 1e-6f)
        assertEquals(1, result.totalBlocks)
    }

    @Test
    fun `multiple blocks one page residual equals page minus sum`() {
        val state = PageResidualMeasurer.measure(listOf(2f, 3f), pageHeightCells = 10f)
        val entry = measured(state).pages[0]
        assertEquals(5f, entry.occupiedCells, 1e-6f)
        assertEquals(5f, entry.residualCells, 1e-6f)
    }

    @Test
    fun `overflow block breaks to next page whole`() {
        val state = PageResidualMeasurer.measure(listOf(3f, 3f, 3f), pageHeightCells = 5f)
        val result = measured(state)
        assertEquals(3, result.pages.size)
        result.pages.forEach { entry ->
            assertEquals(3f, entry.occupiedCells, 1e-6f)
            assertEquals(2f, entry.residualCells, 1e-6f)
        }
    }

    @Test
    fun `exact fill last page residual zero is exhausted`() {
        val state = PageResidualMeasurer.measure(listOf(2f, 3f), pageHeightCells = 5f)
        val result = measured(state)
        assertEquals(5f, result.pages[0].residualCells, 1e-6f)
        assertTrue(result.tail is TailVerdict.TailExhausted)
        assertEquals(0f, (result.tail as TailVerdict.TailExhausted).residualCells, 1e-6f)
    }

    @Test
    fun `page height zero rejected`() {
        val state = PageResidualMeasurer.measure(listOf(2f), pageHeightCells = 0f)
        val reject = rejected(state)
        assertEquals(ResidualRejectReason.PAGE_HEIGHT_NOT_POSITIVE, reject.reasonCode)
    }

    @Test
    fun `page height negative rejected`() {
        val state = PageResidualMeasurer.measure(listOf(2f), pageHeightCells = -4f)
        val reject = rejected(state)
        assertEquals(ResidualRejectReason.PAGE_HEIGHT_NOT_POSITIVE, reject.reasonCode)
    }

    @Test
    fun `empty block sequence rejected`() {
        val state = PageResidualMeasurer.measure(emptyList(), pageHeightCells = 10f)
        val reject = rejected(state)
        assertEquals(ResidualRejectReason.EMPTY_BLOCKS, reject.reasonCode)
    }

    @Test
    fun `first block taller than page rejected`() {
        val state = PageResidualMeasurer.measure(listOf(12f, 3f), pageHeightCells = 10f)
        val reject = rejected(state)
        assertEquals(ResidualRejectReason.BLOCK_TALLER_THAN_PAGE, reject.reasonCode)
    }

    @Test
    fun `later block taller than page rejected`() {
        val state = PageResidualMeasurer.measure(listOf(3f, 12f), pageHeightCells = 10f)
        val reject = rejected(state)
        assertEquals(ResidualRejectReason.BLOCK_TALLER_THAN_PAGE, reject.reasonCode)
    }

    @Test
    fun `block height zero rejected`() {
        val state = PageResidualMeasurer.measure(listOf(3f, 0f), pageHeightCells = 10f)
        val reject = rejected(state)
        assertEquals(ResidualRejectReason.BLOCK_HEIGHT_NOT_POSITIVE, reject.reasonCode)
    }

    @Test
    fun `block height negative rejected`() {
        val state = PageResidualMeasurer.measure(listOf(-2f), pageHeightCells = 10f)
        val reject = rejected(state)
        assertEquals(ResidualRejectReason.BLOCK_HEIGHT_NOT_POSITIVE, reject.reasonCode)
    }

    @Test
    fun `block count exceeds limit rejected`() {
        val config = PageResidualMeasurer.MeasureConfig(maxBlocks = 2)
        val state = PageResidualMeasurer.measure(listOf(1f, 1f, 1f), 10f, config)
        val reject = rejected(state)
        assertEquals(ResidualRejectReason.BLOCK_LIMIT_EXCEEDED, reject.reasonCode)
    }

    @Test
    fun `tail keeps margin when residual above fraction`() {
        val state = PageResidualMeasurer.measure(listOf(5f), pageHeightCells = 10f)
        val result = measured(state)
        assertTrue(result.tail is TailVerdict.TailWithMargin)
    }

    @Test
    fun `tail exhausted when residual below fraction`() {
        val state = PageResidualMeasurer.measure(listOf(4f, 5f), pageHeightCells = 10f)
        val result = measured(state)
        assertTrue(result.tail is TailVerdict.TailExhausted)
        assertEquals(1f, (result.tail as TailVerdict.TailExhausted).residualCells, 1e-6f)
    }

    @Test
    fun `same input measures identically twice`() {
        val heights = listOf(2f, 4f, 1f, 3f, 2f)
        val first = PageResidualMeasurer.measure(heights, 8f)
        val second = PageResidualMeasurer.measure(heights, 8f)
        assertEquals(first, second)
    }

    @Test
    fun `event sequence ends with decision recorded`() {
        val outcome = PageResidualMeasurer.measureWithEvents(listOf(3f, 3f), 6f)
        val last = outcome.events.last()
        assertTrue(last is PageResidualEvent.DecisionRecorded)
        assertEquals(outcome.state, (last as PageResidualEvent.DecisionRecorded).state)
    }

    @Test
    fun `block indices follow input order across pages`() {
        val state = PageResidualMeasurer.measure(listOf(3f, 3f, 3f), pageHeightCells = 5f)
        val flattened = measured(state).pages.flatMap { it.blockIndices }
        assertEquals(listOf(0, 1, 2), flattened)
    }

    @Test
    fun `every page residual stays non negative`() {
        val state = PageResidualMeasurer.measure(listOf(2f, 2f, 2f, 2f, 2f), pageHeightCells = 7f)
        measured(state).pages.forEach { entry ->
            assertFalse(entry.residualCells < -PageResidualThresholds.HEIGHT_EPSILON)
        }
    }

    @Test
    fun `threshold constants match anchored values`() {
        assertEquals(200, PageResidualThresholds.MAX_BLOCKS)
        assertEquals(0.15f, PageResidualThresholds.MIN_TAIL_MARGIN_FRACTION, 1e-9f)
        assertEquals(1e-6f, PageResidualThresholds.HEIGHT_EPSILON, 1e-12f)
    }

    @Test
    fun `rejected reason carries non empty detail`() {
        val state = PageResidualMeasurer.measure(emptyList(), pageHeightCells = 10f)
        val reject = rejected(state)
        assertTrue(reject.reason.isNotBlank())
        assertTrue(reject.reason.contains("空"))
    }
}
