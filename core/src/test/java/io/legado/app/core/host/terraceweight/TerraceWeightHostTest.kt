package io.legado.app.core.host.terraceweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 廊庑权重测试：覆盖两套方案排序、TopK、贡献分解、归一化夹持、非法值兜底、幂等与空态。
 */
class TerraceWeightHostTest {

    private val host = TerraceWeightHost()

    private fun sampleEntries() = listOf(
        WeightEntry("a", 10.0, 0),
        WeightEntry("b", 5.0, TIER_ORDINAL_MAX),
        WeightEntry("c", 2.0, 2)
    )

    /** 规整方案：通长六成、台基四成，排序为 b、a、c */
    @Test
    fun regular_order() {
        val result = host.rank(sampleEntries(), WeightScheme.REGULAR)
        assertEquals(listOf("b", "a", "c"), result.items.map { it.id })
    }

    /** 崇隆方案：台基段权重抬高，b 的台基段得分高于规整方案 */
    @Test
    fun lofty_tier_weight_higher() {
        val regular = host.rank(sampleEntries(), WeightScheme.REGULAR).items.first()
        val lofty = host.rank(sampleEntries(), WeightScheme.LOFTY).items.first()
        assertTrue(lofty.tierSegment > regular.tierSegment)
        assertEquals("b", lofty.id)
    }

    /** TopK 条数：默认取前三，条数不超过全量 */
    @Test
    fun topK_count() {
        val result = host.rank(sampleEntries(), WeightScheme.REGULAR, 2)
        assertEquals(2, result.topK.size)
    }

    /** 贡献分解：每条两段得分之和等于总分 */
    @Test
    fun decomposition_sum_equals_score() {
        val result = host.rank(sampleEntries(), WeightScheme.REGULAR)
        result.items.forEach {
            assertEquals(it.score, it.lengthSegment + it.tierSegment, 1e-9)
        }
    }

    /** 空态：空条目列表返回空结果，不抛异常 */
    @Test
    fun empty_list_result() {
        val result = host.rank(emptyList(), WeightScheme.REGULAR)
        assertTrue(result.items.isEmpty())
        assertTrue(result.topK.isEmpty())
        assertEquals(0, result.sourceCount)
    }

    /** 极大通长归一化后不超过 1.0，不产生越界分值 */
    @Test
    fun huge_length_norm_clamped() {
        val entries = listOf(WeightEntry("x", 1e12, 1), WeightEntry("y", 3.0, 1))
        val result = host.rank(entries, WeightScheme.REGULAR)
        assertTrue(result.items.first().lengthSegment <= WeightScheme.REGULAR.lengthWeight + 1e-9)
    }

    /** 非法通长：NaN 兜底为零分通长段 */
    @Test
    fun nan_length_zero() {
        val entry = WeightEntry("x", Double.NaN, 2)
        val scored = host.scoreOne(entry, WeightScheme.REGULAR, 10.0)
        assertEquals(0.0, scored.lengthSegment, 1e-9)
    }

    /** 层级夹持：越高档序数按上限归一化，越低按零归一化 */
    @Test
    fun ordinal_clamp() {
        assertEquals(TIER_ORDINAL_MAX, host.clampOrdinal(9))
        assertEquals(0, host.clampOrdinal(-1))
    }

    /** 方案可切换：同一批条目两套方案的权重系数不同 */
    @Test
    fun scheme_switchable() {
        val regular = host.rank(sampleEntries(), WeightScheme.REGULAR)
        val lofty = host.rank(sampleEntries(), WeightScheme.LOFTY)
        assertEquals(WeightScheme.REGULAR, regular.scheme)
        assertEquals(WeightScheme.LOFTY, lofty.scheme)
        assertTrue(WeightScheme.LOFTY.tierWeight > WeightScheme.REGULAR.tierWeight)
    }

    /** 幂等：同一批条目同一方案两次排序次序一致 */
    @Test
    fun rank_idempotent() {
        val first = host.rank(sampleEntries(), WeightScheme.REGULAR)
        val second = host.rank(sampleEntries(), WeightScheme.REGULAR)
        assertEquals(first.items.map { it.id }, second.items.map { it.id })
    }

    /** 汇总：均分、最高分与榜首标识正确 */
    @Test
    fun summarize_stats() {
        val result = host.rank(sampleEntries(), WeightScheme.REGULAR)
        val stats = TerraceWeightStats().summarize(result)
        assertEquals(3, stats.sourceCount)
        assertEquals("b", stats.top1Id)
        assertTrue(stats.maxScore >= stats.meanScore)
        assertNotNull(stats.schemeLabel)
    }

    /** 并列稳定：同分时按标识升序兜底，次序可复现 */
    @Test
    fun tie_order_stable() {
        val entries = listOf(WeightEntry("z", 4.0, 1), WeightEntry("a", 4.0, 1))
        val result = host.rank(entries, WeightScheme.REGULAR)
        assertEquals(listOf("a", "z"), result.items.map { it.id })
    }

    /** 极微通长兜底：接近零的长度归一化不为负 */
    @Test
    fun tiny_length_guard() {
        val entry = WeightEntry("x", 1e-12, 0)
        val scored = host.scoreOne(entry, WeightScheme.REGULAR, 10.0)
        assertTrue(scored.lengthSegment >= 0.0)
    }

    /** 方案对照：返回两套方案榜首与分差对象 */
    @Test
    fun compare_schemes() {
        val compare = host.compareSchemes(sampleEntries())
        assertEquals("b", compare.regularTopId)
        assertEquals("b", compare.loftyTopId)
        assertNotNull(compare.scoreGap.toString())
    }

    /** TopK 越界：请求条数超过条目数时取全量 */
    @Test
    fun topK_clamp_to_size() {
        val result = host.rank(sampleEntries(), WeightScheme.REGULAR, 99)
        assertEquals(3, result.topK.size)
    }

    /** 负通长兜底为零，不参与归一化放大 */
    @Test
    fun negative_length_zero() {
        val scored = host.scoreOne(WeightEntry("x", -5.0, 3), WeightScheme.REGULAR, 10.0)
        assertEquals(0.0, scored.lengthSegment, 1e-9)
    }
}
