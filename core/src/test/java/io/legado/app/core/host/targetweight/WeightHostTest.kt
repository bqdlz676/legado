package io.legado.app.core.host.targetweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * weight 包测试：双权重排序、TopK、贡献分解、边界与非法入参、幂等、空态、平分兜底。
 */
class WeightHostTest {

    private val host = WeightHost()
    private val stats = WeightStats()

    private fun shooters() = listOf(
        Shooter("a", "甲", 40.0, 8),
        Shooter("b", "乙", 30.0, 10)
    )

    /** 张力优先方案：高张力射手排在前 */
    @Test
    fun tensionForward_ranksByTension() {
        val result = host.rank(shooters(), WeightScheme.TENSION_FORWARD, 0)
        assertEquals("a", result.entries.first().shooter.id)
    }

    /** 环数优先方案：高环数射手排在前 */
    @Test
    fun ringForward_ranksByRing() {
        val result = host.rank(shooters(), WeightScheme.RING_FORWARD, 0)
        assertEquals("b", result.entries.first().shooter.id)
    }

    /** TopK=1：只返回榜首一条，名次从 1 起 */
    @Test
    fun topK_one_returnsSingleEntry() {
        val result = host.rank(shooters(), WeightScheme.TENSION_FORWARD, 1)
        assertEquals(1, result.entries.size)
        assertEquals(1, result.entries.first().rank)
    }

    /** 空册：返回空条目，册长记 0，不抛 */
    @Test
    fun emptyCohort_returnsEmptyResult() {
        val result = host.rank(emptyList(), WeightScheme.TENSION_FORWARD, 0)
        assertTrue(result.entries.isEmpty())
        assertEquals(0, result.cohortSize)
    }

    /** 环数超 10：夹回满环，不崩不入异常册 */
    @Test
    fun ringAboveMax_isClamped() {
        val result = host.rank(listOf(Shooter("c", "丙", 20.0, 12)), WeightScheme.RING_FORWARD, 0)
        assertEquals(1, result.entries.size)
        assertTrue(result.entries.first().totalScore >= 0.0)
    }

    /** 负张力：兜为 0，不参与归一除零 */
    @Test
    fun negativeTension_isGuardedToZero() {
        val result = host.rank(listOf(Shooter("d", "丁", -5.0, 6)), WeightScheme.TENSION_FORWARD, 0)
        assertEquals(0.0, result.entries.first().tensionShare, 1e-9)
    }

    /** 平分兜底：总分相同按 id 升序，名次仍可复现 */
    @Test
    fun tieBreak_ordersByIdAscending() {
        val tied = listOf(Shooter("y", "乙", 20.0, 7), Shooter("x", "甲", 20.0, 7))
        val result = host.rank(tied, WeightScheme.TENSION_FORWARD, 0)
        assertEquals("x", result.entries.first().shooter.id)
    }

    /** 贡献分解：张力分量与环数分量之和等于总分 */
    @Test
    fun decomposition_sharesSumToTotal() {
        val result = host.rank(shooters(), WeightScheme.TENSION_FORWARD, 0)
        val entry = result.entries.first()
        assertEquals(entry.totalScore, entry.tensionShare + entry.ringShare, 1e-6)
    }

    /** 幂等：同一册同方案连排两次，结果相等 */
    @Test
    fun rank_isIdempotent() {
        val first = host.rank(shooters(), WeightScheme.RING_FORWARD, 0)
        val second = host.rank(shooters(), WeightScheme.RING_FORWARD, 0)
        assertEquals(first, second)
    }

    /** K 超过册长：截到册长，不造空位名次 */
    @Test
    fun topK_exceedingCohort_takesAll() {
        val result = host.rank(shooters(), WeightScheme.TENSION_FORWARD, 99)
        assertEquals(2, result.entries.size)
    }

    /** K ≤ 0：取全册 */
    @Test
    fun topK_nonPositive_takesAll() {
        val result = host.rank(shooters(), WeightScheme.RING_FORWARD, -1)
        assertEquals(2, result.entries.size)
    }

    /** 全册零张力：张力归一全 0，环数定名次，不除零崩溃 */
    @Test
    fun allZeroTension_ringStillDecides() {
        val cohort = listOf(Shooter("e", "戊", 0.0, 9), Shooter("f", "己", 0.0, 5))
        val result = host.rank(cohort, WeightScheme.TENSION_FORWARD, 0)
        assertEquals("e", result.entries.first().shooter.id)
    }

    /** 统计：榜首取首条，空册榜首为空 */
    @Test
    fun champion_firstEntryOrNull() {
        val result = host.rank(shooters(), WeightScheme.TENSION_FORWARD, 0)
        assertEquals("a", stats.champion(result)?.shooter?.id)
        assertTrue(stats.champion(host.rank(emptyList(), WeightScheme.TENSION_FORWARD, 0)) == null)
    }

    /** 分解闭合：所有条目分量和与总分相符，不闭合条数为 0 */
    @Test
    fun closedEntries_noneUnbalanced() {
        val result = host.rank(shooters(), WeightScheme.RING_FORWARD, 0)
        assertEquals(0, stats.closedEntries(result))
    }

    /** 双方案对照：按 id 对齐两册名次 */
    @Test
    fun schemeFaceoff_mapsBothRanks() {
        val faceoff = host.schemeFaceoff(shooters())
        assertEquals(2, faceoff.size)
        assertTrue(faceoff["a"]?.first == 1)
        assertTrue(faceoff["b"]?.second == 1)
    }

    /** 空册平均分记 0.0，不除零 */
    @Test
    fun averageScore_emptyIsZero() {
        val empty = host.rank(emptyList(), WeightScheme.TENSION_FORWARD, 0)
        assertEquals(0.0, stats.averageScore(empty), 1e-9)
    }

    /** 零分条目统计：全零记录计入 zeroScoreCount */
    @Test
    fun zeroScoreCount_countsBlankRecords() {
        val cohort = listOf(Shooter("g", "庚", 0.0, 0), Shooter("h", "辛", 20.0, 6))
        val result = host.rank(cohort, WeightScheme.TENSION_FORWARD, 0)
        assertEquals(1, stats.summarize(result).zeroScoreCount)
    }
}
