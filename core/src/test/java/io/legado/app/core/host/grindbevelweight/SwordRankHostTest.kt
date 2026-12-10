package io.legado.app.core.host.grindbevelweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试（JUnit4）。
 * 覆盖：两套方案排序、TopK 夹取、同分编号次序、贡献占比、平极差兜底、
 * 非法条目剔除、幂等、统计聚合、空报告、方案对比、分档。
 */
class SwordRankHostTest {

    private val host = SwordRankHost()
    private val stats = SwordRankStats()

    private fun entry(id: String, hrc: Double, hours: Double) =
        SwordEntry(id, hrc, hours)

    private val sampleEntries = listOf(
        entry("A", 60.0, 40.0),
        entry("B", 50.0, 80.0),
        entry("C", 40.0, 20.0)
    )

    @Test
    fun `均衡方案返回三条名次行`() {
        val report = host.rank(sampleEntries, WeightScheme.BALANCED, 3)
        assertEquals(3, report.rows.size)
        assertEquals(0, report.invalidCount)
    }

    @Test
    fun `硬度优先方案权重和归一`() {
        assertTrue(WeightScheme.HARDNESS_FIRST.isNormalized())
        assertTrue(WeightScheme.BALANCED.isNormalized())
        assertEquals(0.8, WeightScheme.HARDNESS_FIRST.hardnessWeight, 1e-9)
    }

    @Test
    fun `TopK 取一名只返回榜首`() {
        val report = host.rank(sampleEntries, WeightScheme.BALANCED, 1)
        assertEquals(1, report.rows.size)
        assertEquals(1, report.rows.first().rank)
    }

    @Test
    fun `K 大于条目数返回全部`() {
        val report = host.rank(sampleEntries, WeightScheme.BALANCED, 100)
        assertEquals(3, report.rows.size)
    }

    @Test
    fun `同分按编号升序保证次序稳定`() {
        val tied = listOf(entry("b", 50.0, 50.0), entry("a", 50.0, 50.0))
        val report = host.rank(tied, WeightScheme.BALANCED, 2)
        assertEquals("a", report.rows.first().entry.id)
        assertEquals("b", report.rows[1].entry.id)
    }

    @Test
    fun `每条硬度与工时占比之和为一`() {
        val report = host.rank(sampleEntries, WeightScheme.BALANCED, 3)
        report.rows.forEach {
            assertEquals(1.0, it.hardnessShare + it.laborShare, 1e-9)
        }
    }

    @Test
    fun `硬度全相同极差为零不产生 NaN`() {
        val equal = listOf(entry("x", 50.0, 10.0), entry("y", 50.0, 90.0))
        val report = host.rank(equal, WeightScheme.BALANCED, 2)
        report.rows.forEach {
            assertTrue(it.score.isFinite())
            assertTrue(it.hardnessShare.isFinite())
        }
    }

    @Test
    fun `NaN 硬度条目被剔除并计数`() {
        val mixed = sampleEntries + entry("D", Double.NaN, 30.0)
        val report = host.rank(mixed, WeightScheme.BALANCED, 10)
        assertEquals(1, report.invalidCount)
        assertEquals(3, report.rows.size)
    }

    @Test
    fun `负硬度条目被剔除`() {
        val mixed = sampleEntries + entry("E", -5.0, 30.0)
        val report = host.rank(mixed, WeightScheme.BALANCED, 10)
        assertEquals(1, report.invalidCount)
    }

    @Test
    fun `超出硬度上限条目被剔除`() {
        val mixed = sampleEntries + entry("F", 99.0, 30.0)
        val report = host.rank(mixed, WeightScheme.BALANCED, 10)
        assertEquals(1, report.invalidCount)
    }

    @Test
    fun `同一批两次排序结果一致幂等`() {
        val first = host.rank(sampleEntries, WeightScheme.HARDNESS_FIRST, 3)
        val second = host.rank(sampleEntries, WeightScheme.HARDNESS_FIRST, 3)
        assertEquals(
            first.rows.map { it.entry.id },
            second.rows.map { it.entry.id }
        )
    }

    @Test
    fun `硬度优先下榜首硬度占比高于均衡方案`() {
        val balanced = host.rank(sampleEntries, WeightScheme.BALANCED, 3)
        val hardened = host.rank(sampleEntries, WeightScheme.HARDNESS_FIRST, 3)
        val balancedTop = balanced.rows.first { it.entry.id == "A" }
        val hardenedTop = hardened.rows.first { it.entry.id == "A" }
        assertTrue(hardenedTop.hardnessShare > balancedTop.hardnessShare)
    }

    @Test
    fun `两套方案名次可不同`() {
        val balanced = host.rank(sampleEntries, WeightScheme.BALANCED, 3)
        val hardened = host.rank(sampleEntries, WeightScheme.HARDNESS_FIRST, 3)
        assertNotNull(balanced.rows.first())
        assertNotNull(hardened.rows.first())
        assertTrue(balanced.rows.isNotEmpty())
    }

    @Test
    fun `空列表报告为空且非法计数为零`() {
        val report = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertTrue(report.rows.isEmpty())
        assertEquals(0, report.invalidCount)
    }

    @Test
    fun `统计返回榜首编号与平均得分`() {
        val report = host.rank(sampleEntries, WeightScheme.BALANCED, 3)
        val summary = stats.summarize(report)
        assertEquals(3, summary.rowCount)
        assertNotNull(summary.topId)
        assertTrue(summary.averageScore >= 0.0)
    }

    @Test
    fun `方案对比包含两套报告`() {
        val comparison = host.compareSchemes(sampleEntries, 2)
        assertEquals(2, comparison.size)
        assertNotNull(comparison[WeightScheme.BALANCED])
        assertNotNull(comparison[WeightScheme.HARDNESS_FIRST])
    }

    @Test
    fun `三档行数统计完整`() {
        val report = host.rank(sampleEntries, WeightScheme.BALANCED, 3)
        val tiers = stats.tierCounts(report.rows)
        assertEquals(3, tiers.values.sum())
    }

    @Test
    fun `空报告偏科标签为空梯队`() {
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(empty)
        assertEquals("空梯队", stats.biasLabel(summary))
    }

    // 边界 · K 为负夹到零，榜单为空。
    @Test
    fun `negative K clamped to zero`() {
        val report = host.rank(sampleEntries, WeightScheme.BALANCED, -2)
        assertEquals(0, report.k)
        assertTrue(report.rows.isEmpty())
    }

    // 边界 · 得分档阈值含等号：0.75 高档、0.45 中档、以下低档。
    @Test
    fun `score tier boundary inclusive thresholds`() {
        val entry = entry("t", 50.0, 50.0)
        val high = RankedRow(entry, 0.75, 0.5, 0.5, 1)
        val mid = RankedRow(entry, 0.45, 0.5, 0.5, 2)
        val low = RankedRow(entry, 0.30, 0.5, 0.5, 3)
        assertEquals("高档", stats.scoreTier(high))
        assertEquals("中档", stats.scoreTier(mid))
        assertEquals("低档", stats.scoreTier(low))
    }
}
