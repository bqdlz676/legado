package io.legado.app.core.host.quenchtankstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锻淬分阶测试（JUnit4）。
 * 覆盖：五阶落位、四个边界归属（归高阶）、边界侧标记、NaN/负值/超上限兜底、
 * 幂等、批量计数、阶序递进、回炉判定。
 */
class QuenchStageHostTest {

    private val host = QuenchStageHost()
    private val stats = QuenchStageStats()

    private fun sample(carbon: Double) = CarbonSample(carbon)

    @Test
    fun `低碳含量归入冶炼档`() {
        val result = host.classify(sample(0.10))
        assertEquals(QuenchStage.SMELT, result.stage)
    }

    @Test
    fun `恰在冶炼上界归入反复锻打档`() {
        val result = host.classify(sample(StageBounds.UPPER_SMELT))
        assertEquals(QuenchStage.FOLD_FORGE, result.stage)
        assertEquals(BoundarySide.ON_BOUNDARY, result.side)
    }

    @Test
    fun `中低碳含量归入反复锻打档`() {
        val result = host.classify(sample(0.20))
        assertEquals(QuenchStage.FOLD_FORGE, result.stage)
    }

    @Test
    fun `恰在锻打上界归入成型档`() {
        val result = host.classify(sample(StageBounds.UPPER_FOLD_FORGE))
        assertEquals(QuenchStage.SHAPE, result.stage)
        assertEquals(BoundarySide.ON_BOUNDARY, result.side)
    }

    @Test
    fun `中碳含量归入成型档`() {
        val result = host.classify(sample(0.45))
        assertEquals(QuenchStage.SHAPE, result.stage)
    }

    @Test
    fun `恰在成型上界归入淬火档`() {
        val result = host.classify(sample(StageBounds.UPPER_SHAPE))
        assertEquals(QuenchStage.QUENCH, result.stage)
        assertEquals(BoundarySide.ON_BOUNDARY, result.side)
    }

    @Test
    fun `较高碳含量归入淬火档`() {
        val result = host.classify(sample(0.70))
        assertEquals(QuenchStage.QUENCH, result.stage)
    }

    @Test
    fun `恰在淬火上界归入回火档`() {
        val result = host.classify(sample(StageBounds.UPPER_QUENCH))
        assertEquals(QuenchStage.TEMPER, result.stage)
        assertEquals(BoundarySide.ON_BOUNDARY, result.side)
    }

    @Test
    fun `高碳含量归入回火档`() {
        val result = host.classify(sample(1.00))
        assertEquals(QuenchStage.TEMPER, result.stage)
    }

    @Test
    fun `零碳含量归入冶炼档`() {
        val result = host.classify(sample(0.0))
        assertEquals(QuenchStage.SMELT, result.stage)
    }

    @Test
    fun `NaN 兜底回冶炼档且不抛异常`() {
        val result = host.classify(sample(Double.NaN))
        assertEquals(QuenchStage.SMELT, result.stage)
        assertNotNull(result.reason)
    }

    @Test
    fun `负碳含量兜底回冶炼档`() {
        val result = host.classify(sample(-0.2))
        assertEquals(QuenchStage.SMELT, result.stage)
    }

    @Test
    fun `超上限碳含量收口回火档`() {
        val result = host.classify(sample(3.0))
        assertEquals(QuenchStage.TEMPER, result.stage)
    }

    @Test
    fun `碳含量上界闭端二点五仍落正常回火档`() {
        // MAX_CARBON=2.5 为闭端：恰等于不触发 >2.5 兜底，走正常落阶，>=0.85 归回火档。
        val result = host.classify(sample(StageBounds.MAX_CARBON))
        assertEquals(QuenchStage.TEMPER, result.stage)
        assertEquals(BoundarySide.ABOVE, result.side)
    }

    @Test
    fun `紧邻碳含量上界外第一值走超上限兜底`() {
        // 2.5001 > 2.5 越出闭区间，按超上限收口回火档，侧记 ABOVE。
        val result = host.classify(sample(2.5001))
        assertEquals(QuenchStage.TEMPER, result.stage)
        assertEquals(BoundarySide.ABOVE, result.side)
    }

    @Test
    fun `紧邻碳含量下界外第一值回冶炼兜底`() {
        // MIN_CARBON=0.0 为闭端；-0.0001 < 0.0 越出下界，负值兜底回冶炼档。
        val result = host.classify(sample(-0.0001))
        assertEquals(QuenchStage.SMELT, result.stage)
    }

