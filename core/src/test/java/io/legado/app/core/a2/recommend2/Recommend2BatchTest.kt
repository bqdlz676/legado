package io.legado.app.core.a2.recommend2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * recommend2 三件（ScoreEngine / RankFacade / Recommend2Stats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：交集上求加权平均，缺失信号按 0；冷启动取基线分并标 coldStart；
 * 得分夹到 [0,1]；同分按标识升序稳定排序；非法输入回落 invalid 不抛异常。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Recommend2BatchTest {

    private val thresholds = listOf(0.8, 0.5, 0.2)

    /** 正常：多信号按权重求加权平均。 */
    @Test
    fun scoreIsWeightedAverageOverIntersection() {
        val item = ScoreEngine.score(
            id = "x",
            signals = mapOf("a" to 0.8, "b" to 0.6),
            weights = mapOf("a" to 1.0, "b" to 1.0),
            coldStartScore = 0.5,
            thresholds = thresholds,
        )
        assertEquals(0.7, item.score, 1e-9)
        assertFalse(item.coldStart)
        assertEquals(Recommend2Verdict.Assumed, item.verdict)
    }

    /** 边界：缺失信号按 0 计入分子，权重仍参与分母。 */
    @Test
    fun missingSignalCountsAsZero() {
        val item = ScoreEngine.score(
            id = "x",
            signals = mapOf("a" to 0.8),
            weights = mapOf("a" to 1.0, "b" to 1.0),
            coldStartScore = 0.5,
            thresholds = thresholds,
        )
        assertEquals(0.4, item.score, 1e-9)
    }

    /** 正常：达到最高阈值归入 excellent 桶。 */
    @Test
    fun highScoreGoesToExcellentBucket() {
        val item = ScoreEngine.score(
            id = "x",
            signals = mapOf("a" to 0.9),
            weights = mapOf("a" to 1.0),
            coldStartScore = 0.5,
            thresholds = thresholds,
        )
        assertEquals(ScoreEngine.BUCKET_EXCELLENT, item.bucket)
    }

    /** 正常：分段阈值分别落入 good / fair / poor 桶。 */
    @Test
    fun scoresMapToGoodFairPoorBuckets() {
        val good = ScoreEngine.score("g", mapOf("a" to 0.6), mapOf("a" to 1.0), 0.5, thresholds)
        val fair = ScoreEngine.score("f", mapOf("a" to 0.3), mapOf("a" to 1.0), 0.5, thresholds)
        val poor = ScoreEngine.score("p", mapOf("a" to 0.1), mapOf("a" to 1.0), 0.5, thresholds)
        assertEquals(ScoreEngine.BUCKET_GOOD, good.bucket)
        assertEquals(ScoreEngine.BUCKET_FAIR, fair.bucket)
        assertEquals(ScoreEngine.BUCKET_POOR, poor.bucket)
    }

    /** 冷启动：无有效信号时取基线分并标 coldStart，不按零分处理。 */
    @Test
    fun coldStartFallsBackToBaselineScore() {
        val item = ScoreEngine.score(
            id = "new",
            signals = emptyMap(),
            weights = mapOf("a" to 1.0),
            coldStartScore = 0.5,
            thresholds = thresholds,
        )
        assertTrue(item.coldStart)
        assertEquals(0.5, item.score, 1e-9)
        assertEquals(ScoreEngine.BUCKET_GOOD, item.bucket)
    }

    /** 非法输入：权重和 ≤0 判 invalid，得分回退 0，桶标 invalid。 */
    @Test
    fun zeroWeightSumIsInvalid() {
        val item = ScoreEngine.score(
            id = "x",
            signals = mapOf("a" to 0.8),
            weights = mapOf("a" to 0.0),
            coldStartScore = 0.5,
            thresholds = thresholds,
        )
        assertEquals(Recommend2Verdict.Invalid, item.verdict)
        assertEquals(0.0, item.score, 1e-9)
        assertEquals(ScoreEngine.BUCKET_INVALID, item.bucket)
    }

    /** 非法输入：信号为 NaN 判 invalid，不产生 NaN 得分。 */
    @Test
    fun nanSignalIsInvalid() {
        val item = ScoreEngine.score(
            id = "x",
            signals = mapOf("a" to Double.NaN),
            weights = mapOf("a" to 1.0),
            coldStartScore = 0.5,
            thresholds = thresholds,
        )
        assertEquals(Recommend2Verdict.Invalid, item.verdict)
        assertFalse(item.score.isNaN())
    }

    /** 非法输入：权重为 NaN 判 invalid，不抛异常。 */
    @Test
    fun nanWeightIsInvalid() {
        val item = ScoreEngine.score(
            id = "x",
            signals = mapOf("a" to 0.8),
            weights = mapOf("a" to Double.NaN),
            coldStartScore = 0.5,
            thresholds = thresholds,
        )
        assertEquals(Recommend2Verdict.Invalid, item.verdict)
        assertEquals(ScoreEngine.BUCKET_INVALID, item.bucket)
    }

    /** 排序：得分降序，高分在前。 */
    @Test
    fun rankOrdersByScoreDescending() {
        val items = listOf(
            ScoreEngine.score("low", mapOf("a" to 0.3), mapOf("a" to 1.0), 0.5, thresholds),
            ScoreEngine.score("high", mapOf("a" to 0.9), mapOf("a" to 1.0), 0.5, thresholds),
            ScoreEngine.score("mid", mapOf("a" to 0.6), mapOf("a" to 1.0), 0.5, thresholds),
        )
        val ranked = RankFacade.rank(items)
        assertEquals(listOf("high", "mid", "low"), ranked.map { it.id })
    }

    /** 破平：得分相同时按标识字典序升序。 */
    @Test
    fun tieBrokenByIdAscending() {
        val items = listOf(
            ScoreEngine.score("b", mapOf("a" to 0.7), mapOf("a" to 1.0), 0.5, thresholds),
            ScoreEngine.score("a", mapOf("a" to 0.7), mapOf("a" to 1.0), 0.5, thresholds),
        )
        val ranked = RankFacade.rank(items)
        assertEquals(listOf("a", "b"), ranked.map { it.id })
    }

    /** 稳定：同分同标识时排序保持原输入次序。 */
    @Test
    fun rankIsStableForEqualItems() {
        val first = ScoreEngine.score("same", mapOf("a" to 0.7), mapOf("a" to 1.0), 0.5, thresholds)
        val second = ScoreEngine.score("same", mapOf("a" to 0.7), mapOf("a" to 1.0), 0.5, thresholds)
        val ranked = RankFacade.rank(listOf(first, second))
        assertEquals("same", ranked[0].id)
        assertEquals("same", ranked[1].id)
    }

    /** 边界：空列表排名仍为空，不除零、不抛异常。 */
    @Test
    fun emptyRankIsEmpty() {
        assertTrue(RankFacade.rank(emptyList()).isEmpty())
    }

    /** 正常：统计累加条数、冷启动 / 非法计数、桶计数与平均得分。 */
    @Test
    fun recorderAggregatesScoreFacts() {
        val recorder = Recommend2StatsRecorder()
        recorder.record(ScoreEngine.score("a", mapOf("x" to 0.8), mapOf("x" to 1.0), 0.5, thresholds))
        recorder.record(ScoreEngine.score("new", emptyMap(), mapOf("x" to 1.0), 0.5, thresholds))
        recorder.record(ScoreEngine.score("bad", mapOf("x" to 0.8), mapOf("x" to 0.0), 0.5, thresholds))

        val stats = recorder.snapshot()
        assertEquals(3, stats.scoredCount)
        assertEquals(1, stats.coldStartCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.bucketCounts[ScoreEngine.BUCKET_EXCELLENT])
        assertEquals(1, stats.bucketCounts[ScoreEngine.BUCKET_INVALID])
        assertEquals((0.8 + 0.5 + 0.0) / 3.0, stats.avgScore, 1e-9)
    }

    /** 边界：无记录累加器快照归零，与 EMPTY 基线一致。 */
    @Test
    fun emptyRecorderMatchesEmptyBaseline() {
        val stats = Recommend2StatsRecorder().snapshot()
        assertEquals(Recommend2Stats.EMPTY, stats)
        assertEquals(0.0, stats.avgScore, 1e-9)
    }

    /** 夹取：得分越过 1 时夹到上界并标 clamped。 */
    @Test
    fun overOneScoreClampedToUpperBound() {
        val item = ScoreEngine.score(
            id = "x",
            signals = mapOf("a" to 2.0),
            weights = mapOf("a" to 1.0),
            coldStartScore = 0.5,
            thresholds = thresholds,
        )
        assertEquals(1.0, item.score, 1e-9)
        assertEquals(Recommend2Verdict.Clamped, item.verdict)
    }
}
