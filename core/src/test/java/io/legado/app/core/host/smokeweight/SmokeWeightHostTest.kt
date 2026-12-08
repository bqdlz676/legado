package io.legado.app.core.host.smokeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：正常 TopK、两套方案切换、贡献分解、并列兜底、空表/非法 K/全无效、
 * 极大/极微/NaN 边界、幂等与统计空态。
 */
class SmokeWeightHostTest {

    private fun sampleItems(): List<SmokeItem> = listOf(
        SmokeItem("A", 0.9, 0.5),
        SmokeItem("B", 0.5, 0.9),
        SmokeItem("C", 0.7, 0.7)
    )

    @Test
    fun `偏浓度方案榜首为高浓度条目`() {
        val host = SmokeWeightHost()
        val result = host.rank(sampleItems(), 3, WeightScheme.FLAME_FIRST)
        assertEquals(SmokeWeightError.OK, result.errorCode)
        assertEquals("A", result.ranks.first().id)
    }

    @Test
    fun `TopK 条数与请求一致`() {
        val host = SmokeWeightHost()
        val result = host.rank(sampleItems(), 2, WeightScheme.FLAME_FIRST)
        assertEquals(2, result.ranks.size)
        assertEquals(1, result.ranks.first().rank)
        assertEquals(2, result.ranks[1].rank)
    }

    @Test
    fun `贡献分解两分量相加等于总分`() {
        val host = SmokeWeightHost()
        val result = host.rank(sampleItems(), 3, WeightScheme.FLAME_FIRST)
        for (rank in result.ranks) {
            val sum = rank.fragranceShare + rank.burnRateShare
            assertEquals(rank.composite, sum, 1.0e-9)
            assertTrue(rank.fragranceShare >= 0.0)
            assertTrue(rank.burnRateShare >= 0.0)
        }
    }

    @Test
    fun `偏燃速方案榜首切换为高燃速条目`() {
        val host = SmokeWeightHost()
        val flame = host.rank(sampleItems(), 1, WeightScheme.FLAME_FIRST)
        val smoke = host.rank(sampleItems(), 1, WeightScheme.SMOKE_FIRST)
        assertEquals("A", flame.ranks.first().id)
        assertEquals("B", smoke.ranks.first().id)
    }

    @Test
    fun `并列分数按 id 升序兜底`() {
        val host = SmokeWeightHost()
        val tied = listOf(
            SmokeItem("E", 0.5, 0.5),
            SmokeItem("D", 0.5, 0.5)
        )
        val result = host.rank(tied, 2, WeightScheme.FLAME_FIRST)
        assertEquals("D", result.ranks[0].id)
        assertEquals("E", result.ranks[1].id)
    }

    @Test
    fun `空列表返回空表错误码`() {
        val host = SmokeWeightHost()
        val result = host.rank(emptyList(), 3, WeightScheme.FLAME_FIRST)
        assertEquals(SmokeWeightError.ERR_EMPTY, result.errorCode)
        assertTrue(result.ranks.isEmpty())
    }

    @Test
    fun `K 为零返回非法 K 错误码`() {
        val host = SmokeWeightHost()
        val result = host.rank(sampleItems(), 0, WeightScheme.FLAME_FIRST)
        assertEquals(SmokeWeightError.ERR_INVALID_K, result.errorCode)
    }

    @Test
    fun `K 为负返回非法 K 错误码`() {
        val host = SmokeWeightHost()
        val result = host.rank(sampleItems(), -2, WeightScheme.SMOKE_FIRST)
        assertEquals(SmokeWeightError.ERR_INVALID_K, result.errorCode)
    }

    @Test
    fun `K 大于条目数时返回全部条目`() {
        val host = SmokeWeightHost()
        val result = host.rank(sampleItems(), 50, WeightScheme.FLAME_FIRST)
        assertEquals(3, result.ranks.size)
    }

    @Test
    fun `含 NaN 条目被筛除其余条目正常参与`() {
        val host = SmokeWeightHost()
        val mixed = listOf(
            SmokeItem("A", 0.9, 0.5),
            SmokeItem("BAD", Double.NaN, 0.5)
        )
        val result = host.rank(mixed, 2, WeightScheme.FLAME_FIRST)
        assertEquals(SmokeWeightError.OK, result.errorCode)
        assertEquals(1, result.eligibleCount)
        assertEquals("A", result.ranks.first().id)
    }