    @Test
    fun `碳含量粗分档阶界归属`() {
        // tierOf：0.30 不属低碳（<0.30 不成立）归中碳；0.60 不属中碳（<0.60 不成立）归高碳。
        assertEquals(CarbonTier.MEDIUM, host.tierOf(StageBounds.UPPER_FOLD_FORGE))
        assertEquals(CarbonTier.HIGH, host.tierOf(StageBounds.UPPER_SHAPE))
    }

    @Test
    fun `同一碳含量两次判定一致幂等`() {
        val first = host.classify(sample(0.45))
        val second = host.classify(sample(0.45))
        assertEquals(first.stage, second.stage)
        assertEquals(first.side, second.side)
    }

    @Test
    fun `批量统计各阶计数正确`() {
        val samples = listOf(
            sample(0.10), sample(0.20), sample(0.45), sample(0.70), sample(1.00)
        )
        val results = host.classifyAll(samples)
        val summary = stats.summarize(results, samples)
        assertEquals(5, summary.totalCount)
        assertEquals(1, summary.countsByStage[QuenchStage.SMELT])
        assertEquals(1, summary.countsByStage[QuenchStage.FOLD_FORGE])
        assertEquals(1, summary.countsByStage[QuenchStage.SHAPE])
        assertEquals(1, summary.countsByStage[QuenchStage.QUENCH])
        assertEquals(1, summary.countsByStage[QuenchStage.TEMPER])
    }

    @Test
    fun `边界命中数被单独统计`() {
        val results = host.classifyAll(
            listOf(sample(0.15), sample(0.30), sample(0.45))
        )
        val summary = stats.summarize(results, listOf(sample(0.15), sample(0.30), sample(0.45)))
        assertEquals(2, summary.boundaryHits)
    }

    @Test
    fun `各阶段标签非空`() {
        enumValues<QuenchStage>().forEach {
            assertTrue(it.label.isNotBlank())
        }
    }

    @Test
    fun `阶序递进依次进入下一阶`() {
        assertEquals(QuenchStage.FOLD_FORGE, host.nextStage(QuenchStage.SMELT))
        assertEquals(QuenchStage.TEMPER, host.nextStage(QuenchStage.QUENCH))
        assertEquals(QuenchStage.TEMPER, host.nextStage(QuenchStage.TEMPER))
    }

    @Test
    fun `低阶允许回炉高阶不允许`() {
        assertTrue(host.canReforge(QuenchStage.SMELT))
        assertTrue(host.canReforge(QuenchStage.FOLD_FORGE))
        assertFalse(host.canReforge(QuenchStage.QUENCH))
        assertFalse(host.canReforge(QuenchStage.TEMPER))
    }

    @Test
    fun `高阶占比统计正确`() {
        val results = host.classifyAll(
            listOf(sample(0.10), sample(0.70), sample(1.00))
        )
        assertEquals(2.0 / 3.0, stats.advancedStageRatio(results), 1e-6)
    }

    @Test
    fun `profile transitions tier`() {
        val smelt = host.profileFor(QuenchStage.SMELT)
        assertEquals(1200, smelt.minTempC)
        assertEquals(1400, smelt.maxTempC)
        assertEquals(4.0, smelt.referenceHours, 1e-9)
        assertEquals(5, host.allProfiles().size)
        assertEquals(4, host.transitions().size)

        assertEquals(CarbonTier.LOW, host.tierOf(0.10))
        assertEquals(CarbonTier.MEDIUM, host.tierOf(0.45))
        assertEquals(CarbonTier.HIGH, host.tierOf(1.00))
        assertEquals(CarbonTier.LOW, host.tierOf(Double.NaN))
    }

    @Test
    fun `distance final describe`() {
        assertEquals(4, host.stageDistance(QuenchStage.SMELT, QuenchStage.TEMPER))
        assertTrue(host.isFinalStage(QuenchStage.TEMPER))
        assertFalse(host.isFinalStage(QuenchStage.QUENCH))
        assertTrue(host.describe(host.classify(sample(0.10))).contains("冶炼"))
        assertEquals(QuenchStage.SHAPE.ordinal, QuenchStage.SHAPE.ordinalIndex())
    }
}
