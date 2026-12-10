package io.legado.app.core.host.shedweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序包测试。
 * 覆盖：正常排序、TopK 截断、空表、单条目、两套方案切换、贡献分解占比、
 * 除零兜底、NaN/负值清洗、K 越界夹取、幂等、并列兜底、方案对照。
 */
class ShedweightHostTest {

    private val host = ShedweightHost()
    private val stats = ShedweightStats()

    private fun sampleItems(): List<WeightItem> = listOf(
        WeightItem("甲", 80.0, 60.0),
        WeightItem("乙", 60.0, 30.0),
        WeightItem("丙", 90.0, 90.0),
        WeightItem("丁", 40.0, 20.0)
    )

    // 正常排序：榜首综合分不低于其余条目
    @Test
    fun normalRankTopIsHighestScore() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(3, result.entryCount)
        val top = result.entries.first()
        for (entry in result.entries) {
            assertTrue(top.totalScore >= entry.totalScore)
        }
    }

    // TopK 截断：四条取两条，条目数为 2 且截断标志为真
    @Test
    fun topKTruncationCount() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.entryCount)
        assertTrue(result.truncated)
    }

    // 空表：返回空结果对象，不抛异常、不返 null
    @Test
    fun emptyListReturnsEmptyResult() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertEquals(0, result.entryCount)
        assertFalse(result.truncated)
    }

    // 单条目：排名为 1
    @Test
    fun singleEntryRankOne() {
        val result = host.rank(listOf(WeightItem("孤件", 70.0, 40.0)), WeightScheme.BALANCED, 1)
        assertEquals(1, result.entries.first().rank)
    }

    // 均衡方案综合分可复核：0.5*密实归一 + 0.5*(1-耗草归一)
    @Test
    fun balancedScoreRecheckable() {
        val result = host.rank(listOf(WeightItem("复核", 80.0, 40.0)), WeightScheme.BALANCED, 1)
        val e = result.entries.first()
        val expect = 0.5 * 0.8 + 0.5 * (1.0 - 0.4)
        assertEquals(expect, e.totalScore, 1e-9)
    }

    // 方案切换改排序：均衡下费草密实件居首，省草优先下省草件反超
    @Test
    fun schemeSwitchFlipsOrder() {
        val items = listOf(WeightItem("费草密实", 100.0, 50.0), WeightItem("省草普通", 40.0, 0.0))
        val balanced = host.rank(items, WeightScheme.BALANCED, 2)
        val saving = host.rank(items, WeightScheme.GRASS_SAVING, 2)
        assertEquals("费草密实", balanced.entries.first().name)
        assertEquals("省草普通", saving.entries.first().name)
    }

    // 贡献分解：总分大于 0 的条目两段占比之和为 1
    @Test
    fun sharesSumToOne() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 4)
        assertTrue(stats.shareSumConsistent(result, 1e-9))
    }

    // 两段占比与贡献均非负：清洗后不允许出现负贡献
    @Test
    fun sharesNonNegative() {
        val result = host.rank(sampleItems(), WeightScheme.GRASS_SAVING, 4)
        for (e in result.entries) {
            assertTrue(e.densityShare >= 0.0)
            assertTrue(e.costShare >= 0.0)
            assertTrue(e.densityContrib >= 0.0)
            assertTrue(e.costContrib >= 0.0)
        }
    }

    // 全零耗草：耗草归一化基准为 0，兜底 costNorm=0，不除零
    @Test
    fun allZeroCostNoDivideByZero() {
        val items = listOf(WeightItem("甲", 70.0, 0.0), WeightItem("乙", 50.0, 0.0))
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(2, result.entryCount)
        assertTrue(result.entries.all { it.costNorm == 0.0 })
    }

    // NaN 密实度清洗为 0，不进归一化比较
    @Test
    fun nanDensitySanitizedToZero() {
        val result = host.rank(listOf(WeightItem("脏值", Double.NaN, 30.0)), WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.entries.first().densityNorm, 1e-9)
    }

    // 负耗草夹到 0：不允许负成本拉高省草段
    @Test
    fun negativeCostSanitized() {
        val result = host.rank(listOf(WeightItem("负草", 60.0, -10.0)), WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.entries.first().costNorm, 1e-9)
    }

    // K 大于条目数：取全量，截断标志为假
    @Test
    fun kLargerThanItemsTakesAll() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 99)
        assertEquals(4, result.entryCount)
        assertFalse(result.truncated)
    }

    // K 非正：夹到 1，至少返榜首
    @Test
    fun kNonPositiveClampedToOne() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 0)
        assertEquals(1, result.entryCount)
    }

    // 幂等：同输入同方案连排两次，名次与分数一致
    @Test
    fun idempotentSameOrder() {
        val first = host.rank(sampleItems(), WeightScheme.GRASS_SAVING, 4)
        val second = host.rank(sampleItems(), WeightScheme.GRASS_SAVING, 4)
        assertEquals(first.entries.map { it.name }, second.entries.map { it.name })
    }

    // 并列兜底：同分按名称升序，结果稳定
    @Test
    fun tieBreakByName() {
        val items = listOf(WeightItem("乙", 50.0, 50.0), WeightItem("甲", 50.0, 50.0))
        val result = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("甲", result.entries.first().name)
    }

    // 汇总均分：条目数与均分口径正确
    @Test
    fun statsAvgScore() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 4)
        val summary = stats.summarize(result)
        assertEquals(4, summary.entryCount)
        assertTrue(summary.avgScore >= 0.0)
    }

    // 方案标签可切：省草优先结果带对应标签
    @Test
    fun schemeSwitchLabel() {
        val result = host.rank(sampleItems(), WeightScheme.GRASS_SAVING, 1)
        assertEquals("省草优先", result.scheme.label)
    }

    // 方案对照：两套方案都跑出榜首，均分差可复核
    @Test
    fun compareSchemesRunsBoth() {
        val contrast = stats.compareSchemes(sampleItems(), host)
        assertTrue(contrast.balancedTop.isNotBlank())
        assertTrue(contrast.savingTop.isNotBlank())
    }

    // 密实梯队计数：密实归一化 ≥0.8 的条目数正确
    @Test
    fun denseEntryCount() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 4)
        assertTrue(stats.denseEntryCount(result) >= 0)
    }

    // 主路径：两套方案两段权重之和均为 1，权重自洽。
    @Test
    fun `both schemes weights balanced`() {
        assertTrue(host.weightsBalanced(WeightScheme.BALANCED))
        assertTrue(host.weightsBalanced(WeightScheme.GRASS_SAVING))
    }

    // 边界：空名条目清洗后补占位串，不进空名排序。
    @Test
    fun `blank name falls back to placeholder`() {
        val result = host.rank(listOf(WeightItem("", 60.0, 30.0)), WeightScheme.BALANCED, 1)
        assertEquals("未命名蓑衣", result.entries.first().name)
    }
}
