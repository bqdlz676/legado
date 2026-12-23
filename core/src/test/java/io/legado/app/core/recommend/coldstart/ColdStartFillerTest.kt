package io.legado.app.core.recommend.coldstart

import io.legado.app.core.recommend.source.CandidateAggregator.SourceKind
import io.legado.app.core.recommend.source.CandidateAggregator.UnifiedCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ColdStartFiller] 冷启动兜底补位纯函数单测（纯 JVM，只用 org.junit）。断言落到补位条数、档位来源、
 * 补位顺序；覆盖达标不补位、续读优先、空池空榜封闭态、最久未读兜底、标签热门排序。
 */
class ColdStartFillerTest {

    private val now: Long = 1_700_000_000_000L
    private val dayMs: Long = 86_400_000L

    private fun cand(
        id: String,
        progress: Double = 0.0,
        lastOpenedAt: Long = now,
        tags: Set<String> = emptySet(),
        finished: Boolean = false,
        abandoned: Boolean = false,
    ) = UnifiedCandidate(
        id, "书-$id", "", tags, null, progress, lastOpenedAt,
        finished, abandoned, emptyMap(), 1.0, SourceKind.SHELF, 1,
    )

    @Test
    fun `达标不触发补位返回原有序列`() {
        // 红点：达标仍二次排序或补位计数错，本用例条数与来源断言会红。
        val ranked = listOf(cand("r1"), cand("r2"), cand("r3"))
        val result = ColdStartFiller.fill(ranked, emptyList(), 3, now)
        assertEquals(3, result.items.size)
        assertEquals(0, result.filled)
        assertEquals(ColdStartFiller.FillSource.RANKED, result.source)
    }

    @Test
    fun `不足阈值续读档按进度降序优先补位`() {
        // 红点：续读档未优先 / 进度序反向，本用例顺序与档位断言会红。
        val ranked = listOf(cand("r1", progress = 0.1))
        val pool = listOf(cand("high", progress = 0.9), cand("low", progress = 0.2))
        val result = ColdStartFiller.fill(ranked, pool, 3, now)
        assertEquals(3, result.items.size)
        assertEquals(2, result.filled)
        assertEquals(ColdStartFiller.FillSource.CONTINUE, result.source)
        assertEquals(listOf("r1", "high", "low"), result.items.map { it.id })
    }

    @Test
    fun `空池空榜落封闭空态不抛异常`() {
        // 红点：全无候选抛异常或返回 null，本用例状态断言会红。
        val result = ColdStartFiller.fill(emptyList(), emptyList(), 5, now)
        assertTrue(result.items.isEmpty())
        assertEquals(0, result.filled)
        assertEquals(ColdStartFiller.FillSource.EMPTY, result.source)
    }

    @Test
    fun `续读与标签档耗尽后最久未读兜底最旧优先`() {
        // 红点：兜底档顺序按最近打开排反，或无标签条目被漏，本用例顺序断言会红。
        val ranked = listOf(cand("r1"))
        val pool = listOf(
            cand("fresh", finished = true, lastOpenedAt = now - 10 * dayMs),
            cand("stale", abandoned = true, lastOpenedAt = now - 100 * dayMs),
        )
        val result = ColdStartFiller.fill(ranked, pool, 3, now)
        assertEquals(3, result.items.size)
        assertEquals(ColdStartFiller.FillSource.LONGEST_UNOPENED, result.source)
        assertEquals("stale", result.items[1].id)
        assertEquals("fresh", result.items[2].id)
    }

    @Test
    fun `标签热门档按池内标签频次高者优先`() {
        // 红点：热门排序未按标签频次，本用例顺序断言会红。
        val ranked = listOf(cand("r1"))
        val pool = listOf(
            cand("rare", tags = setOf("冷门"), finished = true),
            cand("hot1", tags = setOf("热门"), finished = true),
            cand("hot2", tags = setOf("热门"), finished = true),
        )
        // 池内「热门」出现两次、「冷门」一次；hot 系标签频次更高应排在 rare 前。
        val result = ColdStartFiller.fill(ranked, pool, 3, now)
        assertEquals(3, result.items.size)
        assertEquals("hot1", result.items[1].id)
        assertEquals(ColdStartFiller.FillSource.TAG_POPULAR, result.source)
    }
}
