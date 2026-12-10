package io.legado.app.core.host.fjordweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 权重包测试：双权重打分、三套方案切换、TopK、贡献分解、并列排序与统计汇总。
class FjordWeightHostTest {

    private val host = FjordWeightHost()
    private val statsHost = FjordWeightStatsHost()

    private val regions = listOf(
        FjordRegion("r1", 10.0, 100.0),
        FjordRegion("r2", 30.0, 50.0),
        FjordRegion("r3", 20.0, 150.0)
    )

    @Test
    fun `空批次返回 E_EMPTY`() {
        val res = host.rank(emptyList(), FjordWeightScheme.BLENDED, 3)
        assertEquals(FjordWeightError.E_EMPTY, (res as FjordWeightResultSealed.Failure).code)
    }

    @Test
    fun `TopK 小于一返回 E_BAD_K`() {
        val res = host.rank(regions, FjordWeightScheme.BLENDED, 0)
        assertEquals(FjordWeightError.E_BAD_K, (res as FjordWeightResultSealed.Failure).code)
    }

    @Test
    fun `负面积返回 E_BAD_AREA`() {
        val bad = listOf(FjordRegion("x", -1.0, 1.0))
        assertEquals(FjordWeightError.E_BAD_AREA, (host.rank(bad, FjordWeightScheme.AREA_ONLY, 1) as FjordWeightResultSealed.Failure).code)
    }

    @Test
    fun `NaN 承载力返回 E_BAD_CAPACITY`() {
        val bad = listOf(FjordRegion("x", 1.0, Double.NaN))
        assertEquals(FjordWeightError.E_BAD_CAPACITY, (host.rank(bad, FjordWeightScheme.CAPACITY_ONLY, 1) as FjordWeightResultSealed.Failure).code)
    }

    @Test
    fun `面积方案下面积最大者居首`() {
        val res = host.rank(regions, FjordWeightScheme.AREA_ONLY, 3) as FjordWeightResultSealed.Success
        assertEquals("r2", res.value.topK.first().id)
    }

    @Test
    fun `承载力方案下承载力最大者居首`() {
        val res = host.rank(regions, FjordWeightScheme.CAPACITY_ONLY, 3) as FjordWeightResultSealed.Success
        assertEquals("r3", res.value.topK.first().id)
    }

    @Test
    fun `混合方案贡献分解两部分相加等于总分`() {
        val res = host.rank(regions, FjordWeightScheme.BLENDED, 3) as FjordWeightResultSealed.Success
        for (item in res.value.ranked) {
            assertEquals(item.blendedScore, item.areaContribution + item.capacityContribution, 1e-9)
        }
    }

    @Test
    fun `TopK 截断到请求条数`() {
        val res = host.rank(regions, FjordWeightScheme.BLENDED, 2) as FjordWeightResultSealed.Success
        assertEquals(2, res.value.topK.size)
    }

    @Test
    fun `面积份额按批次归一化`() {
        val res = host.rank(regions, FjordWeightScheme.AREA_ONLY, 3) as FjordWeightResultSealed.Success
        val shareSum = res.value.ranked.sumOf { it.areaShare }
        assertEquals(1.0, shareSum, 1e-9)
    }

    @Test
    fun `并列时按 id 升序确定排序`() {
        val tied = listOf(FjordRegion("b", 5.0, 5.0), FjordRegion("a", 5.0, 5.0))
        val res = host.rank(tied, FjordWeightScheme.BLENDED, 2) as FjordWeightResultSealed.Success
        assertEquals("a", res.value.ranked.first().id)
    }

    @Test
    fun `同一批次两次排序结果一致即幂等`() {
        val a = host.rank(regions, FjordWeightScheme.BLENDED, 3) as FjordWeightResultSealed.Success
        val b = host.rank(regions, FjordWeightScheme.BLENDED, 3) as FjordWeightResultSealed.Success
        assertEquals(a.value.ranked.map { it.id }, b.value.ranked.map { it.id })
    }

    @Test
    fun `统计汇总区域数与平均分`() {
        val res = host.rank(regions, FjordWeightScheme.BLENDED, 3)
        val stats = statsHost.summarize(res)
        assertEquals(3, stats.regionCount)
        assertTrue(stats.averageScore > 0.0)
    }

    @Test
    fun `TopK 集中度在零一之间`() {
        val res = host.rank(regions, FjordWeightScheme.BLENDED, 2)
        val stats = statsHost.summarize(res)
        val c = statsHost.topKConcentration(stats)
        assertTrue(c in 0.0..1.0)
    }

