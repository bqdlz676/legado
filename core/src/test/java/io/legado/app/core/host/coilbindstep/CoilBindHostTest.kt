package io.legado.app.core.host.coilbindstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 盘绳分阶 Host 测试：覆盖五阶中段、四道边界归属（归高阶）、非法入参、幂等与空态统计。
 * 边界口径：0.30/0.60/1.00/1.50 均归入其右侧高阶，断言按此写死。
 */
class CoilBindHostTest {

    private val host = CoilBindHost()
    private val stats = CoilBindStats()

    private fun classify(d: Double) = host.classify(CoilBindStepInput(d))

    @Test
    fun belowFirstBoundary_selectsStepOne() {
        val result = classify(0.20)
        assertTrue(result.valid)
        assertEquals(1, result.stepIndex)
        assertEquals(CoilBindStepResult.STEP_SELECTION, result.stepKey)
    }

    @Test
    fun boundary030_belongsToHigherStep_twisting() {
        // 分界 0.30 归高阶：搓绳（第 2 阶），不归选草。
        val result = classify(CoilBindStepResult.BOUNDARY_1)
        assertEquals(2, result.stepIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun middleTwisting_stepTwo() {
        val result = classify(0.45)
        assertEquals(2, result.stepIndex)
    }

    @Test
    fun boundary060_belongsToHigherStep_base() {
        // 分界 0.60 归高阶：盘底（第 3 阶），不归搓绳。
        val result = classify(CoilBindStepResult.BOUNDARY_2)
        assertEquals(3, result.stepIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun middleBase_stepThree() {
        val result = classify(0.80)
        assertEquals(3, result.stepIndex)
    }

    @Test
    fun boundary100_belongsToHigherStep_edge() {
        // 分界 1.00 归高阶：缠边（第 4 阶），不归盘底。
        val result = classify(CoilBindStepResult.BOUNDARY_3)
        assertEquals(4, result.stepIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun middleEdge_stepFour() {
        val result = classify(1.20)
        assertEquals(4, result.stepIndex)
    }

    @Test
    fun boundary150_belongsToHigherStep_capping() {
        // 分界 1.50 归高阶：封顶（第 5 阶），不归缠边。
        val result = classify(CoilBindStepResult.BOUNDARY_4)
        assertEquals(5, result.stepIndex)
        assertTrue(result.boundaryHit)
    }

    @Test
    fun aboveUpperBoundary_cappingStepFive() {
        val result = classify(2.20)
        assertEquals(5, result.stepIndex)
    }

    @Test
    fun nanDiameter_returnsNonFiniteError() {
        val result = classify(Double.NaN)
        assertFalse(result.valid)
        assertEquals(CoilBindStepResult.CODE_NON_FINITE, result.errorCode)
        assertEquals(0, result.stepIndex)
    }

    @Test
    fun negativeDiameter_returnsNegativeError() {
        val result = classify(-0.4)
        assertFalse(result.valid)
        assertEquals(CoilBindStepResult.CODE_NEGATIVE, result.errorCode)
    }

    @Test
    fun repeatedClassify_isIdempotent() {
        val first = classify(0.80)
        val second = classify(0.80)
        assertEquals(first.stepIndex, second.stepIndex)
        assertEquals(first.stepKey, second.stepKey)
        assertEquals(first.boundaryHit, second.boundaryHit)
    }

    @Test
    fun stats_emptyList_returnsEmptySummary() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertTrue(summary.countsByStep.isEmpty())
        assertTrue(summary.diametersByStep.isEmpty())
    }

    @Test
    fun stats_countsByStep_matchesClassification() {
        val results = listOf(classify(0.20), classify(0.45), classify(0.80), classify(1.20), classify(2.20))
        val summary = stats.summarize(results)
        assertEquals(5, summary.validCount)
        assertEquals(1, summary.countOfStep(results, 1))
        assertEquals(1, summary.countOfStep(results, 5))
    }

    @Test
    fun stats_ratiosSumToApproximatelyOne() {
        val results = listOf(classify(0.20), classify(0.45), classify(0.80), classify(1.20))
        val summary = stats.summarize(results)
        val sum = summary.ratiosByStep.values.sum()
        assertEquals(1.0, sum, 1e-9)
    }

    @Test
    fun stats_boundaryHitCount_countsOnlyBoundaries() {
        val results = listOf(
            classify(CoilBindStepResult.BOUNDARY_1),
            classify(0.45),
            classify(CoilBindStepResult.BOUNDARY_4)
        )
        val summary = stats.summarize(results)
        assertEquals(2, summary.boundaryHitCount)
    }

    @Test
    fun stats_diametersByStep_carriesOriginalValue() {
        val results = listOf(classify(0.80), classify(0.90))
        val summary = stats.summarize(results)
        assertEquals(listOf(0.80, 0.90), summary.diametersByStep[3])
    }

    @Test
    fun stats_errorSamples_notCountedIntoSteps() {
        val results = listOf(classify(Double.NaN), classify(-1.0), classify(0.80))
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(1, summary.validCount)
        assertEquals(2, summary.errorCount)
    }
}
