package io.legado.app.core.recommend.score

import io.legado.app.core.recommend.score.RecommendationScorer.ScoreWeights
import io.legado.app.core.recommend.score.RecommendationScorer.TasteHint
import io.legado.app.core.recommend.source.CandidateAggregator.SourceKind
import io.legado.app.core.recommend.source.CandidateAggregator.UnifiedCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RecommendationScorer] 可配置权重打分纯函数单测（纯 JVM，只用 org.junit）。断言落到分项得分、
 * 权重归零、新鲜度 / 完成度 / 相似度因子口径；覆盖空候选、权重为 0、越界权重夹紧、两次调用确定性。
 */
class RecommendationScorerTest {

    private val now: Long = 1_700_000_000_000L
    private val dayMs: Long = 86_400_000L

    private fun cand(
        id: String,
        author: String = "",
        tags: Set<String> = emptySet(),
        progress: Double = 0.0,
        lastOpenedAt: Long = now,
        finished: Boolean = false,
        abandoned: Boolean = false,
        weight: Double = 1.0,
    ) = UnifiedCandidate(
        id, "书-$id", author, tags, null, progress, lastOpenedAt,
        finished, abandoned, emptyMap(), weight, SourceKind.SHELF, 1,
    )

    @Test
    fun `权重全0时总分与四分项全部归零`() {
        // 红点：零权重因子仍抬总分，本用例总分与分项断言会红。
        val scored = RecommendationScorer.score(
            listOf(cand("a", author = "鲁迅", tags = setOf("小说"), progress = 0.6)),
            TasteHint(emptySet(), emptySet()),
            now,
            ScoreWeights(freshness = 0.0, completion = 0.0, similarity = 0.0, source = 0.0),
        )
        assertEquals(1, scored.size)
        val item = scored.first()
        assertEquals(0.0, item.total, 1e-9)
        // 分项是因子原值，不乘权重；候选 lastOpenedAt=now 新鲜度 1.0，完成度取进度 0.6。
        assertEquals(1.0, item.factors.freshness, 1e-9)
        assertEquals(0.6, item.factors.completion, 1e-9)
        assertEquals(0.0, item.factors.similarity, 1e-9)
        assertEquals(0.0, item.factors.source, 1e-9)
    }

    @Test
    fun `新鲜度按打开时间线性衰减从未打开给基线分`() {
        // 红点：衰减曲线改坏 / 从未打开被罚零分，本用例新鲜度分项降序断言会红。
        val scored = RecommendationScorer.score(
            listOf(
                cand("recent", lastOpenedAt = now),
                cand("stale", lastOpenedAt = now - 20 * dayMs),
                cand("never", lastOpenedAt = 0L),
            ),
            TasteHint(emptySet(), emptySet()),
            now,
        )
        val byId = scored.associateBy { it.candidate.id }
        assertTrue(byId.getValue("recent").factors.freshness >
            byId.getValue("stale").factors.freshness)
        assertTrue(byId.getValue("stale").factors.freshness >
            byId.getValue("never").factors.freshness)
        assertEquals(1.0, byId.getValue("recent").factors.freshness, 1e-9)
        assertEquals(0.15,
            byId.getValue("never").factors.freshness, 1e-9)
    }

    @Test
    fun `相似度命中作者标签高于无命中空画像归零`() {
        // 红点：归一化失配 / 命中分丢失，本用例相似度断言会红。
        val hint = TasteHint(setOf("鲁迅"), setOf("小说"))
        val scored = RecommendationScorer.score(
            listOf(cand("hit", author = "鲁迅", tags = setOf("小说")), cand("miss", author = "莫言")),
            hint, now,
        )
        val byId = scored.associateBy { it.candidate.id }
        assertTrue(byId.getValue("hit").factors.similarity > byId.getValue("miss").factors.similarity)

        val cold = RecommendationScorer.score(listOf(cand("x", author = "鲁迅")), TasteHint(emptySet(), emptySet()), now)
        assertEquals(0.0, cold.first().factors.similarity, 1e-9)
    }

    @Test
    fun `完成度在读按进度取已读完与已弃为0`() {
        // 红点：完成度口径把已读完 / 已弃也计分，或进度权重改坏，本用例分项断言会红。
        val scored = RecommendationScorer.score(
            listOf(
                cand("reading", progress = 0.8),
                cand("done", finished = true),
                cand("dropped", abandoned = true),
            ),
            TasteHint(emptySet(), emptySet()),
            now,
        )
        val byId = scored.associateBy { it.candidate.id }
        assertEquals(0.8, byId.getValue("reading").factors.completion, 1e-9)
        assertEquals(0.0, byId.getValue("done").factors.completion, 1e-9)
        assertEquals(0.0, byId.getValue("dropped").factors.completion, 1e-9)
    }

    @Test
    fun `空候选出空列表同输入两次打分序列一致`() {
        // 红点：空池抛异常，或打分混入不确定序，本用例双侧序列断言会红。
        assertTrue(RecommendationScorer.score(emptyList(), TasteHint(emptySet(), emptySet()), now).isEmpty())

        val pool = listOf(cand("a", author = "鲁迅", progress = 0.3), cand("b", lastOpenedAt = now - 5 * dayMs))
        val first = RecommendationScorer.score(pool, TasteHint(setOf("鲁迅"), emptySet()), now)
        val second = RecommendationScorer.score(pool, TasteHint(setOf("鲁迅"), emptySet()), now)
        assertEquals(first.map { it.candidate.id }, second.map { it.candidate.id })
        assertEquals(first.map { it.total }, second.map { it.total })
    }

    @Test
    fun `越界权重夹紧为0不产生NaN`() {
        // 红点：负 / 无穷权重放大因子或产出 NaN，本用例总分有限性断言会红。
        val scored = RecommendationScorer.score(
            listOf(cand("a")),
            TasteHint(emptySet(), emptySet()),
            now,
            ScoreWeights(freshness = -1.0, completion = Double.POSITIVE_INFINITY, similarity = Double.NaN, source = 0.0),
        )
        val total = scored.first().total
        assertTrue(total.isFinite())
        assertTrue(total >= 0.0)
    }
}
