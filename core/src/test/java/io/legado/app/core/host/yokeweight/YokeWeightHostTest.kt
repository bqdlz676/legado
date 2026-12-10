package io.legado.app.core.host.yokeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：正常排序、方案切换、分解合计、同分兜底、非法入参、幂等逐项覆盖。
 */
class YokeWeightHostTest {

    private fun sample(): List<YokeWeightEntry> {
        return listOf(
            YokeWeightEntry("A", load = 10.0, mileage = 100.0),
            YokeWeightEntry("B", load = 5.0, mileage = 500.0)
        )
    }

    private fun successStats(k: Int, scheme: WeightScheme): YokeWeightStats {
        val result = YokeWeightHost.rank(sample(), k, scheme)
        assertTrue("应当成功", result is WeightResult.Success)
        return (result as WeightResult.Success).stats
    }

    private fun failureCodeOf(entries: List<YokeWeightEntry>, k: Int): WeightErrorCode {
        val result = YokeWeightHost.rank(entries, k, WeightScheme.LOAD_FIRST)
        assertTrue("应当失败", result is WeightResult.Failure)
        return (result as WeightResult.Failure).check.code
    }

    @Test
    fun `载重优先方案下重载 A 居首`() {
        val stats = successStats(2, WeightScheme.LOAD_FIRST)
        assertEquals("A", stats.top.first().id)
        assertTrue(stats.isDescending())
    }

    @Test
    fun `里程优先方案下远途 B 居首`() {
        val stats = successStats(2, WeightScheme.MILEAGE_FIRST)
        assertEquals("B", stats.top.first().id)
    }

    @Test
    fun `TopK 截断返回条数不超过 K`() {
        val stats = successStats(1, WeightScheme.LOAD_FIRST)
        assertEquals(1, stats.returnedCount())
    }

    @Test
    fun `逐条贡献分解合计等于总分`() {
        val stats = successStats(2, WeightScheme.LOAD_FIRST)
        stats.top.forEach { assertTrue(it.contributionsAddUp()) }
    }

    @Test
    fun `同分按编号字典序兜底`() {
        val tied = listOf(
            YokeWeightEntry("van", load = 4.0, mileage = 40.0),
            YokeWeightEntry("car", load = 4.0, mileage = 40.0)
        )
        val stats = (YokeWeightHost.rank(tied, 2, WeightScheme.LOAD_FIRST)
            as WeightResult.Success).stats
        assertEquals("car", stats.top.first().id)
        assertEquals("van", stats.top[1].id)
    }

    @Test
    fun `空表判 E_EMPTY`() {
        assertEquals(WeightErrorCode.E_EMPTY, failureCodeOf(emptyList(), 3))
    }

    @Test
    fun `零 K 判 E_INVALID_K`() {
        assertEquals(WeightErrorCode.E_INVALID_K, failureCodeOf(sample(), 0))
    }

    @Test
    fun `负 K 判 E_INVALID_K`() {
        assertEquals(WeightErrorCode.E_INVALID_K, failureCodeOf(sample(), -2))
    }

    @Test
    fun `空编号判 E_BAD_ENTRY`() {
        val bad = listOf(YokeWeightEntry("  ", load = 1.0, mileage = 1.0))
        assertEquals(WeightErrorCode.E_BAD_ENTRY, failureCodeOf(bad, 1))
    }

    @Test
    fun `NaN 载重归一为零不崩溃`() {
        val withNan = listOf(
            YokeWeightEntry("A", load = Double.NaN, mileage = 10.0),
            YokeWeightEntry("B", load = 3.0, mileage = 20.0)
        )
        val stats = (YokeWeightHost.rank(withNan, 2, WeightScheme.LOAD_FIRST)
            as WeightResult.Success).stats
        assertEquals(2, stats.top.size)
    }

    @Test
    fun `重复排序幂等同序`() {
        val first = successStats(2, WeightScheme.LOAD_FIRST)
        val second = successStats(2, WeightScheme.LOAD_FIRST)
        assertEquals(first.top.map { it.id }, second.top.map { it.id })
    }

    @Test
    fun `名次从一起连续编号`() {
        val stats = successStats(2, WeightScheme.MILEAGE_FIRST)
        assertTrue(stats.ranksCompact())
    }

    @Test
    fun `归一化自身基准得一`() {
        assertEquals(1.0, YokeWeightHost.normalize(10.0, 10.0), 1e-12)
    }

    @Test
    fun `零基准归一回退零`() {
        assertEquals(0.0, YokeWeightHost.normalize(5.0, 0.0), 1e-12)
    }

    @Test
    fun `超上限归一压到一`() {
        assertEquals(1.0, YokeWeightHost.normalize(12.0, 10.0), 1e-12)
    }

    @Test
    fun `两套方案冠军对照齐全`() {
        val map = YokeWeightHost.championByScheme(sample())
        assertEquals("A", map[WeightScheme.LOAD_FIRST])
        assertEquals("B", map[WeightScheme.MILEAGE_FIRST])
    }

    @Test
    fun `单条目稳定取第一`() {
        val one = listOf(YokeWeightEntry("sole", load = 1.0, mileage = 1.0))
        val stats = (YokeWeightHost.rank(one, 5, WeightScheme.LOAD_FIRST)
            as WeightResult.Success).stats
        assertEquals("sole", stats.top.first().id)
        assertEquals(1, stats.top.first().rank)
    }

    @Test
    fun `上榜平均分等于总分除以条数`() {
        val stats = successStats(2, WeightScheme.LOAD_FIRST)
        assertEquals(stats.top.sumOf { it.total } / 2, stats.averageScore(), 1e-12)
    }

    @Test
    fun `单名上榜头名次名分差记零`() {
        val one = listOf(YokeWeightEntry("sole", load = 1.0, mileage = 1.0))
        val stats = (YokeWeightHost.rank(one, 5, WeightScheme.LOAD_FIRST)
            as WeightResult.Success).stats
        assertEquals(0.0, stats.leaderGap(), 1e-12)
    }

    @Test
    fun `负载重归一回退零`() {
        assertEquals(0.0, YokeWeightHost.normalize(-3.0, 10.0), 1e-12)
    }

    @Test
    fun `里程非正载重里程比回退零`() {
        val entry = YokeWeightEntry("Z", load = 10.0, mileage = 0.0)
        assertEquals(0.0, YokeWeightHost.loadMileageRatio(entry), 1e-12)
    }

    @Test
    fun `满分折算百分制为一百`() {
        assertEquals(100.0, YokeWeightHost.toPercent(1.0), 1e-12)
    }

    @Test
    fun `可用条目剔除坏编号与有限负值`() {
        val entries = listOf(
            YokeWeightEntry("A", load = 3.0, mileage = 20.0),
            YokeWeightEntry("  ", load = 1.0, mileage = 1.0),
            YokeWeightEntry("B", load = Double.NaN, mileage = 5.0)
        )
        assertEquals(1, YokeWeightHost.usableCount(entries))
    }

    @Test
    fun `两套方案权重之和均为一`() {
        assertTrue(YokeWeightHost.weightsBalanced())
    }
}
