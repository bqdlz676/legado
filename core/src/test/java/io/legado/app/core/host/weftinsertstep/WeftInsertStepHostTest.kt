package io.legado.app.core.host.weftinsertstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * weftinsertstep 单测：五阶内部、四条边界归属、脏值/负值/越界、批次分布与幂等。
 */
class WeftInsertStepHostTest {

    private val host = WeftInsertStepHost()
    private val stats = WeftInsertStepStats()

    @Test
    fun `低密度归入上机档`() {
        val outcome = host.classify(2.0)
        assertEquals(StepCode.OK, outcome.code)
        assertEquals(StepStage.SHANGJI, outcome.result.stage)
    }

    @Test
    fun `开口档内部密度归入开口`() {
        val outcome = host.classify(10.0)
        assertEquals(StepStage.KAIKOU, outcome.result.stage)
    }

    @Test
    fun `投纬档内部密度归入投纬`() {
        val outcome = host.classify(20.0)
        assertEquals(StepStage.TOUWEI, outcome.result.stage)
    }

    @Test
    fun `打纬档内部密度归入打纬`() {
        val outcome = host.classify(40.0)
        assertEquals(StepStage.DAWEL, outcome.result.stage)
    }

    @Test
    fun `高密度归入卷取档`() {
        val outcome = host.classify(60.0)
        assertEquals(StepStage.JUANQU, outcome.result.stage)
    }

    @Test
    fun `边界五归开口高阶不归上机`() {
        val outcome = host.classify(BOUNDARY_1)
        assertEquals(StepStage.KAIKOU, outcome.result.stage)
        assertTrue(outcome.result.onBoundary())
        assertEquals(BOUNDARY_1, outcome.result.boundaryHit, 1e-9)
    }

    @Test
    fun `边界十五归投纬高阶`() {
        val outcome = host.classify(BOUNDARY_2)
        assertEquals(StepStage.TOUWEI, outcome.result.stage)
        assertTrue(outcome.result.onBoundary())
    }

    @Test
    fun `边界三十归打纬高阶`() {
        val outcome = host.classify(BOUNDARY_3)
        assertEquals(StepStage.DAWEL, outcome.result.stage)
        assertTrue(outcome.result.onBoundary())
    }

    @Test
    fun `边界五十归卷取高阶`() {
        val outcome = host.classify(BOUNDARY_4)
        assertEquals(StepStage.JUANQU, outcome.result.stage)
        assertTrue(outcome.result.onBoundary())
    }

    @Test
    fun `十四点九九仍归开口档`() {
        val outcome = host.classify(14.99)
        assertEquals(StepStage.KAIKOU, outcome.result.stage)
    }

    @Test
    fun `NaN 纬密返回脏值错误码`() {
        val outcome = host.classify(Double.NaN)
        assertEquals(StepCode.ERR_NAN, outcome.code)
    }

    @Test
    fun `负纬密返回负数错误码`() {
        val outcome = host.classify(-3.0)
        assertEquals(StepCode.ERR_NEGATIVE, outcome.code)
    }

    @Test
    fun `超上限纬密返回溢出错误码`() {
        val outcome = host.classify(STEP_MAX_DENSITY + 1.0)
        assertEquals(StepCode.ERR_OVERFLOW, outcome.code)
    }

    @Test
    fun `批次分布按阶计数正确`() {
        val outcomes = host.classifyBatch(listOf(2.0, 10.0, 20.0, 40.0, 60.0))
        val summary = stats.summarize(outcomes)
        assertEquals(5, summary.validCount)
        assertEquals(1, stats.countOf(summary, StepStage.SHANGJI))
        assertEquals(1, stats.countOf(summary, StepStage.KAIKOU))
        assertEquals(1, stats.countOf(summary, StepStage.TOUWEI))
        assertEquals(1, stats.countOf(summary, StepStage.DAWEL))
        assertEquals(1, stats.countOf(summary, StepStage.JUANQU))
    }

    @Test
    fun `同一纬密两次落阶结果一致幂等`() {
        val first = host.classify(22.5)
        val second = host.classify(22.5)
        assertEquals(first.result, second.result)
        assertEquals(first.code, second.code)
    }

    @Test
    fun `空批次统计返回零值外壳`() {
        val empty = stats.summarize(emptyList())
        assertEquals(0, empty.count)
        assertEquals(0, empty.validCount)
        assertEquals(StepStage.SHANGJI, empty.dominant)
    }
}
