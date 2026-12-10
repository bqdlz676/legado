package io.legado.app.core.host.borestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 掏膛分阶宿主测试：覆盖五档正例、四道边界归属、边界（0/负/NaN/极大/极微）、幂等与空态。
 * 边界值归属写死为高阶，断言逐值对照左闭右开区间。
 */
class BoreStepHostTest {

    private val host = BoreStepHost()
    private val nowMs = 1_700_000_000_000L

    @Test
    fun `膛径 3mm 落入选木档`() {
        val state = host.classify(3.0, nowMs)
        val result = (state as BoreStepState.Ready).result
        assertEquals(BoreStage.SELECT_WOOD, result.stage)
        assertEquals("选木", result.stageLabel)
    }

    @Test
    fun `膛径 8mm 落入开料档`() {
        val result = (host.classify(8.0, nowMs) as BoreStepState.Ready).result
        assertEquals(BoreStage.CUT_BLANK, result.stage)
    }

    @Test
    fun `膛径 12mm 落入掏膛档`() {
        val result = (host.classify(12.0, nowMs) as BoreStepState.Ready).result
        assertEquals(BoreStage.BORE_CAVITY, result.stage)
    }

    @Test
    fun `膛径 16mm 落入装筘档`() {
        val result = (host.classify(16.0, nowMs) as BoreStepState.Ready).result
        assertEquals(BoreStage.REED_SET, result.stage)
    }

    @Test
    fun `膛径 22mm 落入打磨档`() {
        val result = (host.classify(22.0, nowMs) as BoreStepState.Ready).result
        assertEquals(BoreStage.POLISH, result.stage)
    }

    @Test
    fun `边界 6mm 归高阶开料且命中边界标记`() {
        val result = (host.classify(6.0, nowMs) as BoreStepState.Ready).result
        assertEquals(BoreStage.CUT_BLANK, result.stage)
        assertTrue(result.exactBoundary)
        assertEquals(6.0, result.boundaryValueMm!!, 1e-9)
        assertEquals(6.0, result.bandLowMm, 1e-9)
    }

    @Test
    fun `边界 10mm 归高阶掏膛`() {
        val result = (host.classify(10.0, nowMs) as BoreStepState.Ready).result
        assertEquals(BoreStage.BORE_CAVITY, result.stage)
        assertTrue(result.exactBoundary)
    }

    @Test
    fun `边界 14mm 归高阶装筘`() {
        val result = (host.classify(14.0, nowMs) as BoreStepState.Ready).result
        assertEquals(BoreStage.REED_SET, result.stage)
        assertTrue(result.exactBoundary)
    }

    @Test
    fun `边界 18mm 归高阶打磨`() {
        val result = (host.classify(18.0, nowMs) as BoreStepState.Ready).result
        assertEquals(BoreStage.POLISH, result.stage)
        assertTrue(result.exactBoundary)
    }

    @Test
    fun `档内非边界值不打边界标记`() {
        val result = (host.classify(8.5, nowMs) as BoreStepState.Ready).result
        assertFalse(result.exactBoundary)
        assertEquals(null, result.boundaryValueMm)
    }

    @Test
    fun `负膛径返回非正数错误码`() {
        val state = host.classify(-2.0, nowMs)
        assertEquals(StepErrorCode.ERR_NOT_POSITIVE, (state as BoreStepState.Failed).code)
    }

    @Test
    fun `零膛径返回非正数错误码`() {
        val state = host.classify(0.0, nowMs)
        assertEquals(StepErrorCode.ERR_NOT_POSITIVE, (state as BoreStepState.Failed).code)
    }

    @Test
    fun `NaN 膛径返回非有限错误码`() {
        val state = host.classify(Double.NaN, nowMs)
        assertEquals(StepErrorCode.ERR_NAN, (state as BoreStepState.Failed).code)
    }

    @Test
    fun `膛径超上限返回超大错误码`() {
        val state = host.classify(35.0, nowMs)
        assertEquals(StepErrorCode.ERR_OVERSIZE, (state as BoreStepState.Failed).code)
    }

    @Test
    fun `膛径低于下限降为 Degraded 可修复`() {
        val state = host.classify(0.1, nowMs)
        assertTrue(state is BoreStepState.Degraded)
    }

    @Test
    fun `同一膛径重复判定幂等一致`() {
        val first = host.classify(12.0, nowMs)
        val second = host.classify(12.0, nowMs)
        assertEquals(first, second)
    }

    @Test
    fun `统计空态基线全零`() {
        val fresh = BoreStepHost()
        val stats = fresh.snapshot()
        assertEquals(0, stats.callCount)
        assertEquals(0, stats.readyCount)
        assertEquals(0, stats.failedCount)
    }

    @Test
    fun `复位后回到 Empty 且计数清空`() {
        host.classify(12.0, nowMs)
        host.reset(nowMs + 1L)
        assertTrue(host.lastState is BoreStepState.Empty)
        assertEquals(0, host.snapshot().callCount)
    }

    @Test
    fun `stage labels adjacency and endpoints settle`() {
        assertEquals(5, host.stageLabels().size)
        val (stageCount, boundaryCount) = host.counts()
        assertEquals(5, stageCount)
        assertEquals(4, boundaryCount)

        val first = host.adjacent(BoreStage.SELECT_WOOD)
        assertEquals(null, first.first)
        assertEquals(BoreStage.CUT_BLANK, first.second)

        val last = host.adjacent(BoreStage.POLISH)
        assertEquals(BoreStage.REED_SET, last.first)
        assertEquals(null, last.second)

        val firstEndpoint = host.isEndpoint(BoreStage.SELECT_WOOD)
        assertTrue(firstEndpoint.first)
        assertFalse(firstEndpoint.second)
        val lastEndpoint = host.isEndpoint(BoreStage.POLISH)
        assertFalse(lastEndpoint.first)
        assertTrue(lastEndpoint.second)
    }
}
