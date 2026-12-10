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
}
