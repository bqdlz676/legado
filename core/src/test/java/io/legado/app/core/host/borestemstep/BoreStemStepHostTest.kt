package io.legado.app.core.host.borestemstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通膛分阶 Host 测试：覆盖四档正常落阶、边界等值归属（归高阶）、非法入参、幂等与统计。
 * 边界口径：2.0 / 3.0 / 4.0 均归高阶，与 Model 注释一致。
 */
class BoreStemStepHostTest {

    private val host = BoreStemStepHost()
    private val stats = BoreStemStepStats()

    @Test
    fun tierOneNormal() {
        val result = host.classify(StepInput(1.0))
        assertTrue(result.ok)
        assertEquals(1, result.tier)
        assertEquals("粗坯膛", result.tierLabel)
    }

    @Test
    fun tierTwoNormal() {
        val result = host.classify(StepInput(2.5))
        assertTrue(result.ok)
        assertEquals(2, result.tier)
        assertEquals("半通膛", result.tierLabel)
    }

    @Test
    fun tierThreeNormal() {
        val result = host.classify(StepInput(3.5))
        assertTrue(result.ok)
        assertEquals(3, result.tier)
        assertEquals("细修膛", result.tierLabel)
    }

    @Test
    fun tierFourNormal() {
        val result = host.classify(StepInput(5.0))
        assertTrue(result.ok)
        assertEquals(4, result.tier)
        assertEquals("完工膛", result.tierLabel)
    }

    @Test
    fun boundaryTwoBelongsTierTwo() {
        // 恰在 2.0：按闭下界归高阶（II 档），不归 I 档。
        val result = host.classify(StepInput(TIER_BOUNDARY_1))
        assertEquals(2, result.tier)
    }

    @Test
    fun boundaryThreeBelongsTierThree() {
        // 恰在 3.0：归 III 档。
        val result = host.classify(StepInput(TIER_BOUNDARY_2))
        assertEquals(3, result.tier)
    }

    @Test
    fun boundaryFourBelongsTierFour() {
        // 恰在 4.0：归 IV 档。
        val result = host.classify(StepInput(TIER_BOUNDARY_3))
        assertEquals(4, result.tier)
    }

    @Test
    fun justBelowBoundaryOneTierOne() {
        val result = host.classify(StepInput(1.999))
        assertEquals(1, result.tier)
    }

    @Test
    fun belowMinRejected() {
        val result = host.classify(StepInput(0.4))
        assertTrue(!result.ok)
        assertEquals(STEP_CODE_BELOW_MIN, result.errorCode)
    }

    @Test
    fun aboveMaxRejected() {
        val result = host.classify(StepInput(10.1))
        assertTrue(!result.ok)
        assertEquals(STEP_CODE_ABOVE_MAX, result.errorCode)
    }

    @Test
    fun nanRejected() {
        val result = host.classify(StepInput(Double.NaN))
        assertTrue(!result.ok)
        assertEquals(STEP_CODE_NON_FINITE, result.errorCode)
    }

    @Test
    fun zeroRejected() {
        val result = host.classify(StepInput(0.0))
        assertTrue(!result.ok)
        assertEquals(STEP_CODE_BELOW_MIN, result.errorCode)
    }

    @Test
    fun negativeRejected() {
        val result = host.classify(StepInput(-1.0))
        assertTrue(!result.ok)
        assertEquals(STEP_CODE_BELOW_MIN, result.errorCode)
    }

    @Test
    fun idempotentTwiceEqual() {
        assertTrue(host.classifyTwiceEqual(StepInput(3.0)))
        assertTrue(host.classifyTwiceEqual(StepInput(-2.0)))
    }

    @Test
    fun stageMappingTierFour() {
        val result = host.classify(StepInput(6.0))
        assertEquals(STAGE_POLISH, result.stageCode)
        assertEquals("打磨", result.stageLabel)
    }

    @Test
    fun statsTallyAndFinishedRatio() {
        val inputs = listOf(StepInput(1.0), StepInput(2.5), StepInput(5.0), StepInput(-1.0))
        val results = host.classifyAll(inputs)
        val summary = stats.summarize(results)
        assertEquals(4, summary.total)
        assertEquals(3, summary.valid)
        assertEquals(1, summary.rejected)
        assertEquals(1, summary.tierTally[4])
        assertEquals(1.0 / 3.0, stats.finishedRatio(summary), 1e-9)
    }

    @Test
    fun statsEmptyBatchDeterministic() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, stats.finishedRatio(summary), 1e-9)
        assertEquals(0.0, stats.rejectRatio(summary), 1e-9)
    }
}
