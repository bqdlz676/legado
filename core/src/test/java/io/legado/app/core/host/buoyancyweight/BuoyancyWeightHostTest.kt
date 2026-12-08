package io.legado.app.core.host.buoyancyweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * buoyancyweight 单测（JUnit4）。
 * 覆盖：正常排序、两套权重方案切换、TopK 截断、空队列、非法条目、除零兜底、
 * 贡献分解占比、等指标中性分、幂等、空态汇总、同分排序。
 */
class BuoyancyWeightHostTest {

    private fun item(id: String, poles: Int, load: Double) =
        BuoyancyWeightItem(id = id, poleCount = poles, ratedLoadKg = load, lengthM = 6.0, widthM = 1.5)

    @Test
    fun `浮载比高的筏次排在前面`() {
        val result = BuoyancyWeightHost.rank(listOf(item("B", 20, 160.0), item("A", 10, 100.0)))
        assertEquals(BuoyancyWeightRankResult.CODE_OK, result.errorCode)
        assertEquals("A", result.all.first().item.id)
    }

    @Test
    fun `均衡方案正常出榜`() {
        val result = BuoyancyWeightHost.rank(listOf(item("A", 10, 100.0)), WeightScheme.BALANCED)
        assertEquals(WeightScheme.BALANCED, result.scheme)
        assertEquals(1, result.all.size)
    }

