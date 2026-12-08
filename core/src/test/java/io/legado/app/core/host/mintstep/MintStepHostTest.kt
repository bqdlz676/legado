package io.legado.app.core.host.mintstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 成色阶宿主测试：覆盖五阶正例、边界等值归属、0/1/极大/NaN、非法入参、幂等与空态。
 * 断言只用 JUnit4 自带 Assert；不造随机数、不读系统钟。
 */
class MintStepHostTest {

    private fun host() = MintStepHost()

    private fun ready(fineness: Double): MintStepResult {
        val state = host().dispatch(MintStepAction.Classify(fineness))
        assertTrue(state is MintStepState.Ready)
        return (state as MintStepState.Ready).result
    }

    @Test
    fun highFineness_classifiesPure() {
        val result = ready(0.9999)
        assertEquals(MintStepGrade.PURE, result.grade)
        assertEquals("纯", result.bandLabel)
    }

    @Test
    fun pureBoundary_equalValueOwnsPure() {
        // 恰为 0.990：等值归纯阶，下界含入。
        val result = ready(0.990)
        assertEquals(MintStepGrade.PURE, result.grade)
    }

    @Test
    fun nineBoundary_equalValueOwnsNine() {
        // 恰为 0.900：等值归九阶，不归八阶。
        val result = ready(0.900)
        assertEquals(MintStepGrade.NINE, result.grade)
    }

    @Test
    fun nineMiddle_classifiesNine() {
        val result = ready(0.95)
        assertEquals(MintStepGrade.NINE, result.grade)
    }

    @Test
    fun eightBoundary_equalValueOwnsEight() {
        // 恰为 0.800：等值归八阶，不归七阶。
        val result = ready(0.800)
        assertEquals(MintStepGrade.EIGHT, result.grade)
    }

    @Test
    fun sevenBoundary_equalValueOwnsSeven() {
        // 恰为 0.700：等值归七阶，不归杂阶。
        val result = ready(0.700)
        assertEquals(MintStepGrade.SEVEN, result.grade)
    }

    @Test
    fun sevenMiddle_classifiesSeven() {
        val result = ready(0.75)
        assertEquals(MintStepGrade.SEVEN, result.grade)
    }

    @Test
    fun belowSeven_classifiesMixed() {
        val result = ready(0.69)
        assertEquals(MintStepGrade.MIXED, result.grade)
    }

    @Test
    fun zeroFineness_validMixed() {
        val result = ready(0.0)
        assertEquals(MintStepGrade.MIXED, result.grade)
        assertEquals(MintStepError.OK, result.error)
    }

    @Test
    fun oneFineness_classifiesPure() {
        val result = ready(1.0)
        assertEquals(MintStepGrade.PURE, result.grade)
    }

    @Test
    fun nanFineness_failsWithS01() {
        val state = host().dispatch(MintStepAction.Classify(Double.NaN))
        assertEquals(MintStepError.E_NON_FINITE, (state as MintStepState.Failed).error)
    }

    @Test
    fun infiniteFineness_failsWithS01() {
        val state = host().dispatch(MintStepAction.Classify(Double.POSITIVE_INFINITY))
        assertEquals(MintStepError.E_NON_FINITE, (state as MintStepState.Failed).error)
    }

    @Test
    fun negativeFineness_failsWithS02() {
        val state = host().dispatch(MintStepAction.Classify(-0.1))
        assertEquals(MintStepError.E_NEGATIVE, (state as MintStepState.Failed).error)
    }

    @Test
    fun overOneFineness_failsWithS03() {
        val state = host().dispatch(MintStepAction.Classify(1.2))
        assertEquals(MintStepError.E_OVER_ONE, (state as MintStepState.Failed).error)
    }

    @Test
    fun justBelowNineBoundary_staysEight() {
        // 0.899999 未达九阶下界，落八阶；半开区间上界不含。
        val result = ready(0.899999)
        assertEquals(MintStepGrade.EIGHT, result.grade)
    }

    @Test
    fun marginsMatchBandBounds() {
        val result = ready(0.85)
        assertEquals(0.80, result.lowerBound, 1.0e-12)
        assertEquals(0.90, result.upperBound, 1.0e-12)
        assertEquals(0.05, result.marginToLower, 1.0e-12)
        assertEquals(0.05, result.marginToUpper, 1.0e-12)
    }

