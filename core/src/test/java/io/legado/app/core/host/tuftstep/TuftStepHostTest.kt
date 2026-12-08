package io.legado.app.core.host.tuftstep

import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_NAN
import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_NON_POSITIVE
import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_OK
import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_OUT_OF_RANGE
import io.legado.app.core.host.tuftstep.TuftStepTier.DENSE
import io.legado.app.core.host.tuftstep.TuftStepTier.FULL
import io.legado.app.core.host.tuftstep.TuftStepTier.MEDIUM
import io.legado.app.core.host.tuftstep.TuftStepTier.PLUSH
import io.legado.app.core.host.tuftstep.TuftStepTier.SPARSE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TuftStepHost 单元测试：五阶落阶、四档边界归属（边界归低阶）、
 * 0/负值/NaN/越界、幂等、分布统计。JUnit4。
 */
class TuftStepHostTest {

    private val host = TuftStepHost()
    private val stats = TuftStepStats()

    private fun classify(height: Double) = host.classify(TuftStepInput(height))

    /** 疏绒：低绒高落入第一档。 */
    @Test
    fun sparseTierForLowHeight() {
        val result = classify(2.0)
        assertEquals(ERR_OK, result.errorCode)
        assertEquals(SPARSE.tier, result.tier)
        assertEquals(SPARSE.label, result.tierName)
    }

    /** 中绒：5 到 10 之间。 */
    @Test
    fun mediumTierForMidHeight() {
        val result = classify(7.0)
        assertEquals(MEDIUM.tier, result.tier)
    }

    /** 密绒：10 到 18 之间。 */
    @Test
    fun denseTierForHigherHeight() {
        val result = classify(14.0)
        assertEquals(DENSE.tier, result.tier)
    }

    /** 满绒：18 到 28 之间。 */
    @Test
    fun fullTierForHighHeight() {
        val result = classify(22.0)
        assertEquals(FULL.tier, result.tier)
    }

    /** 堆绒：28 以上。 */
    @Test
    fun plushTierForVeryHighHeight() {
        val result = classify(35.0)
        assertEquals(PLUSH.tier, result.tier)
    }

    /** 边界 5.0 归低阶：疏绒，不归中绒。 */
    @Test
    fun boundaryFiveGoesToSparse() {
        val result = classify(5.0)
        assertEquals(SPARSE.tier, result.tier)
    }

    /** 边界 10.0 归低阶：中绒，不归密绒。 */
    @Test
    fun boundaryTenGoesToMedium() {
        val result = classify(10.0)
        assertEquals(MEDIUM.tier, result.tier)
    }

    /** 边界 18.0 归低阶：密绒，不归满绒。 */
    @Test
    fun boundaryEighteenGoesToDense() {
        val result = classify(18.0)
        assertEquals(DENSE.tier, result.tier)
    }

    /** 边界 28.0 归低阶：满绒，不归堆绒。 */
    @Test
    fun boundaryTwentyEightGoesToFull() {
        val result = classify(28.0)
        assertEquals(FULL.tier, result.tier)
    }

    /** 刚越过 5.0：进入中绒，验证左开右闭区间。 */
    @Test
    fun justAboveFiveGoesToMedium() {
        val result = classify(5.01)
        assertEquals(MEDIUM.tier, result.tier)
    }

    /** 零绒高：判 ERR_NON_POSITIVE。 */
    @Test
    fun zeroHeightReturnsNonPositive() {
        val result = classify(0.0)
        assertEquals(ERR_NON_POSITIVE, result.errorCode)
        assertEquals(0, result.tier)
    }

    /** 负绒高：判 ERR_NON_POSITIVE。 */
    @Test
    fun negativeHeightReturnsNonPositive() {
        val result = classify(-4.0)
        assertEquals(ERR_NON_POSITIVE, result.errorCode)
    }

    /** NaN 绒高：判 ERR_NAN。 */
    @Test
    fun nanHeightReturnsNanCode() {
        val result = classify(Double.NaN)
        assertEquals(ERR_NAN, result.errorCode)
    }

    /** 超上限绒高：判 ERR_OUT_OF_RANGE。 */
    @Test
    fun oversizeHeightReturnsOutOfRange() {
        val result = classify(80.0)
        assertEquals(ERR_OUT_OF_RANGE, result.errorCode)
    }

    /** 合法上限闭端：MAX_HEIGHT_MM=60.0，不大于上限即合法，落堆绒档。 */
    @Test
    fun ceilingHeightSixtyIsValidPlush() {
        val result = classify(60.0)
        assertEquals(ERR_OK, result.errorCode)
        assertEquals(PLUSH.tier, result.tier)
    }

    /** 上限外第一值：60.1 > 60.0 越界，判 ERR_OUT_OF_RANGE，兜底阶位 0。 */
    @Test
    fun oneOverCeilingSixtyOneReturnsOutOfRange() {
        val result = classify(60.1)
        assertEquals(ERR_OUT_OF_RANGE, result.errorCode)
        assertEquals(0, result.tier)
    }

    /** 幂等：同一绒高连判两次，阶位与边界一致。 */
    @Test
    fun classifyIsIdempotent() {
        val first = classify(14.0)
        val second = classify(14.0)
        assertEquals(first.tier, second.tier)
        assertEquals(first.lowerBound, second.lowerBound, 1.0e-12)
        assertEquals(first.upperBound, second.upperBound, 1.0e-12)
    }

