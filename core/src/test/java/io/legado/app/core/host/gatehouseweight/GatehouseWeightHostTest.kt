package io.legado.app.core.host.gatehouseweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序单测：覆盖两套方案、TopK 边界、空态、归一化兜底、贡献分解、幂等与审计。
 */
class GatehouseWeightHostTest {

    private val host = GatehouseWeightHost()
    private val stats = GatehouseWeightStats()

    private fun sample(): List<HouseEntry> = listOf(
        HouseEntry("H1", area = 100.0, tier = 4),
        HouseEntry("H2", area = 600.0, tier = 1),
        HouseEntry("H3", area = 300.0, tier = 2),
    )

    @Test
    fun `均衡方案按合成分降序`() {
        val report = host.rankBalanced(sample())
        assertTrue(report.ok)
        assertEquals(3, report.entries.size)
        val scores = report.entries.map { it.score }
        scores.zipWithNext().forEach { (a, b) -> assertTrue(a >= b - 1e-9) }
    }

    @Test
    fun `防御优先方案高 tier 条目排首位`() {
        val report = host.rankDefenseFirst(sample())
        assertEquals("H1", report.entries.first().id)
    }

    @Test
    fun `TopK 截取指定条数`() {
        val report = host.rank(sample(), WeightScheme.BALANCED, topK = 2)
        assertEquals(2, report.topK.size)
    }

    @Test
    fun `TopK 超过条目数返回全量`() {
        val report = host.rank(sample(), WeightScheme.BALANCED, topK = 99)
        assertEquals(3, report.topK.size)
    }

    @Test
    fun `TopK 非正数返回空切片`() {
        val report = host.rank(sample(), WeightScheme.BALANCED, topK = 0)
        assertTrue(report.topK.isEmpty())
    }

    @Test
    fun `空列表返回空报告不抛异常`() {
        val report = host.rank(emptyList(), WeightScheme.BALANCED)
        assertTrue(!report.ok)
        assertEquals(WeightCode.EMPTY_ENTRIES, report.code)
        assertTrue(report.entries.isEmpty())
    }

    @Test
    fun `单条贡献两段占比之和约为一`() {
        val report = host.rankBalanced(sample())
        report.entries.forEach { entry ->
            assertEquals(1.0, entry.areaShare + entry.defenseShare, 1e-9)
        }
    }

    @Test
    fun `同质面积样本归一化不除零记一`() {
        val same = listOf(
            HouseEntry("A", area = 200.0, tier = 1),
            HouseEntry("B", area = 200.0, tier = 2),
        )
        val report = host.rankBalanced(same)
        report.entries.forEach { assertEquals(1.0, it.areaNorm, 1e-9) }
    }

    @Test
    fun `负面积条目归一化记零不污染榜单`() {
        val dirty = listOf(
            HouseEntry("A", area = -50.0, tier = 0),
            HouseEntry("B", area = 200.0, tier = 1),
        )
        val report = host.rankBalanced(dirty)
        val a = report.entries.first { it.id == "A" }
        assertEquals(0.0, a.areaNorm, 1e-9)
    }

    @Test
    fun `越界阶位钳到零到四`() {
        val dirty = listOf(HouseEntry("X", area = 100.0, tier = 9))
        val report = host.rankBalanced(dirty)
        assertEquals(1.0, report.entries.first().defenseNorm, 1e-9)
    }

    @Test
    fun `同输入两次排名一致幂等`() {
        val first = host.rankBalanced(sample())
        val second = host.rankBalanced(sample())
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `首尾分差等于第一名减最后一名`() {
        val report = host.rankBalanced(sample())
        val derived = stats.derive(report)
        assertEquals(
            report.entries.first().score - report.entries.last().score,
            derived.scoreSpread,
            1e-9
        )
    }

    @Test
    fun `两套方案排序结果不同`() {
        val balanced = host.rankBalanced(sample()).entries.map { it.id }
        val defense = host.rankDefenseFirst(sample()).entries.map { it.id }
        assertTrue(balanced != defense)
    }

    @Test
    fun `零分条目占比记零不除零`() {
        val zero = listOf(HouseEntry("Z", area = 0.0, tier = 0))
        val report = host.rankBalanced(zero)
        val entry = report.entries.first()
        // 单条同质：面积归一化分母为 0 记 1.0（Host.kt:88），面积贡献占比 1.0；防御 tier=0 占比 0
        assertEquals(1.0, entry.areaShare, 1e-9)
        assertEquals(0.0, entry.defenseShare, 1e-9)
    }

    @Test
    fun `汇总平均分等于总分除以条数`() {
        val report = host.rankBalanced(sample())
        val derived = stats.derive(report)
        assertEquals(derived.totalScore / 3.0, derived.meanScore, 1e-9)
    }

    @Test
    fun `审计标出空编号条目`() {
        val audited = host.audit(listOf(HouseEntry("  ", area = 100.0, tier = 1)))
        assertTrue(audited.first().idBlank)
    }

    @Test
    fun `同分平局按编号升序名次与百分位回查`() {
        val tied = listOf(
            HouseEntry("B", area = 200.0, tier = 2),
            HouseEntry("A", area = 200.0, tier = 2),
        )
        val report = host.rankBalanced(tied)
        assertEquals(listOf("A", "B"), report.entries.map { it.id })

        val ranked = host.rankBalanced(sample())
        assertEquals(1, stats.rankOf(ranked, "H2"))
        assertEquals(1.0 / 3.0, stats.percentile(ranked, "H2"), 1e-9)
        assertEquals(0, stats.rankOf(ranked, "NO_SUCH"))
    }

    @Test
    fun `方案对照上升条目最偏移集中度与档位回查`() {
        val comparison = host.compareSchemes(sample())
        assertEquals(1, stats.risingCount(comparison))
        assertEquals("H1", stats.mostShiftedId(comparison))

        val report = host.rankBalanced(sample())
        val derived = stats.derive(report)
        assertEquals(0.175, derived.scoreSpread, 1e-9)
        assertEquals(0.175 / 0.525, stats.concentration(derived), 1e-9)
        assertFalse(stats.hasTie(report))
        assertEquals("中等", stats.scoreBand(report.entries.first()))
    }
}
