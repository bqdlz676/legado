package io.legado.app.core.host.eddyweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * eddyweight 双权重排序测试。
 * 覆盖：正常综合排序、三套方案切换、TopK 夹取、两级平局决胜、
 * 非法入参剔除、空态、全非法、贡献分解、统计口径、幂等。
 */
class WeightHostTest {

    private fun reach(id: String, flow: Double, area: Double): Reach {
        return Reach(id, flow, area)
    }

    /** A 流量面积双高；B 面积大流量小；C 居中 */
    private fun sampleReaches(): List<Reach> {
        return listOf(
            reach("A", 100.0, 100.0),
            reach("B", 50.0, 200.0),
            reach("C", 80.0, 80.0)
        )
    }

    @Test
    fun `平衡方案下双高河段排榜首`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.BLEND, 3)
        assertEquals("A", report.ranked.first().id)
        assertEquals(3, report.topK.size)
    }

    @Test
    fun `流量优先方案抬高中等流量河段名次`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.FLOW_FIRST)
        assertEquals("A", report.ranked[0].id)
        assertEquals("C", report.ranked[1].id)
        assertEquals("B", report.ranked[2].id)
    }

    @Test
    fun `面积优先方案抬高大面积河段名次`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.AREA_FIRST)
        assertEquals("B", report.ranked.first().id)
        assertEquals("C", report.ranked.last().id)
    }

    @Test
    fun `TopK 截取指定条数`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.BLEND, 2)
        assertEquals(2, report.topK.size)
        assertEquals(report.ranked.first().id, report.topK.first().id)
    }

    @Test
    fun `K 大于有效条数时返回全量`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.BLEND, 99)
        assertEquals(3, report.topK.size)
    }

    @Test
    fun `K 为零时 TopK 为空但全量排序保留`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.BLEND, 0)
        assertTrue(report.topK.isEmpty())
        assertEquals(3, report.ranked.size)
    }

    @Test
    fun `总分相同时按流量降序决胜`() {
        val reaches = listOf(
            reach("X", 90.0, 100.0),
            reach("Y", 60.0, 150.0)
        )
        val report = WeightHost.rank(reaches, WeightScheme.BLEND)
        assertEquals("X", report.ranked.first().id)
    }

    @Test
    fun `流量相同时按面积降序决胜`() {
        val reaches = listOf(
            reach("P", 70.0, 90.0),
            reach("Q", 70.0, 120.0)
        )
        val report = WeightHost.rank(reaches, WeightScheme.BLEND)
        assertEquals("Q", report.ranked.first().id)
    }

    @Test
    fun `流量面积都相同时按 id 字典序决胜`() {
        val reaches = listOf(
            reach("delta", 70.0, 90.0),
            reach("alpha", 70.0, 90.0)
        )
        val report = WeightHost.rank(reaches, WeightScheme.BLEND)
        assertEquals("alpha", report.ranked.first().id)
    }

    @Test
    fun `负流量河段剔除到无效清单`() {
        val reaches = listOf(reach("N", -5.0, 100.0), reach("M", 40.0, 60.0))
        val report = WeightHost.rank(reaches)
        assertEquals(1, report.validCount)
        assertEquals(listOf("N"), report.invalidIds)
    }

    @Test
    fun `面积 NaN 河段剔除`() {
        val reaches = listOf(reach("Z", 30.0, Double.NaN), reach("M", 40.0, 60.0))
        val report = WeightHost.rank(reaches)
        assertEquals(1, report.invalidCount)
    }

    @Test
    fun `空 id 河段剔除`() {
        val reaches = listOf(reach("  ", 30.0, 50.0), reach("M", 40.0, 60.0))
        val report = WeightHost.rank(reaches)
        assertEquals(1, report.validCount)
    }

    @Test
    fun `空输入返回成功空表`() {
        val report = WeightHost.rank(emptyList())
        assertEquals(WeightReport.OK, report.errorCode)
        assertTrue(report.ranked.isEmpty())
    }

    @Test
    fun `全部非法返回全非法错误码`() {
        val reaches = listOf(reach("N", -1.0, -2.0), reach("Z", Double.NaN, 1.0))
        val report = WeightHost.rank(reaches)
        assertEquals(WeightReport.ERR_ALL_INVALID, report.errorCode)
        assertEquals(2, report.invalidCount)
    }

    @Test
    fun `贡献分量非负且份额之和为一`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.BLEND)
        report.ranked.forEach { item ->
            assertTrue(item.flowContrib >= 0.0)
            assertTrue(item.areaContrib >= 0.0)
            assertEquals(1.0, item.flowShare + item.areaShare, 1e-9)
        }
    }

    @Test
    fun `排名从一开始连续编号`() {
        val report = WeightHost.rank(sampleReaches())
        report.ranked.forEachIndexed { index, item ->
            assertEquals(index + 1, item.rank)
        }
    }

    @Test
    fun `同一份河段跑两遍排序一致幂等`() {
        val reaches = sampleReaches()
        val first = WeightHost.rank(reaches, WeightScheme.BLEND)
        val second = WeightHost.rank(reaches, WeightScheme.BLEND)
        assertEquals(first.ranked.map { it.id }, second.ranked.map { it.id })
    }

    @Test
    fun `统计榜首份额与总分口径一致`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.BLEND)
        val stats = WeightStatsCalculator.from(report)
        assertEquals(report.ranked.size, stats.validCount)
        assertTrue(stats.top1Share in 0.0..1.0)
        assertEquals(report.scheme.flowWeight, stats.flowWeight, 1e-9)
    }

    @Test
    fun `统计总分中位值榜首差距与集中档位`() {
        val report = WeightHost.rank(sampleReaches(), WeightScheme.BLEND)
        val stats = WeightStatsCalculator.from(report)
        assertEquals(2.1, stats.totalScore, 1e-9)
        assertEquals(0.7, stats.meanScore, 1e-9)
        assertEquals(0.75, stats.medianScore, 1e-9)
        assertEquals(0.75 / 2.1, stats.top1Share, 1e-9)
        assertEquals(0.0, stats.scoreGapTop1Top2, 1e-9)
        assertEquals("中度集中", stats.concentrationLabel)
        assertEquals(1.0, stats.topKShare, 1e-9)
    }

    @Test
    fun `方案描述留痕偏向口径`() {
        assertEquals("流量与流域面积各占一半", WeightScheme.BLEND.description())
        assertTrue(WeightScheme.FLOW_FIRST.description().contains("流量为主"))
    }

    @Test
    fun `全非法报告统计走零值并保留无效条数`() {
        val reaches = listOf(reach("N", -1.0, -2.0), reach("Z", Double.NaN, 1.0))
        val report = WeightHost.rank(reaches)
        val stats = WeightStatsCalculator.from(report)
        assertEquals(2, stats.invalidCount)
        assertEquals(0.0, stats.medianScore, 1e-9)
        assertEquals("无样本", stats.concentrationLabel)
    }
}
