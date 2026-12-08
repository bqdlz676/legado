package io.legado.app.core.host.milestonestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 驿铺阶次测试：覆盖五档边界归属、零头里数、超长标注、非法入参与汇总分布。
 * 边界口径：上界含、下界不含；超五十里归五十里档并标超长。
 */
class MilestoneStepHostTest {

    private val host = MilestoneStepHost()

    @Test
    fun fiveLiAssignedTenTier() {
        val model = host.assign(5.0)
        assertTrue(model.isValid())
        assertEquals(MilestoneStepTier.TEN, model.tier)
    }

    @Test
    fun tenBoundaryAssignedTenTier() {
        // 上界含：10.0 里仍归十里档，不进位到二十里档
        val model = host.assign(10.0)
        assertEquals(MilestoneStepTier.TEN, model.tier)
        assertFalse(model.overExtended)
    }

    @Test
    fun tenPointFiveAssignedTwentyTier() {
        val model = host.assign(10.5)
        assertEquals(MilestoneStepTier.TWENTY, model.tier)
    }

    @Test
    fun twentyBoundaryAssignedTwentyTier() {
        val model = host.assign(20.0)
        assertEquals(MilestoneStepTier.TWENTY, model.tier)
    }

    @Test
    fun twentyFiveAssignedThirtyTier() {
        val model = host.assign(25.0)
        assertEquals(MilestoneStepTier.THIRTY, model.tier)
    }

    @Test
    fun thirtyBoundaryAssignedThirtyTier() {
        val model = host.assign(30.0)
        assertEquals(MilestoneStepTier.THIRTY, model.tier)
    }

    @Test
    fun thirtyFiveAssignedFortyTier() {
        val model = host.assign(35.0)
        assertEquals(MilestoneStepTier.FORTY, model.tier)
    }

    @Test
    fun fortyBoundaryAssignedFortyTier() {
        val model = host.assign(40.0)
        assertEquals(MilestoneStepTier.FORTY, model.tier)
    }

    @Test
    fun fortyFiveAssignedFiftyTier() {
        val model = host.assign(45.0)
        assertEquals(MilestoneStepTier.FIFTY, model.tier)
    }

    @Test
    fun fiftyBoundaryAssignedFiftyTier() {
        val model = host.assign(50.0)
        assertEquals(MilestoneStepTier.FIFTY, model.tier)
        assertFalse(model.overExtended)
    }

    @Test
    fun sixtyAssignedFiftyWithOverExtendedFlag() {
        // 超长写死归五十里档：不开第六阶，只置超长标注
        val model = host.assign(60.0)
        assertEquals(MilestoneStepTier.FIFTY, model.tier)
        assertTrue(model.overExtended)
    }

    @Test
    fun zeroDistanceReturnsNonPositiveError() {
        val model = host.assign(0.0)
        assertEquals(MilestoneStepModel.ERROR_NON_POSITIVE, model.errorCode)
        assertFalse(model.isValid())
    }

    @Test
    fun negativeDistanceReturnsNonPositiveError() {
        val model = host.assign(-4.0)
        assertEquals(MilestoneStepModel.ERROR_NON_POSITIVE, model.errorCode)
    }

    @Test
    fun nanDistanceReturnsNumericError() {
        val model = host.assign(Double.NaN)
        assertEquals(MilestoneStepModel.ERROR_NUMERIC, model.errorCode)
    }

    @Test
    fun infiniteDistanceReturnsNumericError() {
        val model = host.assign(Double.POSITIVE_INFINITY)
        assertEquals(MilestoneStepModel.ERROR_NUMERIC, model.errorCode)
    }

    @Test
    fun repeatedAssignIsIdempotent() {
        val first = host.assign(17.0)
        val second = host.assign(17.0)
        assertEquals(first, second)
    }

    @Test
    fun boundariesListHasFiveEntries() {
        assertEquals(5, host.boundaries().size)
        assertEquals(10.0, host.boundaries()[0], 1e-9)
        assertEquals(50.0, host.boundaries()[4], 1e-9)
    }

    @Test
    fun standardBoundaryIsRecognized() {
        assertTrue(host.isStandardBoundary(20.0))
        assertFalse(host.isStandardBoundary(17.0))
        assertFalse(host.isStandardBoundary(Double.NaN))
    }

    @Test
    fun statsCountPerTierAndPickDominant() {
        val models = listOf(
            host.assign(5.0),
            host.assign(9.0),
            host.assign(25.0),
            host.assign(60.0),
            host.assign(0.0)
        )
        val stats = MilestoneStepStats.summarize(models)
        assertEquals(4, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.overExtendedCount)
        assertEquals(2, stats.countOf(MilestoneStepTier.TEN.index))
        assertEquals(1, stats.dominantTierIndex)
    }

    @Test
    fun describeInvalidReportsErrorCode() {
        val model = host.assign(-1.0)
        assertTrue(host.describe(model).startsWith("无效"))
    }

    @Test
    fun emptyBatchSummaryAllZero() {
        val stats = MilestoneStepStats.summarize(emptyList())
        assertEquals(0, stats.validCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0.0, stats.maxDistance, 1e-9)
        assertEquals(0.0, stats.minDistance, 1e-9)
        assertTrue(stats.tierCounts.all { it == 0 })
    }

    @Test
    fun labelOfOutOfRangeReturnsEmpty() {
        assertEquals("", host.labelOf(99))
    }

    @Test
    fun previousAndNextTierWalkAdjacent() {
        val twenty = host.assign(20.0)
        assertEquals(MilestoneStepTier.TEN, host.previousTier(twenty))
        val ten = host.assign(5.0)
        assertEquals(MilestoneStepTier.TWENTY, host.nextTier(ten))
    }

    @Test
    fun nearestBoundaryPicksClosestUpper() {
        assertEquals(20.0, host.nearestBoundary(17.0), 1e-9)
    }

    @Test
    fun standardCountExcludesOverExtended() {
        val models = listOf(host.assign(20.0), host.assign(60.0), host.assign(0.0))
        assertEquals(1, host.standardCount(models))
    }

    @Test
    fun intervalLabelFirstTierStartsAtZero() {
        assertEquals("(0.0, 10.0]", host.intervalLabel(MilestoneStepTier.TEN))
    }
}
