package io.legado.app.core.host.brocadeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * brocadeweight 测试：覆盖双权重排序、TopK 截断、贡献分解、非法剔除、幂等与统计。
 */
class BrocadeWeightHostTest {

    private val host = BrocadeWeightHost()
    private val stats = BrocadeWeightStats()

    private fun items() = listOf(
        BrocadeItem("甲", 10.0, 2.0),
        BrocadeItem("乙", 2.0, 10.0),
        BrocadeItem("丙", 6.0, 6.0)
    )

    @Test
    fun `均衡档位按总分降序排列`() {
        val result = host.rank(items(), 3, WeightMode.BALANCED)
        assertEquals(3, result.entries.size)
        assertEquals("丙", result.entries.first().id)
    }

    @Test
    fun `用丝优先把用丝重的条目排到前面`() {
        val result = host.rank(items(), 3, WeightMode.SILK_FIRST)
        assertEquals("甲", result.entries.first().id)
    }

    @Test
    fun `染色优先把成本重的条目排到前面`() {
        val result = host.rank(items(), 3, WeightMode.DYE_FIRST)
        assertEquals("乙", result.entries.first().id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val result = host.rank(items(), 2, WeightMode.BALANCED)
        assertEquals(2, result.entries.size)
        assertEquals(1, result.entries.first().rank)
    }

    @Test
    fun `每条贡献分解之和等于总分`() {
        val result = host.rank(items(), 3, WeightMode.BALANCED)
        for (entry in result.entries) {
            assertEquals(entry.total, entry.silkPart + entry.dyePart, 1.0e-9)
        }
    }

    @Test
    fun `空列表返回空结果且非法数为零`() {
        val result = host.rank(emptyList(), 5, WeightMode.BALANCED)
        assertTrue(result.entries.isEmpty())
        assertEquals(0, result.invalidCount)
    }

    @Test
    fun `用丝量为负的条目被剔除`() {
        val bad = listOf(BrocadeItem("丁", -1.0, 5.0))
        val result = host.rank(bad, 3, WeightMode.BALANCED)
        assertTrue(result.entries.isEmpty())
        assertEquals(1, result.invalidCount)
    }

    @Test
    fun `成本为 NaN 的条目被剔除`() {
        val bad = listOf(BrocadeItem("戊", 5.0, Double.NaN))
        val result = host.rank(bad, 3, WeightMode.BALANCED)
        assertEquals(1, result.invalidCount)
    }

    @Test
    fun `标识为空的条目被剔除`() {
        val bad = listOf(BrocadeItem("  ", 5.0, 5.0))
        val result = host.rank(bad, 3, WeightMode.BALANCED)
        assertEquals(1, result.invalidCount)
    }

    @Test
    fun `同一输入两次排序结果一致`() {
        val first = host.rank(items(), 3, WeightMode.BALANCED)
        val second = host.rank(items(), 3, WeightMode.BALANCED)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `K 大于条目数时返回全部`() {
        val result = host.rank(items(), 10, WeightMode.BALANCED)
        assertEquals(3, result.entries.size)
    }

    @Test
    fun `统计汇总分项总量与首条标识`() {
        val result = host.rank(items(), 3, WeightMode.BALANCED)
        val out = stats.aggregate(result)
        assertEquals(3, out.itemCount)
        assertEquals("丙", out.topId)
        assertTrue(out.totalSilk > 0.0)
        assertTrue(out.totalDye > 0.0)
    }

    @Test
    fun `空结果统计返回零值对象`() {
        val result = host.rank(emptyList(), 3, WeightMode.BALANCED)
        val out = stats.aggregate(result)
        assertEquals(0, out.itemCount)
        assertNull(out.topId)
        assertEquals(0.0, out.averageTotal, 1.0e-12)
    }

    @Test
    fun `平分时按标识升序兜底`() {
        val tied = listOf(
            BrocadeItem("乙", 5.0, 5.0),
            BrocadeItem("甲", 5.0, 5.0)
        )
        val result = host.rank(tied, 2, WeightMode.BALANCED)
        assertEquals("乙", result.entries.first().id)
    }

    @Test
    fun `单独分解条目两项构成可查看`() {
        val entry = host.breakdown(BrocadeItem("己", 8.0, 4.0), WeightMode.BALANCED)
        assertEquals(0.5 * 8.0, entry.silkPart, 1.0e-9)
        assertEquals(0.5 * 4.0, entry.dyePart, 1.0e-9)
    }

    @Test
    fun `用丝占比与成本占比互补`() {
        val result = host.rank(items(), 3, WeightMode.BALANCED)
        val out = stats.aggregate(result)
        val sum = stats.silkShare(out) + stats.dyeShare(out)
        assertEquals(1.0, sum, 1.0e-9)
    }

    @Test
    fun `概览给出首末标识与分值跨度`() {
        val result = host.rank(items(), 3, WeightMode.BALANCED)
        val overview = host.overview(result)
        assertEquals(3, overview.rankCount)
        assertEquals("丙", overview.topId)
        assertTrue(overview.scoreSpan >= 0.0)
    }

    @Test
    fun `档位计数三档齐全`() {
        val result = host.rank(items(), 3, WeightMode.BALANCED)
        val counts = stats.tierCounts(result)
        assertEquals(3, counts.values.sum())
    }

    // 手算：合法判定为 `id 非空 && 有限 && 不小于 0`，0.0 不小于零，含边界；
    // 条目 (0,0) 落有效榜，invalidCount=0。
    @Test
    fun `零用量零成本条目仍判有效`() {
        val result = host.rank(listOf(BrocadeItem("零", 0.0, 0.0)), 3, WeightMode.BALANCED)
        assertEquals(1, result.entries.size)
        assertEquals(0, result.invalidCount)
    }

    // 手算：ratio=total/maxTotal，档位 `>=0.67` 重样、`>=0.34` 中样、其余轻样，两条阈值均含边界；
    // 0.34→中样、0.67→重样；紧邻界外 0.33→轻样、0.66→中样。
    @Test
    fun `档位线零点三四与零点六七含边界`() {
        fun entry(total: Double) = RankedEntry(1, "x", 0.0, 0.0, total)
        assertEquals(WeightTier.MID, host.tierOf(entry(0.34), 1.0))
        assertEquals(WeightTier.HEAVY, host.tierOf(entry(0.67), 1.0))
        assertEquals(WeightTier.LIGHT, host.tierOf(entry(0.33), 1.0))
        assertEquals(WeightTier.MID, host.tierOf(entry(0.66), 1.0))
    }

    // 手算：isFinite 对 +Inf 判 false，条目剔除不计入有效榜，invalidCount=1。
    @Test
    fun `正无穷用丝量被剔除`() {
        val bad = listOf(BrocadeItem("金", Double.POSITIVE_INFINITY, 5.0))
        val result = host.rank(bad, 3, WeightMode.BALANCED)
        assertTrue(result.entries.isEmpty())
        assertEquals(1, result.invalidCount)
    }

    // 手算：`k < 0` 取 0 条，k=0 亦为 take(0)，两种都返回空榜。
    @Test
    fun `K 为零或负返回空榜`() {
        assertEquals(0, host.rank(items(), 0, WeightMode.BALANCED).entries.size)
        assertEquals(0, host.rank(items(), -1, WeightMode.BALANCED).entries.size)
    }
}