    @Test
    fun repeatSameClassify_isIdempotent() {
        val h = host()
        val first = h.dispatch(MintStepAction.Classify(0.85))
        val second = h.dispatch(MintStepAction.Classify(0.85))
        val a = (first as MintStepState.Ready).result
        val b = (second as MintStepState.Ready).result
        assertEquals(a.grade, b.grade)
        assertEquals(a.fineness, b.fineness, 1.0e-12)
    }

    @Test
    fun reset_returnsToIdle() {
        val h = host()
        h.dispatch(MintStepAction.Classify(0.85))
        h.dispatch(MintStepAction.Reset)
        assertTrue(h.state() is MintStepState.Idle)
        assertEquals(MintStepGrade.MIXED, h.lastGrade())
    }

    @Test
    fun freshHost_emptyStateReportsMixedFallback() {
        val h = host()
        assertTrue(h.state() is MintStepState.Idle)
        assertTrue(h.lastResult() == null)
        assertEquals(MintStepGrade.MIXED, h.lastGrade())
    }

    @Test
    fun customSpecThresholds_applyToMembership() {
        // 自定义纯阶下界 0.95：0.97 落纯，0.93 落九，口径随规格走。
        val h = MintStepHost(MintStepSpec(pureAt = 0.95, nineAt = 0.90))
        val pure = (h.dispatch(MintStepAction.Classify(0.97)) as MintStepState.Ready).result
        val nine = (h.dispatch(MintStepAction.Classify(0.93)) as MintStepState.Ready).result
        assertEquals(MintStepGrade.PURE, pure.grade)
        assertEquals(MintStepGrade.NINE, nine.grade)
    }

    @Test
    fun validateLegalFineness_returnsNull() {
        assertEquals(null, host().validate(0.85))
    }

    @Test
    fun validateNegative_returnsS02() {
        assertEquals(MintStepError.E_NEGATIVE, host().validate(-0.2))
    }

    @Test
    fun boundaryFlag_setOnExactThreshold() {
        val result = ready(0.900)
        assertTrue(result.isAtBoundary)
        assertEquals(1, result.ordinal)
    }

    @Test
    fun summarizeCountsGradesAndPicksDominant() {
        val h = host()
        val items = listOf(0.95, 0.92, 0.85, 0.72, 0.60).map {
            (h.dispatch(MintStepAction.Classify(it)) as MintStepState.Ready).result
        }
        val summary = h.summarize(items)
        assertEquals(5, summary.total)
        assertEquals(5, summary.valid)
        assertEquals(0, summary.invalid)
        assertEquals(MintStepGrade.NINE, summary.dominant)
        assertEquals(1.0, summary.validRatio, 1.0e-12)
    }

    @Test
    fun summarizeEmptyBatch_ratioZeroAndDominantMixed() {
        val summary = host().summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.validRatio, 1.0e-12)
        assertEquals(MintStepGrade.MIXED, summary.dominant)
    }

    @Test
    fun neighborLabelsWalkAdjacentGrades() {
        val result = ready(0.85)
        assertEquals("九", result.nextUpLabel)
        assertEquals("七", result.nextDownLabel)
    }

    @Test
    fun accumulatorRecordsValidAndFailSeparately() {
        val accumulator = MintStepStatsAccumulator()
        accumulator.record(ready(0.85))
        accumulator.recordFail(MintStepError.E_NEGATIVE)
        val snapshot = accumulator.snapshot()
        assertEquals(2, snapshot.totalCalls)
        assertEquals(1, snapshot.validCalls)
        assertEquals(1, snapshot.invalidCalls)
        assertEquals("S02", snapshot.lastErrorCode)
    }

    @Test
    fun summarizeMixedBatchCountsInvalidOutOfGradeCounts() {
        val h = host()
        val valid = listOf(0.95, 0.85, 0.72).map {
            (h.dispatch(MintStepAction.Classify(it)) as MintStepState.Ready).result
        }
        val invalid = MintStepResult(
            fineness = -0.1, grade = MintStepGrade.MIXED, bandLabel = "杂",
            lowerBound = 0.0, upperBound = 0.7, marginToUpper = 0.7, marginToLower = -0.1,
            ordinal = 4, isAtBoundary = false, nextUpLabel = "", nextDownLabel = "",
            error = MintStepError.E_NEGATIVE
        )
        val summary = h.summarize(valid + invalid)
        assertEquals(4, summary.total)
        assertEquals(3, summary.valid)
        assertEquals(1, summary.invalid)
        assertEquals(0.75, summary.validRatio, 1.0e-12)
    }
}
