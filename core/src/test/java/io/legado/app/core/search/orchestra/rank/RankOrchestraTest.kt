package io.legado.app.core.search.orchestra.rank

import io.legado.app.core.search.orchestra.merge.HitItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** rank 子包单测：归一与权重、稳定序、加成上限、分数拆解（纯 JVM，只用 org.junit）。 */
class RankOrchestraTest {

    private fun hit(book: String, source: String, score: Float, time: Long = 0L): HitItem =
        HitItem(source = source, bookId = book, chapterIndex = 0, offset = 0, snippet = "", rawScore = score, seenAtMs = time)

    @Test
    fun `同源 min-max 归一到 0 与 1`() {
        val items = listOf(hit("b1", "A", 0f), hit("b2", "A", 10f))
        val scored = ScoreNorm.normalize(items)

        assertEquals(0f, scored[0].normalized, 1e-6f)
        assertEquals(1f, scored[1].normalized, 1e-6f)
        assertEquals(1f, scored[0].weight, 1e-6f) // 缺省权重 1
        assertEquals(0f, scored[0].weighted, 1e-6f)
        assertEquals(1f, scored[1].weighted, 1e-6f)
    }

    @Test
    fun `同源分数全相同取中性 0_5`() {
        val items = listOf(hit("b1", "A", 4f), hit("b2", "A", 4f))
        val scored = ScoreNorm.normalize(items)

        assertEquals(0.5f, scored[0].normalized, 1e-6f)
        assertEquals(0.5f, scored[1].normalized, 1e-6f)
    }

    @Test
    fun `来源权重为 0 加权后归零`() {
        val items = listOf(hit("b1", "A", 10f))
        val scored = ScoreNorm.normalize(items, mapOf("A" to 0f))

        assertEquals(0f, scored.single().weight, 1e-6f)
        assertEquals(0f, scored.single().weighted, 1e-6f)
    }

    @Test
    fun `权重放大后加权值钳在 0_1`() {
        val items = listOf(hit("b1", "A", 10f))
        val scored = ScoreNorm.normalize(items, mapOf("A" to 2f))

        assertEquals(2f, scored.single().weight, 1e-6f)
        assertEquals(1f, scored.single().weighted, 1e-6f) // 0.5 × 2 钳顶到 1
    }

    @Test
    fun `排序按最终分降序`() {
        val scored = ScoreNorm.normalize(
            listOf(hit("b1", "A", 2f, time = 1), hit("b2", "A", 9f, time = 2), hit("b3", "A", 5f, time = 3)),
        )
        val ordered = RankOrder.order(RankBoost.apply(scored, emptyMap()))

        assertEquals(listOf("b2", "b3", "b1"), ordered.map { it.item.bookId })
    }

    @Test
    fun `同分按时间倒序新命中靠前`() {
        val scored = ScoreNorm.normalize(listOf(hit("b1", "A", 5f, time = 100), hit("b2", "A", 5f, time = 200)))
        val ordered = RankOrder.order(RankBoost.apply(scored, emptyMap()))

        assertEquals("b2", ordered[0].item.bookId) // 时刻 200 更新
        assertEquals("b1", ordered[1].item.bookId)
    }

    @Test
    fun `同分同时间按 bookId 升序兜底`() {
        val scored = ScoreNorm.normalize(listOf(hit("b", "A", 5f, time = 1), hit("a", "A", 5f, time = 1)))
        val ordered = RankOrder.order(RankBoost.apply(scored, emptyMap()))

        assertEquals("a", ordered[0].item.bookId)
        assertEquals("b", ordered[1].item.bookId)
    }

    @Test
    fun `书架位加成逐档叠加`() {
        val items = listOf(hit("b1", "A", 10f))
        val ranked = RankBoost.apply(
            ScoreNorm.normalize(items),
            mapOf("b1" to setOf(BookFlag.IN_SHELF, BookFlag.IS_READING)),
        ).single()

        assertEquals(0.25f, ranked.boost, 1e-6f) // 0.15 + 0.10
        assertEquals(0.75f, ranked.finalScore, 1e-6f) // 基准 0.5 + 加成 0.25
    }

    @Test
    fun `加成超过硬上限被截断`() {
        val items = listOf(hit("b1", "A", 10f))
        val profile = BoostProfile(shelf = 0.15f, reading = 0.10f, recent = 0.05f, maxBoost = 0.20f)
        val ranked = RankBoost.apply(
            ScoreNorm.normalize(items),
            mapOf("b1" to BookFlag.entries.toSet()),
            profile,
        ).single()

        assertEquals(0.20f, ranked.boost, 1e-6f) // 原始叠加 0.30，触顶 0.20
    }

    @Test
    fun `无位书加成归零`() {
        val items = listOf(hit("b1", "A", 10f))
        val ranked = RankBoost.apply(ScoreNorm.normalize(items), emptyMap()).single()

        assertEquals(0f, ranked.boost, 1e-6f)
        assertEquals(0.5f, ranked.finalScore, 1e-6f)
    }

    @Test
    fun `解释层逐档拆解并附备注`() {
        val items = listOf(hit("b1", "A", 10f), hit("b2", "A", 0f))
        val ranked = RankBoost.apply(
            ScoreNorm.normalize(items, mapOf("A" to 0f)),
            mapOf("b1" to setOf(BookFlag.IN_SHELF)),
        )
        val explain = RankExplain.explain(ranked)

        assertEquals(2, explain.size)
        assertEquals("b1", explain[0].bookId)
        assertEquals(0f, explain[0].weight, 1e-6f)
        assertTrue(explain[0].notes.any { it.contains("权重为 0") })
        assertTrue(explain[1].notes.any { it.contains("无书架加成") })
    }
}
