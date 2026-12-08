package io.legado.app.core.host.saltbrickweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖正常排行、TopK 截断、非法入参、贡献分解、幂等与并列确定性。
 * 占比分解用例核对两段加总，防止归一化口径漂移。
 */
class SaltbrickWeightHostTest {

    private val host = SaltbrickWeightHost()

    private fun sampleItems(): List<SaltpanYield> = listOf(
        SaltpanYield("a", 100.0, 10.0),
        SaltpanYield("b", 200.0, 6.0),
        SaltpanYield("c", 150.0, 14.0)
    )

    @Test
    fun `正常排行综合分降序`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(RANK_OK, r.errorCode)
        val composites = r.rows.map { it.composite }
        assertEquals(composites.sortedDescending(), composites)
    }

    @Test
    fun `出盐优先方案出盐高者靠前`() {
        val items = listOf(
            SaltpanYield("low-cycle", 80.0, 2.0),
            SaltpanYield("high-yield", 200.0, 12.0)
        )
        val r = host.rank(items, WeightScheme.YIELD_FIRST, 2)
        assertEquals("high-yield", r.rows.first().id)
    }

    @Test
    fun `均衡方案双高者靠前`() {
        val items = listOf(
            SaltpanYield("weak", 80.0, 12.0),
            SaltpanYield("strong", 180.0, 5.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("strong", r.rows.first().id)
    }

    @Test
    fun `TopK 截断条数等于 k`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
    }

    @Test
    fun `K 大于列表长度返回全部`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 99)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `K 小于等于零 TopK 为空`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 0)
        assertTrue(r.topK.isEmpty())
    }

    @Test
    fun `空列表返回空批次错误码`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 5)
        assertEquals(RANK_EMPTY, r.errorCode)
        assertTrue(r.rows.isEmpty())
    }

    @Test
    fun `NaN 条目返回数值错误码`() {
        val items = listOf(SaltpanYield("a", Double.NaN, 6.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(RANK_NUMERIC, r.errorCode)
    }

    @Test
    fun `负出盐量返回负数错误码`() {
        val items = listOf(SaltpanYield("a", -10.0, 6.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1)
        assertEquals(RANK_NEGATIVE, r.errorCode)
    }

    // 边界值：档位判定 `composite >= 0.7` 靠前、`>= 0.4` 中游（Host:97-98），包容性；
    // 手算：0.7 恰靠前、0.69 落中游、0.4 恰中游、0.39 落偏后。
    @Test
    fun `综合分档位 零点七 与 零点四 边界归属`() {
        assertEquals(ScoreBand.STRONG, host.compositeBand(0.7))
        assertEquals(ScoreBand.MIDDLE, host.compositeBand(0.69))
        assertEquals(ScoreBand.MIDDLE, host.compositeBand(0.4))
        assertEquals(ScoreBand.WEAK, host.compositeBand(0.39))
    }

    // 特殊值：正无穷周期被判数值非法（不被夹紧，validate 先于归一拦截）；负周期归负数非法。
    @Test
    fun `无穷周期归数值非法负周期归负数非法`() {
        val inf = host.rank(
            listOf(SaltpanYield("a", 100.0, Double.POSITIVE_INFINITY)),
            WeightScheme.BALANCED, 1
        )
        assertEquals(RANK_NUMERIC, inf.errorCode)
        val negCycle = host.rank(
            listOf(SaltpanYield("a", 100.0, -6.0)),
            WeightScheme.BALANCED, 1
        )
        assertEquals(RANK_NEGATIVE, negCycle.errorCode)
    }

    @Test
    fun `两段贡献占比之和约等于一`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        for (row in r.rows) {
            if (row.composite > 0.0) {
                assertEquals(1.0, host.shareSum(row), 1e-9)
            }
        }
    }

    @Test
    fun `最大出盐归一化为一`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val topYield = r.rows.maxByOrNull { it.rawYield }!!
        assertEquals(1.0, topYield.normYield, 1e-9)
    }

    @Test
    fun `周期最短者周期归一化分最高`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val shortest = r.rows.minByOrNull { it.rawCycle }!!
        // 周期归一以最大周期 14 为分母（非 min-max 跨度）：(14-6)/14=4/7≈0.5714，最短者得分最高但不到 1。
        assertEquals(0.5714285714285714, shortest.normCycle, 1e-9)
    }

    @Test
    fun `幂等同输入两次排行一致`() {
        val a = host.rank(sampleItems(), WeightScheme.YIELD_FIRST, 3)
        val b = host.rank(sampleItems(), WeightScheme.YIELD_FIRST, 3)
        assertEquals(a.rows.map { it.id }, b.rows.map { it.id })
    }

    @Test
    fun `两套方案权重和均为一`() {
        val stats = SaltbrickWeightStats()
        assertTrue(stats.schemesWeightValid())
    }

    @Test
    fun `并列时按 id 升序结果确定`() {
        val items = listOf(
            SaltpanYield("z", 100.0, 10.0),
            SaltpanYield("a", 100.0, 10.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", r.rows.first().id)
    }

    @Test
    fun `方案对比两行各有榜首`() {
        val stats = SaltbrickWeightStats()
        val rows = stats.compareSchemes(sampleItems())
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.topId.isNotEmpty() })
    }

    @Test
    fun `空批次统计返回零值`() {
        val stats = SaltbrickWeightStats()
        assertEquals(0.0, stats.totalYield(emptyList()), 1e-9)
        assertEquals(0.0, stats.avgCycle(emptyList()), 1e-9)
    }
}
