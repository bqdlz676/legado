package io.legado.app.core.host.soysaucestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发酵分阶测试：五阶正例、糖/酸边界等值归属、高酸降级、非法入参、幂等、空态齐套。
 * 边界归属写死在断言里：等值归高阶，改动阶梯必须同步改测试。
 */
class SoySauceStepHostTest {

    private val host = SoySauceStepHost()

    @Test
    fun lowSugar_makingKoji() {
        val decision = host.decide(StepSample(3.0, 0.2))
        assertEquals(StepStage.MAKING_KOJI, decision.stage)
        assertEquals(SugarTier.SUGAR_T1, decision.sugarTier)
        assertEquals(AcidTier.ACID_T1, decision.acidTier)
    }

    @Test
    fun midLow_saccharification() {
        val decision = host.decide(StepSample(10.0, 0.8))
        assertEquals(StepStage.SACCHARIFICATION, decision.stage)
        assertEquals(SugarTier.SUGAR_T2, decision.sugarTier)
        assertEquals(AcidTier.ACID_T2, decision.acidTier)
    }

    @Test
    fun mid_alcoholization() {
        val decision = host.decide(StepSample(18.0, 1.0))
        assertEquals(StepStage.ALCOHOLIZATION, decision.stage)
    }

    @Test
    fun midHigh_esterification() {
        val decision = host.decide(StepSample(25.0, 1.0))
        assertEquals(StepStage.ESTERIFICATION, decision.stage)
    }

    @Test
    fun high_aging() {
        val decision = host.decide(StepSample(30.0, 1.0))
        assertEquals(StepStage.AGING, decision.stage)
    }

    @Test
    fun boundaryEight_inclusiveHigh() {
        val decision = host.decide(StepSample(8.0, 0.2))
        assertEquals(StepStage.SACCHARIFICATION, decision.stage)
        assertTrue(decision.boundaryHit)
    }

    @Test
    fun boundarySixteen_inclusiveHigh() {
        val decision = host.decide(StepSample(16.0, 0.2))
        assertEquals(StepStage.ALCOHOLIZATION, decision.stage)
        assertTrue(decision.boundaryHit)
    }

    @Test
    fun boundaryTwentyTwo_inclusiveHigh() {
        val decision = host.decide(StepSample(22.0, 0.2))
        assertEquals(StepStage.ESTERIFICATION, decision.stage)
        assertTrue(decision.boundaryHit)
    }

    @Test
    fun boundaryTwentyEight_inclusiveHigh() {
        val decision = host.decide(StepSample(28.0, 0.2))
        assertEquals(StepStage.AGING, decision.stage)
        assertTrue(decision.boundaryHit)
    }

    @Test
    fun acidBoundaryHalf_inclusiveHigh() {
        val decision = host.decide(StepSample(3.0, 0.5))
        assertEquals(AcidTier.ACID_T2, decision.acidTier)
        assertTrue(decision.boundaryHit)
    }

    @Test
    fun acidBoundaryOnePointFive_inclusiveHigh() {
        val decision = host.decide(StepSample(3.0, 1.5))
        assertEquals(AcidTier.ACID_T3, decision.acidTier)
        assertTrue(decision.boundaryHit)
    }

    @Test
    fun acidBoundaryThree_inclusiveHighAndDemoted() {
        val decision = host.decide(StepSample(3.0, 3.0))
        assertEquals(AcidTier.ACID_T4, decision.acidTier)
        assertTrue(decision.demotedByAcid)
    }

    @Test
    fun highAcid_demotesOneStage() {
        val decision = host.decide(StepSample(28.0, 3.5))
        assertEquals(StepStage.ESTERIFICATION, decision.stage)
        assertTrue(decision.demotedByAcid)
    }

    @Test
    fun sugarNaN_returnsNonFinite() {
        val decision = host.decide(StepSample(Double.NaN, 1.0))
        assertEquals(StepErrorCode.NON_FINITE, decision.errorCode)
        assertEquals(StepStage.UNSPECIFIED, decision.stage)
    }

    @Test
    fun negativeSugar_returnsSugarInvalid() {
        val decision = host.decide(StepSample(-1.0, 1.0))
        assertEquals(StepErrorCode.SUGAR_INVALID, decision.errorCode)
    }

    @Test
    fun negativeAcid_returnsAcidInvalid() {
        val decision = host.decide(StepSample(10.0, -0.2))
        assertEquals(StepErrorCode.ACID_INVALID, decision.errorCode)
    }

    @Test
    fun decide_isIdempotent() {
        val sample = StepSample(18.0, 1.0)
        assertEquals(host.decide(sample), host.decide(sample))
    }

    @Test
    fun nonBoundaryValue_boundaryHitFalse() {
        val decision = host.decide(StepSample(8.5, 0.7))
        assertFalse(decision.boundaryHit)
    }

    @Test
    fun statsEmpty_isAllZero() {
        assertEquals(0, SoySauceStepStats.Empty.decisions)
        assertEquals(0, SoySauceStepStats.Empty.okCount)
        assertEquals(0, SoySauceStepStats.Empty.demotedCount)
        assertEquals(0, SoySauceStepStats.Empty.agingCount)
    }

    @Test
    fun statsApply_aggregatesDemotedAndAging() {
        val aging = host.decide(StepSample(30.0, 1.0))
        val demoted = host.decide(StepSample(28.0, 3.5))
        val stats = SoySauceStepStats.Empty.apply(aging).apply(demoted)
        assertEquals(2, stats.decisions)
        assertEquals(2, stats.okCount)
        assertEquals(1, stats.demotedCount)
        assertEquals(1, stats.agingCount)
    }

    @Test
    fun transition_advancedWhenSugarRises() {
        val transition = host.transition(StepSample(3.0, 0.2), StepSample(18.0, 1.0))
        assertEquals(StepTrend.ADVANCED, transition.trend)
        assertEquals(2, transition.stageGap)
    }

    @Test
    fun transition_retreatedWhenAcidHigh() {
        val transition = host.transition(StepSample(30.0, 1.0), StepSample(28.0, 3.5))
        assertEquals(StepTrend.RETREATED, transition.trend)
        assertEquals(-1, transition.stageGap)
    }

    @Test
    fun nextStage_chainsTowardAging() {
        val first = host.decide(StepSample(3.0, 0.2))
        assertEquals(StepStage.SACCHARIFICATION, first.nextStage)
        val aging = host.decide(StepSample(30.0, 1.0))
        assertEquals(StepStage.AGING, aging.nextStage)
    }

    @Test
    fun stageLabel_matchesStage() {
        val decision = host.decide(StepSample(18.0, 1.0))
        assertEquals("酒化", decision.stageLabel)
    }

    // 主路径：糖度 0.0 为非负下限等号合法，落制曲阶，错误码 OK。
    @Test
    fun sugarZeroLowerBoundValid() {
        val decision = host.decide(StepSample(0.0, 0.2))
        assertEquals(StepStage.MAKING_KOJI, decision.stage)
        assertEquals(SugarTier.SUGAR_T1, decision.sugarTier)
        assertEquals(StepErrorCode.OK, decision.errorCode)
    }

    // 边界：酸度 0.0 为非负下限等号合法，酸档 T1，不触发降级。
    @Test
    fun acidZeroLowerBoundValid() {
        val decision = host.decide(StepSample(10.0, 0.0))
        assertEquals(AcidTier.ACID_T1, decision.acidTier)
        assertFalse(decision.demotedByAcid)
        assertEquals(StepErrorCode.OK, decision.errorCode)
    }
}