    @Test
    fun `三套方案对照各出第一名`() {
        val map = statsHost.compareSchemes(host, regions, 1)
        assertEquals("r2", map[FjordWeightScheme.AREA_ONLY])
        assertEquals("r3", map[FjordWeightScheme.CAPACITY_ONLY])
        assertTrue(map[FjordWeightScheme.BLENDED] != null)
    }

    @Test
    fun `按名次取区域越界返回 null`() {
        val res = host.rank(regions, FjordWeightScheme.AREA_ONLY, 3) as FjordWeightResultSealed.Success
        assertTrue(statsHost.atRank(res.value, 99) == null)
        assertEquals("r2", statsHost.atRank(res.value, 1)!!.id)
    }

    @Test
    fun `全零面积批次份额记零不除零`() {
        val zero = listOf(FjordRegion("z1", 0.0, 0.0), FjordRegion("z2", 0.0, 0.0))
        val res = host.rank(zero, FjordWeightScheme.BLENDED, 2) as FjordWeightResultSealed.Success
        assertEquals(0.0, res.value.ranked.first().areaShare, 1e-9)
    }

    @Test
    fun `空统计对象不崩`() {
        val stats = statsHost.summarize(FjordWeightResultSealed.Failure(FjordWeightError.E_EMPTY, "x"))
        assertEquals(0, stats.regionCount)
        assertEquals(0.0, statsHost.capacityContributionRatio(stats), 1e-9)
    }

    @Test
    fun `方案标签清单 TopIds 离散度预检配比归一`() {
        val res = host.rank(regions, FjordWeightScheme.BLENDED, 3) as FjordWeightResultSealed.Success
        assertEquals("area·面积权重", host.schemeLabel(FjordWeightScheme.AREA_ONLY))
        assertEquals(3, statsHost.availableSchemes().size)
        assertEquals(listOf("r3", "r2", "r1"), host.topIds(res.value))
        assertEquals(1.0 / 6.0, host.scoreSpread(res.value), 1e-9)
        assertTrue(host.isRegionValid(FjordRegion("ok", 5.0, 5.0)))
        assertTrue(!host.isRegionValid(FjordRegion("", 5.0, 5.0)))
        assertTrue(!host.isRegionValid(FjordRegion("bad", -1.0, 5.0)))
        assertTrue(host.mixIsNormalized(FjordMixWeights.HALF_HALF))
        assertTrue(!host.mixIsNormalized(FjordMixWeights(0.3, 0.3)))
    }

    @Test
    fun `汇总均分贡献合计集中度均值排行行概览覆盖均衡`() {
        val res = host.rank(regions, FjordWeightScheme.BLENDED, 2)
        val stats = statsHost.summarize(res)
        assertEquals(3, stats.regionCount)
        assertEquals(1.0 / 3.0, stats.averageScore, 1e-9)
        assertEquals(0.5, stats.areaContributionSum, 1e-9)
        assertEquals(0.5, stats.capacityContributionSum, 1e-9)
        assertEquals(0.75, statsHost.topKConcentration(stats), 1e-9)
        assertEquals(0.5, statsHost.capacityContributionRatio(stats), 1e-9)
        assertEquals(0.5 / 3.0, statsHost.averageAreaContribution(stats), 1e-9)
        assertEquals(0.5 / 3.0, statsHost.averageCapacityContribution(stats), 1e-9)
        assertTrue(statsHost.contributionBalanced(stats))

        val full = host.rank(regions, FjordWeightScheme.BLENDED, 3) as FjordWeightResultSealed.Success
        assertEquals(listOf("r3", "r2", "r1"), statsHost.orderedIds(full.value))
        assertEquals("r3", statsHost.atRank(full.value, 1)!!.id)
        val rows = statsHost.rankRows(full.value)
        assertEquals(3, rows.size)
        assertEquals(1, rows[0].rank)
        val overviews = statsHost.schemeOverviews()
        assertEquals(3, overviews.size)
        assertTrue(overviews[0].usesArea)
        assertTrue(!overviews[0].usesCapacity)
        assertTrue(overviews[2].usesArea)
        assertTrue(overviews[2].usesCapacity)
        assertTrue(statsHost.topKCovers(full.value, 0.2))
        assertTrue(!statsHost.topKCovers(full.value, 0.9))

        val emptyStats = statsHost.summarize(FjordWeightResultSealed.Failure(FjordWeightError.E_EMPTY, "x"))
        assertEquals(0.0, statsHost.averageAreaContribution(emptyStats), 1e-9)
        assertEquals(0.0, statsHost.averageCapacityContribution(emptyStats), 1e-9)
        assertEquals(0.0, statsHost.topKConcentration(emptyStats), 1e-9)
    }
}
