package io.legado.app.core.sourcescore

import io.legado.app.core.sourcescore.metric.MetricSample
import io.legado.app.core.sourcescore.metric.MetricScore
import io.legado.app.core.sourcescore.metric.MetricStats
import io.legado.app.core.sourcescore.metric.MetricStatsFold
import io.legado.app.core.sourcescore.metric.MetricScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * metric 子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：成败比率归一、缺样本中性值、时延分档、完整度比率、超报夹紧、脏时延丢弃、折叠计数。
 */
class MetricScorerTest {

    private fun sample(
        success: Boolean? = null,
        latencyMs: Long? = null,
        chaptersTotal: Int? = null,
        chaptersOk: Int? = null,
        nowMs: Long = 0L,
    ): MetricSample = MetricSample(success, latencyMs, chaptersTotal, chaptersOk, nowMs)

    /** 只带时延样本构造汇总，便于单独验分档。 */
    private fun statsWithLatency(latencyMs: Long): MetricStats =
        MetricStats(0, 0, latencyMs, 1, 0, 0)

    @Test
    fun `全部成功成功率归一为一`() {
        // 三项样本齐全：成败、时延、章节都有，neutral 应为假。
        val stats = MetricStatsFold.fold(
            listOf(
                sample(success = true, latencyMs = 100L, chaptersTotal = 5, chaptersOk = 5),
                sample(success = true, latencyMs = 100L, chaptersTotal = 5, chaptersOk = 5),
                sample(success = true, latencyMs = 100L, chaptersTotal = 5, chaptersOk = 5),
            ),
        )
        val score = MetricScorer.score(stats)
        assertEquals(1.0, score.successRate, MetricScore.EPS)
        assertFalse(score.neutral)
    }

    @Test
    fun `全部失败成功率归一为零`() {
        val stats = MetricStatsFold.fold(listOf(sample(success = false), sample(success = false)))
        val score = MetricScorer.score(stats)
        assertEquals(0.0, score.successRate, MetricScore.EPS)
    }

    @Test
    fun `成败混合成功率按分子分母比率`() {
        val stats = MetricStatsFold.fold(
            listOf(sample(success = true), sample(success = true), sample(success = true), sample(success = false)),
        )
        val score = MetricScorer.score(stats)
        assertEquals(0.75, score.successRate, MetricScore.EPS)
    }

    @Test
    fun `缺成败样本成功率置中性零点五`() {
        val stats = MetricStatsFold.fold(listOf(sample(latencyMs = 100L)))
        val score = MetricScorer.score(stats)
        assertEquals(MetricScore.NEUTRAL, score.successRate, MetricScore.EPS)
        assertTrue(score.neutral)
    }

    @Test
    fun `无样本三项全部置中性`() {
        val score = MetricScorer.score(MetricStats.ZERO)
        assertEquals(MetricScore.NEUTRAL, score.successRate, MetricScore.EPS)
        assertEquals(MetricScore.NEUTRAL, score.latencyScore, MetricScore.EPS)
        assertEquals(MetricScore.NEUTRAL, score.completeness, MetricScore.EPS)
        assertTrue(score.neutral)
    }

    @Test
    fun `快档时延得满分`() {
        val score = MetricScorer.score(statsWithLatency(100L))
        assertEquals(1.0, score.latencyScore, MetricScore.EPS)
    }

    @Test
    fun `时延按平均耗时落档`() {
        assertEquals(0.8, MetricScorer.score(statsWithLatency(600L)).latencyScore, MetricScore.EPS)
        assertEquals(0.5, MetricScorer.score(statsWithLatency(1200L)).latencyScore, MetricScore.EPS)
        assertEquals(0.3, MetricScorer.score(statsWithLatency(3000L)).latencyScore, MetricScore.EPS)
        assertEquals(0.1, MetricScorer.score(statsWithLatency(4000L)).latencyScore, MetricScore.EPS)
    }

    @Test
    fun `缺时延样本置中性`() {
        val score = MetricScorer.score(MetricStats(2, 1, 0L, 0, 5, 5))
        assertEquals(MetricScore.NEUTRAL, score.latencyScore, MetricScore.EPS)
    }

    @Test
    fun `章节完整度满章归一为一`() {
        val score = MetricScorer.score(MetricStats(0, 0, 0L, 0, 10, 10))
        assertEquals(1.0, score.completeness, MetricScore.EPS)
    }

    @Test
    fun `章节完整度按可用比率`() {
        val score = MetricScorer.score(MetricStats(0, 0, 0L, 0, 10, 6))
        assertEquals(0.6, score.completeness, MetricScore.EPS)
    }

    @Test
    fun `章节总数为零完整度置中性`() {
        val score = MetricScorer.score(MetricStats(0, 0, 0L, 0, 0, 0))
        assertEquals(MetricScore.NEUTRAL, score.completeness, MetricScore.EPS)
    }

    @Test
    fun `可用章节超出总数夹紧到一`() {
        // 折叠层单项已夹紧；这里验汇总比率不会越过 1.0。
        val score = MetricScorer.score(MetricStats(0, 0, 0L, 0, 5, 9))
        assertEquals(1.0, score.completeness, MetricScore.EPS)
    }

    @Test
    fun `负时延脏样本被丢弃不计平均`() {
        val stats = MetricStatsFold.fold(listOf(sample(latencyMs = -50L), sample(latencyMs = 100L)))
        assertEquals(1, stats.latencyCount)
        val score = MetricScorer.score(stats)
        assertEquals(1.0, score.latencyScore, MetricScore.EPS)
    }

    @Test
    fun `折叠计数与超报夹紧留痕`() {
        val stats = MetricStatsFold.fold(
            listOf(
                sample(success = true, latencyMs = 200L, chaptersTotal = 5, chaptersOk = 9),
                sample(success = false, latencyMs = 300L, chaptersTotal = 5, chaptersOk = 2),
            ),
        )
        assertEquals(1, stats.successCount)
        assertEquals(1, stats.failCount)
        assertEquals(2, stats.latencyCount)
        assertEquals(10, stats.chaptersTotal)
        // 首章超报 9 夹紧到 5，加次章 2 → 7。
        assertEquals(7, stats.chaptersOk)
    }
}
