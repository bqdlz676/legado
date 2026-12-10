package io.legado.app.core.host.slipcordstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SlipCordStepHost 单元测试：五阶归列、边界等值归属、零负非数非整数兜底、
 * 幂等、批次归集与主等次。JUnit4。
 */
class SlipCordStepHostTest {

    private val host = SlipCordStepHost()
    private val stats = SlipCordStepStats()

    /** 一枚简归单简。 */
    @Test
    fun oneSlipIsSingle() {
        val r = host.classify(1L)
        assertTrue(r.isValid)
        assertEquals(StepTier.SINGLE, r.tier)
    }

    /** 两枚入册。 */
    @Test
    fun twoSlipsAreCe() {
        assertEquals(StepTier.CE, host.classify(2L).tier)
    }

    /** 边界等值：九枚仍归册，不越入卷。 */
    @Test
    fun nineSlipsRemainCe() {
        val r = host.classify(9L)
        assertEquals(StepTier.CE, r.tier)
        assertEquals(9L, r.upperBound)
    }

    /** 边界等值：十枚归卷。 */
    @Test
    fun tenSlipsAreJuan() {
        val r = host.classify(10L)
        assertEquals(StepTier.JUAN, r.tier)
        assertEquals(10L, r.lowerBound)
    }

    /** 九十九枚仍归卷。 */
    @Test
    fun ninetyNineSlipsRemainJuan() {
        assertEquals(StepTier.JUAN, host.classify(99L).tier)
    }

    /** 一百枚归帙。 */
    @Test
    fun hundredSlipsAreZhi() {
        assertEquals(StepTier.ZHI, host.classify(100L).tier)
    }

    /** 九百九十九枚仍归帙。 */
    @Test
    fun nineHundredNinetyNineRemainZhi() {
        assertEquals(StepTier.ZHI, host.classify(999L).tier)
    }

    /** 一千枚归箧。 */
    @Test
    fun thousandSlipsAreQie() {
        assertEquals(StepTier.QIE, host.classify(1000L).tier)
    }

    /** 远超千枚仍归箧，不另设高阶。 */
    @Test
    fun fiveThousandSlipsAreQie() {
        assertEquals(StepTier.QIE, host.classify(5000L).tier)
    }

    /** 零枚：无简可编，判零。 */
    @Test
    fun zeroSlipsInvalid() {
        val r = host.classify(0L)
        assertFalse(r.isValid)
        assertEquals(StepCode.ZERO, r.errorCode)
        assertNull(r.tier)
    }

    /** 负枚：判负。 */
    @Test
    fun negativeSlipsInvalid() {
        val r = host.classify(-3L)
        assertFalse(r.isValid)
        assertEquals(StepCode.NEGATIVE, r.errorCode)
    }

    /** NaN：原始实数入口判非数，不崩。 */
    @Test
    fun nanRawInvalid() {
        val r = host.classifyRaw(Double.NaN)
        assertFalse(r.isValid)
        assertEquals(StepCode.NOT_A_NUMBER, r.errorCode)
    }

    /** 非整枚：拒绝凑阶。 */
    @Test
    fun nonIntegerRawInvalid() {
        val r = host.classifyRaw(12.5)
        assertFalse(r.isValid)
        assertEquals(StepCode.NON_INTEGER, r.errorCode)
    }

    /** 整枚实数：与整数入口结果一致。 */
    @Test
    fun integerRawMatchesClassify() {
        assertEquals(host.classify(30L), host.classifyRaw(30.0))
    }

    /** 幂等：同一枚数连判两次结果相等。 */
    @Test
    fun classifyIsIdempotent() {
        assertEquals(host.classify(77L), host.classify(77L))
    }

    /** 边界表五阶齐全，区间衔接无空洞。 */
    @Test
    fun boundaryTableCoversFiveTiers() {
        val table = host.boundaryTable()
        assertEquals(5, table.size)
        assertEquals(StepTier.SINGLE, table.first().first)
        assertEquals(StepTier.QIE, table.last().first)
    }

    /** 空批统计：主等次为空，计数全零。 */
    @Test
    fun summarizeEmptyBatch() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertNull(s.dominantTier)
        assertEquals(0, s.dominantCount)
    }

    /** 混批归集：成形入阶，越界单列。 */
    @Test
    fun summarizeMixedBatchTalliesByTier() {
        val results = listOf(
            host.classify(1L),
            host.classify(9L),
            host.classify(100L),
            host.classify(0L)
        )
        val s = stats.summarize(results)
        assertEquals(4, s.total)
        assertEquals(3, s.validCount)
        assertEquals(1, s.invalidCount)
        assertEquals(1, s.byTier[StepTier.CE])
        assertEquals(StepTier.CE, s.dominantTier)
    }

    /** 阶占比：成形为零时记零，不除零。 */
    @Test
    fun tierRatioZeroWhenEmpty() {
        assertEquals(0.0, stats.tierRatio(emptyList(), StepTier.JUAN), 1.0E-9)
    }
}
