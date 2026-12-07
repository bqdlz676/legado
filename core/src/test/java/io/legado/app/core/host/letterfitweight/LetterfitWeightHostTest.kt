package io.legado.app.core.host.letterfitweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序主机测试：覆盖降序、TopK、两套方案切换、贡献分解、空态与幂等。
 */
class LetterfitWeightHostTest {

    private val host = LetterfitWeightHost()

    private val items = listOf(
        LetterfitWeightItem("a", 0.9, 0.9),
        LetterfitWeightItem("b", 0.5, 0.1),
        LetterfitWeightItem("c", 0.7, 0.5)
    )

    @Test
    fun `排序结果按总分降序`() {
        val ranks = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        for (i in 1 until ranks.size) {
            assertTrue(ranks[i - 1].totalScore >= ranks[i].totalScore)
        }
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val ranks = host.rank(items, 2, WeightScheme.BALANCE_FIRST)
        assertEquals(2, ranks.size)
    }

    @Test
    fun `K 大于条目数返回全部条目`() {
        val ranks = host.rank(items, 99, WeightScheme.BALANCE_FIRST)
        assertEquals(3, ranks.size)
    }

    @Test
    fun `空列表排序返回空表不抛异常`() {
        assertTrue(host.rank(emptyList(), 3, WeightScheme.BALANCE_FIRST).isEmpty())
    }

    @Test
    fun `均衡优先方案下高均衡条目靠前`() {
        val ranks = host.rank(items, 1, WeightScheme.BALANCE_FIRST)
        assertEquals("a", ranks.first().id)
    }

    @Test
    fun `省金优先方案下低金耗条目靠前`() {
        val ranks = host.rank(items, 1, WeightScheme.GOLD_SAVER)
        assertEquals("b", ranks.first().id)
    }

    @Test
    fun `每条贡献占比之和接近一`() {
        val ranks = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        ranks.forEach {
            val sum = it.balanceShare + it.goldShare
            assertTrue(sum >= 1.0 - 1e-9)
            assertTrue(sum <= 1.0 + 1e-9)
        }
    }

    @Test
    fun `双零条目贡献占比平分不除零`() {
        val ranks = host.rank(listOf(LetterfitWeightItem("z", 0.0, 1.0)), 1, WeightScheme.BALANCE_FIRST)
        assertEquals(0.5, ranks.first().balanceShare, 1e-9)
        assertEquals(0.5, ranks.first().goldShare, 1e-9)
    }

    @Test
    fun `两套方案排序结果可切换`() {
        val balanceOrder = host.rank(items, 3, WeightScheme.BALANCE_FIRST).map { it.id }
        val goldOrder = host.rank(items, 3, WeightScheme.GOLD_SAVER).map { it.id }
        assertTrue(balanceOrder != goldOrder)
    }

    @Test
    fun `占比字段落在零到一之间`() {
        val ranks = host.rank(items, 3, WeightScheme.GOLD_SAVER)
        ranks.forEach {
            assertTrue(it.balanceShare in 0.0..1.0)
            assertTrue(it.goldShare in 0.0..1.0)
        }
    }

    @Test
    fun `同一输入两次排序等值幂等`() {
        val first = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        val second = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        assertEquals(first, second)
    }

    @Test
    fun `排序结果保留原始条目标识`() {
        val ranks = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        assertEquals(setOf("a", "b", "c"), ranks.map { it.id }.toSet())
    }

    @Test
    fun `越界分数钳制到零到一`() {
        val ranks = host.rank(listOf(LetterfitWeightItem("x", 5.0, -2.0)), 1, WeightScheme.GOLD_SAVER)
        assertEquals(1.0, ranks.first().balance, 1e-9)
        assertEquals(0.0, ranks.first().gold, 1e-9)
    }

    @Test
    fun `两方案反转对数可计算`() {
        val inversions = host.inversionBetweenSchemes(items)
        assertTrue(inversions >= 0)
    }

    @Test
    fun `K 为零返回空表`() {
        assertTrue(host.rank(items, 0, WeightScheme.BALANCE_FIRST).isEmpty())
    }

    @Test
    fun `统计快照平均分与 Top1 一致`() {
        val ranks = host.rank(items, 3, WeightScheme.BALANCE_FIRST)
        val snap = LetterfitWeightStats().summarize(ranks)
        assertEquals("a", snap.top1Id)
        assertTrue(snap.sharesSumNearOne)
    }
}