    @Test
    fun `省竹优先方案下少竹筏次排到前面`() {
        // C：30 根 / 300（比 10）；D：10 根 / 80（比 8）。省竹权重高时 D 反超。
        val result = BuoyancyWeightHost.rank(
            listOf(item("C", 30, 300.0), item("D", 10, 80.0)),
            WeightScheme.BAMBOO_SAVING,
        )
        assertEquals("D", result.all.first().item.id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val items = (1..5).map { item("R$it", 10 + it, 80.0 + it * 10) }
        val result = BuoyancyWeightHost.rank(items, topK = 2)
        assertEquals(2, result.topK.size)
        assertEquals(5, result.all.size)
    }

    @Test
    fun `空队列返回空兜底错误码`() {
        val result = BuoyancyWeightHost.rank(emptyList())
        assertEquals(BuoyancyWeightRankResult.CODE_EMPTY, result.errorCode)
        assertTrue(result.all.isEmpty())
    }

    @Test
    fun `非法条目被过滤全非法时返回错误码`() {
        val bad = item("X", -5, 100.0)
        val result = BuoyancyWeightHost.rank(listOf(bad))
        assertEquals(BuoyancyWeightRankResult.CODE_INVALID_ITEM, result.errorCode)
    }

    @Test
    fun `浮载比对零根数返回零不除零`() {
        assertEquals(0.0, BuoyancyWeightHost.buoyRatio(item("Z", 0, 100.0)), 1e-9)
    }

    @Test
    fun `同一队列两次排序结果一致满足幂等`() {
        val items = listOf(item("A", 10, 100.0), item("B", 20, 160.0))
        assertEquals(BuoyancyWeightHost.rank(items), BuoyancyWeightHost.rank(items))
    }

    @Test
    fun `逐条贡献两段占比之和约为一`() {
        val result = BuoyancyWeightHost.rank(listOf(item("A", 10, 100.0), item("B", 20, 160.0)))
        assertEquals(2, result.all.size)
        // A 合成分 1.0，两段占比之和为 1.0
        assertEquals(1.0, result.all[0].buoyShare + result.all[0].costShare, 1e-9)
        // B 归一两项均 0、合成分 0；按禁除零口径两段占比都记 0，和为 0.0（BuoyancyWeightHost:96-97）
        assertEquals(0.0, result.all[1].buoyShare + result.all[1].costShare, 1e-9)
    }

    @Test
    fun `两项指标完全相等时取中性分不产生 NaN`() {
        val result = BuoyancyWeightHost.rank(listOf(item("A", 10, 100.0), item("B", 10, 100.0)))
        for (score in result.all) {
            assertTrue(score.composite.isFinite())
            assertTrue(score.buoyScore in 0.0..1.0)
            assertTrue(score.costScore in 0.0..1.0)
        }
    }

    @Test
    fun `排名序号从一连续到队列长度`() {
        val items = (1..3).map { item("R$it", 10, 90.0 + it) }
        val result = BuoyancyWeightHost.rank(items)
        assertEquals(listOf(1, 2, 3), result.all.map { it.rank })
    }

    @Test
    fun `空榜单汇总返回归零兜底`() {
        val result = BuoyancyWeightHost.rank(emptyList())
        val stats = BuoyancyWeightStatsHost.summarize(result)
        assertEquals(0, stats.total)
        assertEquals("", stats.topId)
        assertEquals(0.0, BuoyancyWeightStatsHost.cohortRatio(result), 1e-9)
    }

    @Test
    fun `汇总记录榜首编号与总用竹根数`() {
        val result = BuoyancyWeightHost.rank(listOf(item("A", 10, 100.0), item("B", 20, 160.0)))
        val stats = BuoyancyWeightStatsHost.summarize(result)
        assertEquals("A", stats.topId)
        assertEquals(30, stats.totalPoles)
    }

    @Test
    fun `队列整批浮载比按总载重除以总根数`() {
        val result = BuoyancyWeightHost.rank(listOf(item("A", 10, 100.0), item("B", 10, 100.0)))
        assertEquals(10.0, BuoyancyWeightStatsHost.cohortRatio(result), 1e-9)
    }

    @Test
    fun `未知方案名称回落到均衡`() {
        assertEquals(WeightScheme.BALANCED, WeightScheme.fromName("unknown"))
        assertEquals(WeightScheme.BAMBOO_SAVING, WeightScheme.fromName("bamboo_saving"))
    }

    @Test
    fun `同分按编号升序兜底保证榜单确定`() {
        val result = BuoyancyWeightHost.rank(listOf(item("B", 10, 100.0), item("A", 10, 100.0)))
        assertEquals("A", result.all.first().item.id)
    }

    // 手算：合法判定载重 `>= 0.0`，0.0 不小于零，含边界；单条零载重筏次落合法榜。
    @Test
    fun `载重为零的条目仍合法`() {
        val result = BuoyancyWeightHost.rank(listOf(item("零", 10, 0.0)))
        assertEquals(BuoyancyWeightRankResult.CODE_OK, result.errorCode)
        assertEquals(1, result.all.size)
    }

    // 手算：分档 `ratio < 8` 低载、`ratio < 12` 中载、其余高载；8.0 与 12.0 均不命中下界。
    // 10 根 ×80kg=8.0 归中载比，10 根 ×120kg=12.0 归高载比。
    @Test
    fun `浮载比分档界八与十二含边界`() {
        val result = BuoyancyWeightHost.rank(
            listOf(item("甲", 10, 80.0), item("乙", 10, 120.0)),
        )
        val buckets = BuoyancyWeightStatsHost.ratioBuckets(result)
        assertEquals(1, buckets["中载比"])
        assertEquals(1, buckets["高载比"])
    }

    // 手算：isValid 要求载重有限，+Inf 判非法；单条全非法落 CODE_INVALID_ITEM。
    @Test
    fun `载重为正无穷被判非法`() {
        val result = BuoyancyWeightHost.rank(listOf(item("Inf", 10, Double.POSITIVE_INFINITY)))
        assertEquals(BuoyancyWeightRankResult.CODE_INVALID_ITEM, result.errorCode)
    }

    // 手算：过滤判定 `buoyRatio >= minRatio`，等于阈值保留；10 根 ×80kg=8.0 恰等于 8.0 留榜，
    // 10 根 ×70kg=7.0 低于阈值被滤除。
    @Test
    fun `过滤阈值恰为浮载比时保留`() {
        val kept = BuoyancyWeightHost.filterByMinRatio(
            listOf(item("甲", 10, 80.0), item("乙", 10, 70.0)),
            8.0,
        )
        assertEquals(1, kept.size)
        assertEquals("甲", kept[0].id)
    }
}