    @Test
    fun `全部条目无效返回全无效错误码`() {
        val host = SmokeWeightHost()
        val bad = listOf(
            SmokeItem("X", Double.NaN, 0.2),
            SmokeItem("Y", 0.3, Double.POSITIVE_INFINITY)
        )
        val result = host.rank(bad, 2, WeightScheme.FLAME_FIRST)
        assertEquals(SmokeWeightError.ERR_ALL_INVALID, result.errorCode)
        assertTrue(result.ranks.isEmpty())
    }

    @Test
    fun `极大值归一后总分有限不溢出`() {
        val host = SmokeWeightHost()
        val huge = listOf(
            SmokeItem("H", 1.0e150, 0.5),
            SmokeItem("S", 0.2, 0.4)
        )
        val result = host.rank(huge, 2, WeightScheme.FLAME_FIRST)
        assertEquals(SmokeWeightError.OK, result.errorCode)
        assertTrue(result.ranks.first().composite.isFinite())
        assertTrue(result.ranks.last().composite in 0.0..1.0)
    }

    @Test
    fun `极微值条目仍参与排序且得低分`() {
        val host = SmokeWeightHost()
        val tiny = listOf(
            SmokeItem("NORM", 0.8, 0.8),
            SmokeItem("TINY", 1.0e-4, 1.0e-4)
        )
        val result = host.rank(tiny, 2, WeightScheme.FLAME_FIRST)
        assertEquals("NORM", result.ranks.first().id)
        assertTrue(result.ranks.last().composite < result.ranks.first().composite)
    }

    @Test
    fun `相同输入两次排序名次序列一致幂等`() {
        val host = SmokeWeightHost()
        val first = host.rank(sampleItems(), 3, WeightScheme.SMOKE_FIRST)
        val second = host.rank(sampleItems(), 3, WeightScheme.SMOKE_FIRST)
        assertEquals(first.ranks.map { it.id }, second.ranks.map { it.id })
    }

    @Test
    fun `统计累计条目与方案且空态全零`() {
        val fresh = SmokeWeightHost().snapshot()
        assertEquals(0L, fresh.rankCalls)
        assertEquals(0.0, fresh.averageItemsPerCall(), 1.0e-12)

        val host = SmokeWeightHost()
        host.rank(sampleItems(), 2, WeightScheme.FLAME_FIRST)
        host.rank(sampleItems(), 3, WeightScheme.SMOKE_FIRST)
        val stats = host.snapshot()
        assertEquals(2L, stats.rankCalls)
        assertEquals(6L, stats.totalItems)
        assertEquals(6L, stats.eligibleItems)
        assertEquals(5L, stats.deliveredTopK)
        assertEquals(1L, stats.countOf(WeightScheme.FLAME_FIRST))
        assertEquals(1L, stats.countOf(WeightScheme.SMOKE_FIRST))
        assertTrue(stats.eligibilityRate() > 0.0)
    }

    // 主路径：两项度量 0.0 为非负下限等号合法，不被剔出，归一后总分归零仍入排。
    @Test
    fun `zero measure lower bound eligible`() {
        val host = SmokeWeightHost()
        val result = host.rank(listOf(SmokeItem("Z", 0.0, 0.0)), 3, WeightScheme.FLAME_FIRST)
        assertEquals(SmokeWeightError.OK, result.errorCode)
        assertEquals(1, result.eligibleCount)
        assertEquals("Z", result.ranks.first().id)
        assertEquals(0.0, result.ranks.first().composite, 1.0e-9)
    }

    // 边界：K=1 为交付条数下限等号合法，TopK 返一条。
    @Test
    fun `k one lower bound returns single rank`() {
        val host = SmokeWeightHost()
        val result = host.rank(sampleItems(), 1, WeightScheme.FLAME_FIRST)
        assertEquals(SmokeWeightError.OK, result.errorCode)
        assertEquals(1, result.ranks.size)
    }
}