    /** 分布统计：多条样本按阶归集，主阶为计数最多者。 */
    @Test
    fun distributionTalliesTiersAndDominant() {
        val inputs = listOf(
            TuftStepInput(2.0),
            TuftStepInput(7.0),
            TuftStepInput(8.0),
            TuftStepInput(22.0),
            TuftStepInput(0.0)
        )
        val dist = stats.summarize(inputs)
        assertEquals(4, dist.validCount)
        assertEquals(1, dist.errorCount)
        assertEquals(1, dist.counts[0])
        assertEquals(2, dist.counts[1])
        assertEquals(MEDIUM.tier, dist.dominantTier)
    }

    /** 1.0 毫米绒高：落在疏绒档，验证单位下界口径合法。 */
    @Test
    fun oneMillimeterGoesSparse() {
        val result = classify(1.0)
        assertEquals(ERR_OK, result.errorCode)
        assertEquals(SPARSE.tier, result.tier)
    }

    /** 空态分布：全零计数，主阶为 0，不抛异常。 */
    @Test
    fun distributionEmptyIsZero() {
        val dist = stats.summarize(emptyList())
        assertEquals(0, dist.validCount)
        assertEquals(0, dist.dominantTier)
        assertTrue(dist.counts.all { it == 0 })
    }

    /** 边界列表与在册四档一致；序号越界回 -1。 */
    @Test
    fun boundariesAndBoundaryAt() {
        assertEquals(listOf(5.0, 10.0, 18.0, 28.0), host.boundaries())
        assertEquals(5.0, host.boundaryAt(0), 1e-9)
        assertEquals(-1.0, host.boundaryAt(4), 1e-9)
    }

    /** 有效阶位返回工艺说明；越界阶位回兜底文案。 */
    @Test
    fun describeTierFallsBackWhenUnknown() {
        assertEquals(DENSE.blurb, host.describeTier(DENSE.tier))
        assertEquals("无有效绒高", host.describeTier(99))
    }

    /** 先后比较：前小后大返回 -1，相等 1，非法回 0。 */
    @Test
    fun compareHeightsOrderAndInvalid() {
        assertEquals(-1, host.compareHeights(2.0, 7.0))
        assertEquals(1, host.compareHeights(7.0, 2.0))
        assertEquals(0, host.compareHeights(2.0, 2.0))
        assertEquals(0, host.compareHeights(Double.NaN, 7.0))
    }

    /** 档名按阶位排列，分档总数固定为五。 */
    @Test
    fun tierLabelsAndTierCount() {
        assertEquals(listOf("疏绒", "中绒", "密绒", "满绒", "堆绒"), host.tierLabels())
        assertEquals(5, host.tierCount())
    }

    /** 阶位号 1..5 有效，兜底 0 与越界 6 无效。 */
    @Test
    fun isValidTierRange() {
        assertTrue(host.isValidTier(1))
        assertFalse(host.isValidTier(0))
        assertFalse(host.isValidTier(6))
    }

    /** 边界刻度文字依次为 “≤边界值”。 */
    @Test
    fun boundaryLabelsFormat() {
        assertEquals(listOf("≤5.0", "≤10.0", "≤18.0", "≤28.0"), host.boundaryLabels())
    }

    /** 有效绒高拼档名与区间；非法绒高回兜底档名。 */
    @Test
    fun describeHeightValidAndFallback() {
        assertTrue(host.describeHeight(7.0).contains(MEDIUM.label))
        assertEquals("未入阶", host.describeHeight(0.0))
    }

    /** 阶差后减前；任一条为兜底阶位回 0。 */
    @Test
    fun tierDifferenceSecondMinusFirst() {
        val low = classify(7.0)
        val high = classify(22.0)
        assertEquals(2, host.tierDifference(low, high))
        val invalid = classify(0.0)
        assertEquals(0, host.tierDifference(low, invalid))
    }

    /** 距最近边界距离：压线为 0，非法回 -1。 */
    @Test
    fun nearestBoundaryDistanceZeroAndInvalid() {
        assertEquals(0.0, host.nearestBoundaryDistance(5.0), 1e-9)
        assertEquals(-1.0, host.nearestBoundaryDistance(0.0), 1e-9)
    }

    /** 临界带宽内判贴近，带外判不贴近。 */
    @Test
    fun adjacentToBoundaryBand() {
        assertTrue(host.isAdjacentToBoundary(5.0))
        assertFalse(host.isAdjacentToBoundary(14.0))
    }

    // 特殊值：validate 顺序 NaN → 非正 → 越界（Host:49-54）。
    // 手算：+∞ 不 NaN、非非正，`>MAX_HEIGHT_MM(60.0)` 成立 → ERR_OUT_OF_RANGE，不被静默夹紧；
    // -∞ 命中 `<=0.0` → ERR_NON_POSITIVE。
    @Test
    fun `正负无穷分别落越界与非正`() {
        assertEquals(ERR_OUT_OF_RANGE, classify(Double.POSITIVE_INFINITY).errorCode)
        assertEquals(ERR_NON_POSITIVE, classify(Double.NEGATIVE_INFINITY).errorCode)
    }

    // 临界带宽闭端：判定 `distance <= ADJACENT_BAND_MM(0.5)`（Host:170），含端点；
    // 手算：5.5 距边界 5.0 恰为 0.5 → 判贴近；5.51 距 5.0 为 0.51 > 0.5 → 不贴近。
    @Test
    fun `临界带宽闭端零点五内判贴近`() {
        assertTrue(host.isAdjacentToBoundary(5.5))
        assertFalse(host.isAdjacentToBoundary(5.51))
    }
}
