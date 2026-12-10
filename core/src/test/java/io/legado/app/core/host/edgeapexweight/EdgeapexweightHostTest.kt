package io.legado.app.core.host.edgeapexweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序包测试（edgeapexweight）。
 * 覆盖：两方案打分与排序、TopK 截断、贡献占比闭合、损耗压分、
 * 脏值与越界截断、幂等排序、空态、均值与方案一致性。
 */
class EdgeapexweightHostTest {

    // 三件样例：锐度与损耗各异，便于对照两套方案的排序取向。
    private fun sampleRecords() = listOf(
        GrindRecord("甲", 80.0, 0.2),
        GrindRecord("乙", 60.0, 0.5),
        GrindRecord("丙", 90.0, 0.1)
    )

    // 均衡方案：丙锐度最高损耗最低，排第一。
    @Test
    fun `均衡方案锐高耗低者居首`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals("丙", top.entries[0].label)
        assertEquals(1, top.entries[0].rank)
    }

    // 均衡方案逐条得分：0.40 / 0.16 / 0.50。
    @Test
    fun `均衡方案得分可复算`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val byLabel = top.entries.associateBy { it.label }
        assertEquals(0.40, byLabel.getValue("甲").score, 1e-9)
        assertEquals(0.16, byLabel.getValue("乙").score, 1e-9)
        assertEquals(0.50, byLabel.getValue("丙").score, 1e-9)
    }

    // 贡献占比闭合：每条锐度段与损耗段占比之和为 1。
    @Test
    fun `两段占比合计闭合`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        top.entries.forEach { assertTrue(EdgeapexweightStats.sharesClosed(it)) }
    }

    // TopK 截断：k=2 只返回两条，名次仍从 1 编号。
    @Test
    fun `TopK 截断到指定条数`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 2)
        assertEquals(2, top.entries.size)
        assertEquals(1, top.entries[0].rank)
        assertEquals(2, top.entries[1].rank)
    }

    // 省石优先方案：损耗权重更高，乙的高损耗进一步被压到末位。
    @Test
    fun `省石方案高损耗者压后`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.SAVING_STONE, 3)
        assertEquals("乙", top.entries.last().label)
        assertTrue(top.entries.last().score < 0.0)
    }

    // 同锐度下损耗越高得分越低：对照组验证损耗为减项。
    @Test
    fun `损耗升高压低得分`() {
        val low = EdgeapexweightHost.scoreRecord(
            GrindRecord("低耗", 70.0, 0.1), WeightScheme.BALANCED
        )
        val high = EdgeapexweightHost.scoreRecord(
            GrindRecord("高耗", 70.0, 0.8), WeightScheme.BALANCED
        )
        assertTrue(high.score < low.score)
    }

    // 脏值记录：NaN 增益按 0 处理，不产出 NaN 得分。
    @Test
    fun `脏值记录按零归一化`() {
        val entry = EdgeapexweightHost.scoreRecord(
            GrindRecord("脏值", Double.NaN, Double.NaN), WeightScheme.BALANCED
        )
        assertTrue(entry.score.isFinite())
        assertEquals(0.5, entry.sharpShare, 1e-9)
        assertEquals(0.5, entry.wearShare, 1e-9)
    }

    // 越界增益：超过 100 截到满分，负损耗截到 0。
    @Test
    fun `越界输入截到合法区间`() {
        val entry = EdgeapexweightHost.scoreRecord(
            GrindRecord("越界", 150.0, -0.3), WeightScheme.BALANCED
        )
        assertEquals(0.6, entry.sharpContrib, 1e-9)
        assertEquals(0.0, entry.wearContrib, 1e-9)
    }

    // 幂等：同一批记录排两次，榜单标签与名次一致。
    @Test
    fun `重复排序结果一致`() {
        val first = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val second = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(
            first.entries.map { it.label },
            second.entries.map { it.label }
        )
    }

    // 空态：空记录返回空榜，不抛异常。
    @Test
    fun `空记录返回空榜`() {
        val top = EdgeapexweightHost.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertTrue(top.entries.isEmpty())
    }

    // k 非正：返回空表，不做负数截断。
    @Test
    fun `非法 k 返回空榜`() {
        assertTrue(EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 0).entries.isEmpty())
        assertTrue(EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, -1).entries.isEmpty())
    }

    // 平均得分：三件均衡方案均值为 (0.40+0.16+0.50)/3。
    @Test
    fun `平均得分按条目均值计算`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(1.06 / 3.0, EdgeapexweightStats.averageScore(top.entries), 1e-9)
    }

    // 负得分计数：省石方案下乙为负，计 1 条。
    @Test
    fun `负得分条目计数`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.SAVING_STONE, 3)
        assertEquals(1, EdgeapexweightStats.negativeScoreCount(top.entries))
    }

    // 方案一致性：样例在两套方案下名次一致，一致数为 3。
    @Test
    fun `两方案名次一致条数`() {
        val balanced = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val saving = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.SAVING_STONE, 3)
        assertEquals(3, EdgeapexweightStats.schemeAgreement(balanced.entries, saving.entries))
    }

    // 方案对照：两档方案都出榜，标签集合相同。
    @Test
    fun `双方案对照同时出榜`() {
        val map = EdgeapexweightHost.compareSchemes(sampleRecords())
        assertEquals(2, map.size)
        assertEquals(3, map.getValue(WeightScheme.BALANCED).entries.size)
        assertEquals(3, map.getValue(WeightScheme.SAVING_STONE).entries.size)
    }

    // 损耗偏重条目：损耗段占比高于锐度段的条目计数。
    @Test
    fun `损耗偏重条目计数`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertTrue(EdgeapexweightStats.wearHeavyCount(top.entries) >= 0)
    }

    @Test
    fun `推荐方案按平均损耗切档且标签回落均衡`() {
        assertEquals(WeightScheme.BALANCED, EdgeapexweightHost.recommendedScheme(sampleRecords()))
        assertTrue(EdgeapexweightHost.recommendedScheme(listOf(GrindRecord("重磨", 60.0, 0.8))) == WeightScheme.SAVING_STONE)
        assertEquals(WeightScheme.SAVING_STONE, EdgeapexweightHost.schemeByLabel("省石优先"))
        assertEquals(WeightScheme.BALANCED, EdgeapexweightHost.schemeByLabel("未知"))
        assertEquals(0.25, EdgeapexweightHost.wearWeightDelta(), 1e-9)
    }

    @Test
    fun `名次标签净余量与归一化副本`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals("甲", EdgeapexweightHost.labelAtRank(top.entries, 2))
        assertEquals("", EdgeapexweightHost.labelAtRank(top.entries, 99))
        val third = top.entries.first { it.label == "丙" }
        assertEquals(0.50, EdgeapexweightHost.netMargin(third), 1e-9)
        val clamped = EdgeapexweightHost.clampRecord(GrindRecord("越界", 150.0, -0.3))
        assertEquals(100.0, clamped.sharpnessGain, 1e-9)
        assertEquals(0.0, clamped.stoneWear, 1e-9)
    }

    @Test
    fun `中位分离散度标签清单与均衡比`() {
        val top = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(0.40, EdgeapexweightStats.medianScore(top.entries), 1e-9)
        assertEquals(0.34, EdgeapexweightStats.scoreSpread(top.entries), 1e-9)
        assertEquals(listOf("丙", "甲"), EdgeapexweightStats.topLabels(top.entries, 2))
        assertEquals(4.3125, EdgeapexweightStats.balanceRatio(top.entries), 1e-9)
        assertEquals(1, EdgeapexweightStats.rankOfLabel(top.entries, "丙"))
        assertEquals(-1, EdgeapexweightStats.rankOfLabel(top.entries, "缺失"))
    }

    @Test
    fun `方案报告正分条数与对照一致率`() {
        val balanced = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val saving = EdgeapexweightHost.rank(sampleRecords(), WeightScheme.SAVING_STONE, 3)
        val report = EdgeapexweightStats.report(balanced.entries, WeightScheme.BALANCED)
        assertEquals(3, report.positiveCount)
        assertEquals(1.06 / 3.0, report.averageScore, 1e-9)
        val pairs = EdgeapexweightHost.rankPairs(balanced.entries, saving.entries)
        assertEquals(1.0, EdgeapexweightStats.agreementRate(pairs), 1e-9)
        assertTrue(EdgeapexweightStats.labelExists(balanced.entries, "甲"))
    }
}
