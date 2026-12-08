package io.legado.app.core.host.steamventweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 双权重包测试：覆盖排序正例、两套方案切换、TopK 截断、贡献分解、非法入参与幂等。

class SteamventweightHostTest {

    private val host = SteamventweightHost()

    // 候选：A 高通量高耗篾，B 中通量低耗篾，C 低通量高耗篾。
    private fun sampleItems(): List<VentItem> = listOf(
        VentItem("A", 100.0, 5.0),
        VentItem("B", 80.0, 4.0),
        VentItem("C", 20.0, 8.0),
    )

    // 均衡方案下 A 通量优势占先，首名为 A。
    @Test
    fun `均衡方案首名高通量`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val ranked = r as RankResult.Ranked
        assertEquals("A", ranked.ordered.first().itemId)
    }

    // 省篾优先方案下 B 耗篾优势翻盘，首名变为 B：方案切换改变位次。
    @Test
    fun `省篾方案首名低耗篾`() {
        val r = host.rank(sampleItems(), WeightScheme.BAMBOO_SAVING, 3)
        val ranked = r as RankResult.Ranked
        assertEquals("B", ranked.ordered.first().itemId)
    }

    // TopK 截断：K=2 只回两条，名次从 1 起编。
    @Test
    fun `TopK 截断为两条`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        val ranked = r as RankResult.Ranked
        assertEquals(2, ranked.returnedCount)
        assertEquals(1, ranked.ordered.first().rank)
        assertEquals(2, ranked.ordered.last().rank)
    }

    // 贡献分解：每条蒸汽段占比与耗篾段占比之和约为 1。
    @Test
    fun `两段占比之和归一`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 3) as RankResult.Ranked
        for (b in r.ordered) {
            assertEquals(1.0, b.steamShare + b.bambooShare, 1e-9)
        }
    }

    // 空候选：记 EMPTY_CANDIDATES，不抛异常。
    @Test
    fun `空候选判非法`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(WeightErrorCode.EMPTY_CANDIDATES, (r as RankResult.Invalid).errorCode)
    }

    // 通量 NaN：记 ITEM_NAN。
    @Test
    fun `通量 NaN 判非法`() {
        val items = listOf(VentItem("X", Double.NaN, 3.0))
        val r = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(WeightErrorCode.ITEM_NAN, (r as RankResult.Invalid).errorCode)
    }

    // 负通量：记 FLUX_NEGATIVE。
    @Test
    fun `负通量判非法`() {
        val items = listOf(VentItem("X", -2.0, 3.0))
        val r = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(WeightErrorCode.FLUX_NEGATIVE, (r as RankResult.Invalid).errorCode)
    }

    // 负耗篾：记 BAMBOO_NEGATIVE。
    @Test
    fun `负耗篾判非法`() {
        val items = listOf(VentItem("X", 6.0, -1.0))
        val r = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(WeightErrorCode.BAMBOO_NEGATIVE, (r as RankResult.Invalid).errorCode)
    }

    // K 为零：记 K_INVALID。
    @Test
    fun `零 K 判非法`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 0)
        assertEquals(WeightErrorCode.K_INVALID, (r as RankResult.Invalid).errorCode)
    }

    // 单候选：出榜一条，分解完整。
    @Test
    fun `单候选出榜`() {
        val r = host.rank(listOf(VentItem("S", 9.0, 2.0)), WeightScheme.BALANCED, 5)
        val ranked = r as RankResult.Ranked
        assertEquals(1, ranked.returnedCount)
        assertEquals("S", ranked.ordered.first().itemId)
    }

    // 幂等：同一候选同方案排两次，榜单逐字相等。
    @Test
    fun `两次排序结果一致`() {
        val a = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val b = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(a, b)
    }

    // 同分兜底：指标相同时按编号升序，榜单确定可复现。
    @Test
    fun `同分按编号升序`() {
        val items = listOf(VentItem("b", 50.0, 3.0), VentItem("a", 50.0, 3.0))
        val r = host.rank(items, WeightScheme.BALANCED, 2) as RankResult.Ranked
        assertEquals("a", r.ordered.first().itemId)
    }

    // 全零通量：最大通量为零不归一除零，通量段记 0，不抛异常。
    @Test
    fun `全零通量不除零`() {
        val items = listOf(VentItem("z1", 0.0, 2.0), VentItem("z2", 0.0, 4.0))
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertTrue(r is RankResult.Ranked)
    }

    // 占比区间：每条两段占比都落在 0 到 1 之间。
    @Test
    fun `占比落在零一区间`() {
        val r = host.rank(sampleItems(), WeightScheme.BAMBOO_SAVING, 3) as RankResult.Ranked
        for (b in r.ordered) {
            assertTrue(b.steamShare in 0.0..1.0)
            assertTrue(b.bambooShare in 0.0..1.0)
        }
    }

    // 双方案对照：返回均衡与省篾优先两个键，各自出榜。
    @Test
    fun `双方案对照各出一榜`() {
        val map = host.compareSchemes(sampleItems(), 3)
        assertEquals(2, map.size)
        assertTrue(map[WeightScheme.BALANCED] is RankResult.Ranked)
        assertTrue(map[WeightScheme.BAMBOO_SAVING] is RankResult.Ranked)
    }

    // K 大于候选数：全量返回，不补空位。
    @Test
    fun `K 超候选全量返回`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 10) as RankResult.Ranked
        assertEquals(3, r.returnedCount)
    }

    // 统计累计：一条出榜一条非法，方案名与非法次数分别落位。
    @Test
    fun `统计累计出榜与非法`() {
        val acc = WeightStatsAccumulator()
        acc.record(host.rank(sampleItems(), WeightScheme.BALANCED, 3))
        acc.record(host.rank(emptyList(), WeightScheme.BALANCED, 3))
        val snap = acc.snapshot()
        assertEquals(1, snap.rankedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals("均衡", snap.lastSchemeLabel)
    }

    // 主路径：TopK 取 1 为合法下限等号，出榜一条。
    @Test
    fun `topK one lower bound returns single`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 1)
        val ranked = r as RankResult.Ranked
        assertEquals(1, ranked.returnedCount)
        assertEquals(1, ranked.ordered.first().rank)
    }

    // 边界：耗篾 0.0 为非负下限等号合法，不判负耗篾，正常入排出榜。
    @Test
    fun `zero bamboo cost lower bound accepted`() {
        val r = host.rank(listOf(VentItem("X", 10.0, 0.0)), WeightScheme.BALANCED, 3)
        val ranked = r as RankResult.Ranked
        assertEquals("X", ranked.ordered.first().itemId)
        assertEquals(1, ranked.returnedCount)
    }
}
