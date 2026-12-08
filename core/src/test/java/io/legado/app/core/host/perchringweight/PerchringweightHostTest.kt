package io.legado.app.core.host.perchringweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序宿主测试：覆盖排序、TopK、贡献分解、两套方案切换、非法剔除、空态、幂等。 */
class PerchringweightHostTest {

    private val host = PerchringweightHost()

    private val a = PerchringweightItem("A", "甲笼", 1000.0, 20, 100.0)
    private val b = PerchringweightItem("B", "乙笼", 900.0, 30, 100.0)
    private val c = PerchringweightItem("C", "丙笼", 800.0, 10, 100.0)

    @Test
    fun `耗条量等于条数乘单条长`() {
        assertEquals(2000.0, host.consumeOf(a), 1e-9)
    }

    @Test
    fun `均衡方案按综合分降序排列`() {
        val r = host.rank(listOf(a, b, c), PerchringweightScheme.BALANCED, 3)
        assertEquals(listOf("A", "C", "B"), r.ranked.map { it.item.id })
    }

    @Test
    fun `省条优先方案榜首换位到低耗条笼`() {
        val r = host.rank(listOf(a, b, c), PerchringweightScheme.BAR_SAVING, 3)
        assertEquals("C", r.ranked.first().item.id)
    }

    @Test
    fun `TopK 截断返回指定条数`() {
        val r = host.rank(listOf(a, b, c), PerchringweightScheme.BALANCED, 2)
        assertEquals(2, r.ranked.size)
    }

    @Test
    fun `贡献分解两段占比之和为一`() {
        val r = host.rank(listOf(a, b, c), PerchringweightScheme.BALANCED, 3)
        r.ranked.forEach {
            assertEquals(1.0, it.volumeShare + it.consumeShare, 1e-9)
        }
    }

    @Test
    fun `体积归一化高优指标线性映射`() {
        assertEquals(0.5, host.normalizeHighBetter(5.0, 0.0, 10.0), 1e-9)
    }

    @Test
    fun `耗条归一化低优指标反向映射`() {
        assertEquals(0.5, host.normalizeLowBetter(5.0, 0.0, 10.0), 1e-9)
    }

    @Test
    fun `区间相等时归一值记一不除零`() {
        assertEquals(1.0, host.normalizeHighBetter(3.0, 3.0, 3.0), 1e-9)
        assertEquals(1.0, host.normalizeLowBetter(3.0, 3.0, 3.0), 1e-9)
    }

    @Test
    fun `NaN 体积件被剔除并计入非法数`() {
        val bad = PerchringweightItem("D", "坏笼", Double.NaN, 10, 100.0)
        val r = host.rank(listOf(a, bad), PerchringweightScheme.BALANCED, 5)
        assertEquals(1, r.validCount)
        assertEquals(1, r.invalidCount)
    }

    @Test
    fun `负体积件被剔除`() {
        val bad = PerchringweightItem("E", "负笼", -10.0, 10, 100.0)
        val r = host.rank(listOf(bad), PerchringweightScheme.BALANCED, 5)
        assertEquals(0, r.validCount)
        assertEquals(1, r.invalidCount)
    }

    @Test
    fun `空候选返回空榜不抛异常`() {
        val r = host.rank(emptyList(), PerchringweightScheme.BALANCED, 5)
        assertTrue(r.ranked.isEmpty())
        assertEquals(0, r.validCount)
    }

    @Test
    fun `K 非正返回空榜`() {
        val r = host.rank(listOf(a, b), PerchringweightScheme.BALANCED, 0)
        assertTrue(r.ranked.isEmpty())
    }

    @Test
    fun `未知方案标识回退均衡`() {
        val r = host.rank(listOf(a, b, c), "unknown", 3)
        assertEquals(PerchringweightScheme.BALANCED, r.scheme)
    }

    @Test
    fun `榜首可取回`() {
        val r = host.rank(listOf(a, b, c), PerchringweightScheme.BALANCED, 3)
        assertEquals("A", host.pickWinner(r)?.item?.id)
    }

    @Test
    fun `空榜汇总全零不抛异常`() {
        val r = host.rank(emptyList(), PerchringweightScheme.BALANCED, 3)
        val s = PerchringweightStats.summarize(r)
        assertEquals(0.0, s.avgScore, 1e-9)
        assertEquals("", s.winnerId)
    }

    @Test
    fun `汇总统计有效非法与两段占比`() {
        val bad = PerchringweightItem("F", "坏笼", Double.NaN, 1, 1.0)
        val r = host.rank(listOf(a, b, bad), PerchringweightScheme.BALANCED, 3)
        val s = PerchringweightStats.summarize(r)
        assertEquals(2, s.validCount)
        assertEquals(1, s.invalidCount)
        assertTrue(s.avgVolumeShare in 0.0..1.0)
    }

    @Test
    fun `两套方案对照识别榜首换位`() {
        val cmp = PerchringweightStats.compare(host, listOf(a, b, c), 3)
        assertTrue(cmp.winnerSwapped)
        assertEquals("A", cmp.balancedWinnerId)
        assertEquals("C", cmp.savingWinnerId)
    }

    @Test
    fun `同一批候选两次排序结果一致幂等`() {
        val x = host.rank(listOf(a, b, c), PerchringweightScheme.BALANCED, 3)
        val y = host.rank(listOf(a, b, c), PerchringweightScheme.BALANCED, 3)
        assertEquals(x.ranked.map { it.item.id }, y.ranked.map { it.item.id })
    }

    @Test
    fun `range report and solo rankings`() {
        val range = host.metricRange(listOf(a, b, c))
        assertEquals(800.0, range.minVolume, 1e-9)
        assertEquals(1000.0, range.maxVolume, 1e-9)
        assertEquals(1000.0, range.minConsume, 1e-9)
        assertEquals(3000.0, range.maxConsume, 1e-9)

        val report = host.itemReport(a)
        assertEquals(2000.0, report.consume, 1e-9)
        assertEquals(1000.0, report.volume, 1e-9)
        assertEquals(2.0, report.consumePerVolume, 1e-9)

        assertEquals(listOf("A", "B", "C"), host.rankByVolumeOnly(listOf(a, b, c)).map { it.id })
        assertEquals(listOf("C", "A", "B"), host.rankByConsumeOnly(listOf(a, b, c)).map { it.id })
        assertEquals("A", host.volumeLeader(listOf(a, b, c))?.id)
        assertEquals("C", host.consumeSaver(listOf(a, b, c))?.id)
    }

    @Test
    fun `ids tie and describe helpers`() {
        val r = host.rank(listOf(a, b, c), PerchringweightScheme.BALANCED, 3)
        assertEquals(listOf("A", "C", "B"), host.topKIds(r))
        assertTrue(host.findById(r, "C") != null)
        assertTrue(host.containsId(r, "C"))
        assertTrue(!host.containsId(r, "X"))
        assertTrue(!host.isEmpty(r))
        assertEquals(3, host.rankedCount(r))

        assertTrue(host.schemeWeightText(PerchringweightScheme.BALANCED).contains("均衡"))
        assertTrue(host.describeRanked(r.ranked.first()).startsWith("#1"))
        assertTrue(host.describeTopK(r).contains("#1"))
        assertTrue(host.tieGroup(r).isNotEmpty())
        assertTrue(host.isTied(r.ranked.first(), r.ranked.first()))
    }
}
