package io.legado.app.core.recommend.diversity

import io.legado.app.core.recommend.diversity.DiversityGate.DiversityCaps
import io.legado.app.core.recommend.score.RecommendationScorer.FactorScore
import io.legado.app.core.recommend.score.RecommendationScorer.ScoredCandidate
import io.legado.app.core.recommend.source.CandidateAggregator.SourceKind
import io.legado.app.core.recommend.source.CandidateAggregator.UnifiedCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DiversityGate] 多样性限流纯函数单测（纯 JVM，只用 org.junit）。断言落到保留 / 转入清单与理由码；
 * 覆盖同作者 / 同标签 / 同系列限流、上限边界恰好命中、上限 ≤0 不限流、两次过闸确定性。
 */
class DiversityGateTest {

    private val now: Long = 1_700_000_000_000L

    private fun scored(
        id: String,
        author: String = "",
        tags: Set<String> = emptySet(),
        series: String? = null,
    ): ScoredCandidate = ScoredCandidate(
        UnifiedCandidate(id, "书-$id", author, tags, series, 0.0, now, false, false, emptyMap(), 1.0, SourceKind.SHELF, 1),
        0.0, FactorScore(0.0, 0.0, 0.0, 0.0),
    )

    @Test
    fun `同作者超上限转入保留清单并记作者理由`() {
        // 红点：超限作者仍挤占首屏，或理由码落错维，本用例清单与理由断言会红。
        val result = DiversityGate.apply(
            listOf(scored("a1", author = "鲁迅"), scored("a2", author = "鲁迅"), scored("a3", author = "鲁迅")),
            DiversityCaps(perAuthor = 1, perTag = 0, perSeries = 0),
        )
        assertEquals(1, result.kept.size)
        assertEquals(2, result.heldBack.size)
        assertEquals("a1", result.kept.first().candidate.id)
        assertTrue(result.heldBack.all { result.heldReasons[it.candidate.id] == DiversityGate.DiversityReason.AUTHOR_CAP })
    }

    @Test
    fun `同标签限流恰好命中第二条转入`() {
        // 红点：标签计数未累加 / 第二条误放行，本用例清单断言会红。
        val result = DiversityGate.apply(
            listOf(scored("t1", tags = setOf("小说")), scored("t2", tags = setOf("小说")), scored("t3", tags = setOf("历史"))),
            DiversityCaps(perAuthor = 0, perTag = 1, perSeries = 0),
        )
        assertEquals(2, result.kept.size)
        assertEquals(1, result.heldBack.size)
        assertEquals("t2", result.heldBack.first().candidate.id)
        assertEquals(DiversityGate.DiversityReason.TAG_CAP, result.heldReasons["t2"])
    }

    @Test
    fun `同系列限流转入系列理由上限为0不限流`() {
        // 红点：系列计数未生效，或 cap≤0 被误判为零上限全剔除，本用例断言会红。
        val limited = DiversityGate.apply(
            listOf(scored("s1", series = "射雕"), scored("s2", series = "射雕")),
            DiversityCaps(perAuthor = 0, perTag = 0, perSeries = 1),
        )
        assertEquals(1, limited.kept.size)
        assertEquals(DiversityGate.DiversityReason.SERIES_CAP, limited.heldReasons["s2"])

        val unlimited = DiversityGate.apply(
            listOf(scored("x1", author = "甲"), scored("x2", author = "甲"), scored("x3", author = "甲")),
            DiversityCaps(perAuthor = 0, perTag = 0, perSeries = 0),
        )
        assertEquals(3, unlimited.kept.size)
        assertTrue(unlimited.heldBack.isEmpty())
    }

    @Test
    fun `两次过闸保留与转入序列逐字段一致`() {
        // 红点：计数混入不确定序，本用例双侧序列断言会红。
        val input = listOf(
            scored("a", author = "鲁迅", tags = setOf("小说")),
            scored("b", author = "鲁迅", tags = setOf("历史")),
            scored("c", series = "三部曲"),
        )
        val first = DiversityGate.apply(input)
        val second = DiversityGate.apply(input)
        assertEquals(first.kept.map { it.candidate.id }, second.kept.map { it.candidate.id })
        assertEquals(first.heldBack.map { it.candidate.id }, second.heldBack.map { it.candidate.id })
        assertEquals(first.heldReasons, second.heldReasons)
    }
}
