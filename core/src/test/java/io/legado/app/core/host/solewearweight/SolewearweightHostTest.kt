package io.legado.app.core.host.solewearweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host 测试：覆盖排序、TopK 截断、贡献分解、方案切换、非法值兜底与幂等。
 * 为什么归一化与贡献分解分开断言：两段口径独立，混在一起失败时难定位。
 */
class SolewearweightHostTest {

    private val host = SolewearweightHost()
    private val stats = SolewearweightStats()

    private fun sample() = listOf(
        SolewearweightItem("a", "厚底耐穿鞋", 100.0, 12.0),
        SolewearweightItem("b", "省工薄底鞋", 55.0, 2.0),
        SolewearweightItem("c", "中等鞋款", 75.0, 6.0)
    )

    /** 均衡方案：综合分降序排列。 */
    @Test
    fun `均衡方案综合分降序`() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 3)
        val composites = result.entries.map { it.composite }
        assertEquals(composites, composites.sortedDescending())
    }

    /** 方案切换：耐穿优先下榜首与均衡方案换位。 */
    @Test
    fun `两套方案榜首可换位`() {
        val balanced = host.rank(sample(), WeightScheme.BALANCED, 1).entries.first()
        val durable = host.rank(sample(), WeightScheme.DURABILITY_FIRST, 1).entries.first()
        assertTrue(balanced.item.id != durable.item.id)
    }

    /** TopK 截断：三条取前两条。 */
    @Test
    fun `TopK 截断到指定条数`() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.entries.size)
        assertEquals(1, result.entries.first().rank)
    }

    /** K 超上限：截断到全量，不抛异常。 */
    @Test
    fun `K 超大自动截断`() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 99)
        assertEquals(3, result.entries.size)
    }

    /** K 小于 1：兜底取第一条。 */
    @Test
    fun `K 小于一兜底`() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 0)
        assertEquals(1, result.entries.size)
    }

    /** 贡献分解：两段占比之和应约等于 1。 */
    @Test
    fun `两段贡献占比合计归一`() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 3)
        result.entries.forEach { entry ->
            assertEquals(1.0, entry.durabilityShare + entry.workShare, 1e-9)
        }
    }

    /** 工时归一：最省工条目满分，最费工条目零分。 */
    @Test
    fun `工时得分按优劣归一`() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 3)
        val fastest = result.entries.first { it.item.id == "b" }
        val slowest = result.entries.first { it.item.id == "a" }
        assertEquals(100.0, fastest.workScore, 1e-9)
        assertEquals(0.0, slowest.workScore, 1e-9)
    }

    /** 全员工时相同：工时段全部满分，不除零。 */
    @Test
    fun `工时无差别全部满分`() {
        val same = listOf(
            SolewearweightItem("x", "甲", 80.0, 5.0),
            SolewearweightItem("y", "乙", 60.0, 5.0)
        )
        val result = host.rank(same, WeightScheme.BALANCED, 2)
        assertTrue(result.entries.all { it.workScore == 100.0 })
    }

    /** 空清单：返回空结果对象，不抛异常。 */
    @Test
    fun `空清单返回空结果`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(result.entries.isEmpty())
    }

    /** 单条目：排名为 1。 */
    @Test
    fun `单条目排名第一`() {
        val one = listOf(SolewearweightItem("z", "单件", 70.0, 4.0))
        val result = host.rank(one, WeightScheme.DURABILITY_FIRST, 1)
        assertEquals(1, result.entries.first().rank)
    }

    /** 幂等：排序不改动原清单，重复调用次序一致。 */
    @Test
    fun `排序不改原清单且可复现`() {
        val original = sample()
        val first = host.rank(original, WeightScheme.BALANCED, 3)
        val second = host.rank(original, WeightScheme.BALANCED, 3)
        assertEquals(original.map { it.id }, sample().map { it.id })
        assertEquals(first.entries.map { it.item.id }, second.entries.map { it.item.id })
    }

    /** 综合分全零：占比兜底零，不出现 NaN。 */
    @Test
    fun `零综合分占比兜底`() {
        val zero = listOf(SolewearweightItem("q", "全零", 0.0, 10.0))
        val result = host.rank(zero, WeightScheme.BALANCED, 1)
        val entry = result.entries.first()
        assertEquals(0.0, entry.composite, 1e-9)
        assertEquals(0.0, entry.durabilityShare, 1e-9)
        assertEquals(0.0, entry.workShare, 1e-9)
    }

    /** 工时为 NaN：按最差工时兜底零分，排序不崩。 */
    @Test
    fun `非法工时兜底零分`() {
        val bad = listOf(
            SolewearweightItem("bad", "工时缺失", 80.0, Double.NaN),
            SolewearweightItem("good", "工时正常", 70.0, 3.0)
        )
        val result = host.rank(bad, WeightScheme.BALANCED, 2)
        val badEntry = result.entries.first { it.item.id == "bad" }
        assertEquals(0.0, badEntry.workScore, 1e-9)
    }

    /** 批次统计：综合分均值与榜首标识。 */
    @Test
    fun `批次均值与榜首统计`() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(result)
        assertEquals(3, summary.entryCount)
        assertTrue(summary.averageComposite > 0.0)
        assertTrue(summary.topId.isNotEmpty())
    }

    /** 两套方案权重和均为 1。 */
    @Test
    fun `方案权重自检通过`() {
        assertTrue(stats.weightsValid(WeightScheme.BALANCED))
        assertTrue(stats.weightsValid(WeightScheme.DURABILITY_FIRST))
    }

    /** 方案对照：样例在两套方案下榜首换位。 */
    @Test
    fun `方案榜首换位判定`() {
        assertTrue(stats.topChangesUnderSchemes(sample(), host))
    }

    /** 耐穿指数越界：钳到满分，不照单全收。 */
    @Test
    fun `耐穿指数越界截断`() {
        val score = host.durabilityScore(150.0)
        assertEquals(100.0, score, 1e-9)
        assertFalse(score > 100.0)
    }

    // 主路径：耐穿指数 0.0 为下限等号合法，不被钳制，得分归零。
    @Test
    fun `耐穿零分下限等号不钳`() {
        val score = host.durabilityScore(0.0)
        assertEquals(0.0, score, 1e-9)
    }

    // 边界：耐穿指数 100.0 为上限等号合法，不被钳制，仍为满分。
    @Test
    fun `耐穿满分上限等号不钳`() {
        val score = host.durabilityScore(100.0)
        assertEquals(100.0, score, 1e-9)
    }
}
