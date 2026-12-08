package io.legado.app.core.host.redpasteweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：两套方案正例、TopK 截断、段占比分解、非法入参、幂等、空态齐套。
 */
class RedpasteWeightHostTest {

    private val host = RedpasteWeightHost()

    private val sample = listOf(
        WeightItem("A", 0.9, 4.0),
        WeightItem("B", 0.5, 1.0),
        WeightItem("C", 0.7, 2.0)
    )

    @Test
    fun `均衡优先方案下匀整条目排前`() {
        val result = host.rank(sample, 3, WeightScheme.BALANCE_FIRST)
        val ranked = result as WeightResult.Ranked
        assertEquals(listOf("C", "A", "B"), ranked.entries.map { it.id })
    }

    @Test
    fun `工时优先方案下省工条目排前`() {
        val result = host.rank(sample, 3, WeightScheme.EFFORT_FIRST)
        val ranked = result as WeightResult.Ranked
        assertEquals(listOf("B", "C", "A"), ranked.entries.map { it.id })
    }

    @Test
    fun `TopK 截断只取前两名`() {
        val result = host.rank(sample, 2, WeightScheme.BALANCE_FIRST)
        val ranked = result as WeightResult.Ranked
        assertEquals(2, ranked.entries.size)
        assertEquals(listOf("C", "A"), ranked.entries.map { it.id })
    }

    @Test
    fun `逐条段占比两段之和为一`() {
        val result = host.rank(sample, 3, WeightScheme.BALANCE_FIRST)
        val entries = (result as WeightResult.Ranked).entries
        for (entry in entries) {
            val sum = entry.contribution.balanceShare + entry.contribution.timeShare
            assertEquals(1.0, sum, 0.0001)
        }
    }

    @Test
    fun `空批次返回条目为空错误码`() {
        val result = host.rank(emptyList(), 3, WeightScheme.BALANCE_FIRST)
        assertTrue(result is WeightResult.Rejected)
        assertEquals(WeightErrorCode.ITEM_EMPTY, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `均衡度为 NaN 返回非数错误码`() {
        val items = listOf(WeightItem("A", Double.NaN, 2.0))
        val result = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        assertEquals(WeightErrorCode.BALANCE_NAN, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `均衡度超一返回越界错误码`() {
        val items = listOf(WeightItem("A", 1.5, 2.0))
        val result = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        assertEquals(WeightErrorCode.BALANCE_OUT_OF_RANGE, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `均衡度为负返回越界错误码`() {
        val items = listOf(WeightItem("A", -0.2, 2.0))
        val result = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        assertEquals(WeightErrorCode.BALANCE_OUT_OF_RANGE, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `工时为 NaN 返回非数错误码`() {
        val items = listOf(WeightItem("A", 0.6, Double.NaN))
        val result = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        assertEquals(WeightErrorCode.HOURS_NAN, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `工时为负返回负工时错误码`() {
        val items = listOf(WeightItem("A", 0.6, -1.0))
        val result = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        assertEquals(WeightErrorCode.HOURS_NEGATIVE, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `工时超上限返回超界错误码`() {
        val items = listOf(WeightItem("A", 0.6, 300.0))
        val result = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        assertEquals(WeightErrorCode.HOURS_OVERSIZE, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `TopK 小于一返回名次非法错误码`() {
        val result = host.rank(sample, 0, WeightScheme.BALANCE_FIRST)
        assertEquals(WeightErrorCode.TOPK_INVALID, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `TopK 大于条目数时全部返回`() {
        val result = host.rank(sample, 9, WeightScheme.BALANCE_FIRST)
        val ranked = result as WeightResult.Ranked
        assertEquals(3, ranked.entries.size)
        assertEquals(3, ranked.topK)
    }

    @Test
    fun `同一条批次重复排序幂等一致`() {
        val first = host.rank(sample, 3, WeightScheme.EFFORT_FIRST)
        val second = host.rank(sample, 3, WeightScheme.EFFORT_FIRST)
        val a = (first as WeightResult.Ranked).entries
        val b = (second as WeightResult.Ranked).entries
        assertEquals(a.map { it.id }, b.map { it.id })
        a.zip(b).forEach { (x, y) -> assertEquals(x.score, y.score, 0.0001) }
    }

    @Test
    fun `同票按标识升序打破平局`() {
        val tied = listOf(
            WeightItem("b", 0.6, 2.0),
            WeightItem("a", 0.6, 2.0)
        )
        val result = host.rank(tied, 2, WeightScheme.BALANCE_FIRST)
        assertEquals(listOf("a", "b"), (result as WeightResult.Ranked).entries.map { it.id })
    }

    @Test
    fun `批次工时全为零归一化不除零`() {
        val zeroHours = listOf(
            WeightItem("X", 0.5, 0.0),
            WeightItem("Y", 0.8, 0.0)
        )
        val result = host.rank(zeroHours, 2, WeightScheme.EFFORT_FIRST)
        val ranked = result as WeightResult.Ranked
        assertEquals(listOf("Y", "X"), ranked.entries.map { it.id })
        assertNotNull(ranked.entries.first().contribution)
    }

    @Test
    fun `重复标识返回重名错误码`() {
        val dup = listOf(
            WeightItem("A", 0.6, 2.0),
            WeightItem("A", 0.7, 1.0)
        )
        val result = host.rank(dup, 2, WeightScheme.BALANCE_FIRST)
        assertEquals(WeightErrorCode.ID_DUPLICATE, (result as WeightResult.Rejected).code)
    }

    @Test
    fun `空统计计数与哨兵总分符合约定`() {
        val stats = RedpasteWeightStats.Empty
        assertEquals(0, stats.totalRank)
        assertEquals(0, stats.entryCount)
        assertTrue(stats.lastScore.isNaN())
        assertEquals(0.0, stats.rankRate(), 0.0001)
        assertTrue(stats.averageScore().isNaN())
    }

    @Test
    fun `统计件累计批次条目与方案分流`() {
        val ok = host.rank(sample, 3, WeightScheme.BALANCE_FIRST)
        val bad = host.rank(emptyList(), 3, WeightScheme.EFFORT_FIRST)
        var stats = RedpasteWeightStats.Empty
        stats = RedpasteWeightStats.record(stats, ok)
        stats = RedpasteWeightStats.record(stats, bad)
        assertEquals(2, stats.totalRank)
        assertEquals(3, stats.entryCount)
        assertEquals(1, stats.rejectedCount)
        assertEquals(1, stats.balanceFirstCount)
        assertEquals("C", stats.top1Id)
        assertEquals(WeightErrorCode.ITEM_EMPTY, stats.lastRejectedCode)
    }
}
