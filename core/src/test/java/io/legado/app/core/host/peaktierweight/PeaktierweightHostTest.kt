package io.legado.app.core.host.peaktierweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 架笔量·双权重排序测试：覆盖两套方案、TopK 截断、贡献分解闭合、除零与 NaN 兜底、并列次序、幂等。
 */
class PeaktierweightHostTest {

    private val host = PeaktierweightHost()

    /** 均衡方案：工时短的 Y 综合分高于笔位高但工时长的 X。 */
    @Test
    fun `均衡方案工时短者排前`() {
        val items = listOf(
            PeaktierweightItem("X", 10, 10.0),
            PeaktierweightItem("Y", 4, 1.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertEquals("Y", report.entries.first().id)
    }

    /** 笔位优先方案：笔位高的 X 反超 Y。 */
    @Test
    fun `笔位优先方案笔位高者排前`() {
        val items = listOf(
            PeaktierweightItem("X", 10, 10.0),
            PeaktierweightItem("Y", 4, 1.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.CAPACITY_FIRST)
        assertEquals("X", report.entries.first().id)
    }

    /** TopK 截断：取前 2 条，条目数不超 K。 */
    @Test
    fun `TopK 截断返回指定条数`() {
        val items = listOf(
            PeaktierweightItem("A", 10, 5.0),
            PeaktierweightItem("B", 6, 2.0),
            PeaktierweightItem("C", 8, 8.0),
        )
        val report = host.rank(items, PeaktierweightScheme.BALANCED, 2)
        assertEquals(2, report.entries.size)
        assertEquals(2, report.topK)
    }

    /** TopK 恰等于条目数：不截断，全量保留，topK 记实际条数。 */
    @Test
    fun `TopK 恰等于条目数返回全量`() {
        // 手算：3 条，k=3 未超条数边界，subList(0,3) 全量；名次 1..3。
        val items = listOf(
            PeaktierweightItem("A", 10, 5.0),
            PeaktierweightItem("B", 6, 2.0),
            PeaktierweightItem("C", 8, 8.0),
        )
        val report = host.rank(items, PeaktierweightScheme.BALANCED, 3)
        assertEquals(3, report.entries.size)
        assertEquals(3, report.topK)
    }

    /** 零 TopK：钳在 0 边界，返空条目，报告 topK 记 0。 */
    @Test
    fun `零 TopK 返回空条目`() {
        // 手算：k=0 既非负也未超量，走 k==0 空表分支；与负 K 同收口为空。
        val items = listOf(PeaktierweightItem("A", 10, 5.0))
        val report = host.rank(items, PeaktierweightScheme.BALANCED, 0)
        assertTrue(report.entries.isEmpty())
        assertEquals(0, report.topK)
    }

    /** 贡献分解闭合：笔位段占比 + 工时段占比 = 总分。 */
    @Test
    fun `两段贡献占比之和等于总分`() {
        val items = listOf(
            PeaktierweightItem("A", 10, 5.0),
            PeaktierweightItem("B", 6, 2.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        report.entries.forEach {
            assertEquals(it.score, it.capacityShare + it.hourShare, 1e-9)
        }
    }

    /** 全零笔位：归一化基准为 0，不除零，条目照常出分。 */
    @Test
    fun `全零笔位不抛异常`() {
        val items = listOf(
            PeaktierweightItem("A", 0, 5.0),
            PeaktierweightItem("B", 0, 2.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertEquals(2, report.entries.size)
        assertTrue(report.entries.all { it.capacityScore == 0.0 })
    }

    /** 全零工时：工时归一化基准为 0，效率分置零，不除零。 */
    @Test
    fun `全零工时效率分置零`() {
        val items = listOf(
            PeaktierweightItem("A", 10, 0.0),
            PeaktierweightItem("B", 6, 0.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertTrue(report.entries.all { it.hourScore == 0.0 })
    }

    /** NaN 工时：按零工时兜底，不污染归一化基准。 */
    @Test
    fun `NaN 工时按零兜底`() {
        val items = listOf(
            PeaktierweightItem("A", 10, Double.NaN),
            PeaktierweightItem("B", 6, 2.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertEquals(2, report.entries.size)
    }

    /** 无穷工时：有限性前置兜底为零工时，不产生 Inf/NaN 得分（safeHours/hourScore/maxHours 三处同口径）。 */
    @Test
    fun `无穷工时按零兜底得分有限`() {
        val items = listOf(
            PeaktierweightItem("A", 10, Double.POSITIVE_INFINITY),
            PeaktierweightItem("B", 6, 2.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertEquals(2, report.entries.size)
        assertTrue(report.entries.all { it.score.isFinite() })
    }

    /** 并列次序：同分按编号升序，结果稳定。 */
    @Test
    fun `同分按编号升序`() {
        val items = listOf(
            PeaktierweightItem("B", 5, 5.0),
            PeaktierweightItem("A", 5, 5.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertEquals("A", report.entries.first().id)
    }

    /** 报告记录所用方案权重：均衡各半。 */
    @Test
    fun `报告记录方案权重`() {
        val items = listOf(PeaktierweightItem("A", 10, 5.0))
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertEquals(0.5, report.capacityWeight, 1e-9)
        assertEquals(0.5, report.hourWeight, 1e-9)
    }

    /** 空条目：返空报告，不抛异常。 */
    @Test
    fun `空条目返回空报告`() {
        val report = host.rankAll(emptyList(), PeaktierweightScheme.BALANCED)
        assertTrue(report.entries.isEmpty())
    }

    /** 双方案对比：同时出均衡与笔位优先两份报告。 */
    @Test
    fun `双方案对比返回两份报告`() {
        val items = listOf(PeaktierweightItem("A", 10, 5.0))
        val both = host.rankBoth(items, 1)
        assertEquals(2, both.size)
    }

    /** 幂等：同条目同方案连排两次，首条编号与总分一致。 */
    @Test
    fun `同一组条目复排结果一致`() {
        val items = listOf(
            PeaktierweightItem("A", 10, 5.0),
            PeaktierweightItem("B", 6, 2.0),
        )
        assertTrue(host.isIdempotent(items, PeaktierweightScheme.BALANCED, 2))
    }

    /** 汇总：贡献分解闭合校验通过。 */
    @Test
    fun `汇总校验贡献闭合`() {
        val items = listOf(PeaktierweightItem("A", 10, 5.0))
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        val stats = PeaktierweightStats()
        stats.record(report)
        assertTrue(stats.sharesClosed(report.entries.first()))
    }

    /** 汇总：榜首编号取总分最高条目。 */
    @Test
    fun `汇总榜首编号正确`() {
        val items = listOf(
            PeaktierweightItem("A", 10, 5.0),
            PeaktierweightItem("B", 6, 2.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        val stats = PeaktierweightStats()
        stats.record(report)
        assertEquals(report.entries.first().id, stats.summarize().bestId)
    }

    /** 负笔位：按零笔位兜底，不计入归一化基准。 */
    @Test
    fun `负笔位按零兜底`() {
        val items = listOf(
            PeaktierweightItem("A", -3, 5.0),
            PeaktierweightItem("B", 6, 2.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertEquals(2, report.entries.size)
    }

    /** 负 TopK：钳为 0，返空条目。 */
    @Test
    fun `负 TopK 截断为零`() {
        val items = listOf(PeaktierweightItem("A", 10, 5.0))
        val report = host.rank(items, PeaktierweightScheme.BALANCED, -1)
        assertTrue(report.entries.isEmpty())
    }

    /** 工时越短效率分越高：同笔位下短工时条目排前。 */
    @Test
    fun `短工时效率分更高`() {
        val items = listOf(
            PeaktierweightItem("A", 8, 8.0),
            PeaktierweightItem("B", 8, 2.0),
        )
        val report = host.rankAll(items, PeaktierweightScheme.BALANCED)
        assertEquals("B", report.entries.first().id)
    }
}
