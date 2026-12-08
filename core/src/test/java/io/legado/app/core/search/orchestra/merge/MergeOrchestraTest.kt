package io.legado.app.core.search.orchestra.merge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** merge 子包单测：同位置去重取最高分、上限两档裁剪、留痕计数（纯 JVM，只用 org.junit）。 */
class MergeOrchestraTest {

    private fun item(
        source: String,
        book: String,
        chapter: Int,
        offset: Int,
        score: Float,
        snippet: String = "",
        time: Long = 0L,
    ): HitItem = HitItem(source, book, chapter, offset, snippet, score, time)

    @Test
    fun `同位置去重保留最高分条目`() {
        val items = listOf(
            item("srcA", "b1", 0, 3, 5f, "低分行"),
            item("srcB", "b1", 0, 3, 9f, "高分行"),
            item("srcA", "b1", 1, 0, 7f, "另一处"),
            item("srcB", "b2", 0, 3, 6f, "乙书"),
        )
        val (merged, trace) = MergeHits.merge(items)

        assertEquals(3, merged.size) // 同键两条并成一条
        assertEquals(9f, merged[0].rawScore, 0f) // 高分覆盖低分
        assertEquals("高分行", merged[0].snippet) // 赢家片段原样带走
        assertEquals("srcB", merged[0].source) // 赢家来源保留
        assertEquals(4, trace.inputCount) // 输入四条
        assertEquals(1, trace.dedupCount) // 去重一条
        assertEquals(mapOf("b1" to 2, "b2" to 1), trace.perBookKept) // 按书分组留痕
    }

    @Test
    fun `同分同键保留先出现者`() {
        val items = listOf(
            item("srcA", "b1", 0, 0, 6f, "先出现"),
            item("srcB", "b1", 0, 0, 6f, "后出现"),
        )
        val (merged, _) = MergeHits.merge(items)

        assertEquals(1, merged.size)
        assertEquals("先出现", merged.single().snippet) // 同分不替换，保留先出现
    }

    @Test
    fun `不同位置不去重且按首次出现稳定序`() {
        val items = listOf(
            item("srcA", "b1", 0, 1, 3f, "一"),
            item("srcA", "b1", 0, 2, 4f, "二"),
            item("srcA", "b1", 1, 0, 5f, "三"),
        )
        val (merged, trace) = MergeHits.merge(items)

        assertEquals(3, merged.size)
        assertEquals(listOf("一", "二", "三"), merged.map { it.snippet }) // 不按分数重排
        assertEquals(0, trace.dedupCount)
    }

    @Test
    fun `每书上限裁剪掉最低分并留痕`() {
        val items = listOf(
            item("srcA", "b1", 0, 0, 9f, "甲高"),
            item("srcA", "b1", 0, 1, 7f, "甲中"),
            item("srcA", "b1", 0, 2, 5f, "甲低"),
            item("srcA", "b2", 0, 0, 8f, "乙"),
        )
        val (merged, trace) = MergeHits.merge(items)
        val (kept, afterTrace) = MergeLimit.apply(merged, perBookCap = 2, globalCap = 0, trace)

        assertEquals(3, kept.size) // b1 留 2，b2 留 1
        assertEquals(setOf("甲高", "甲中", "乙"), kept.map { it.snippet }.toSet())
        assertEquals(1, afterTrace.trimmedByBook) // 每书档裁一条
        assertEquals(0, afterTrace.trimmedGlobal) // 全局档未裁
        assertTrue(kept.none { it.snippet == "甲低" }) // 被裁的是组内最低分
    }

    @Test
    fun `全局上限跨书按得分裁剪`() {
        val items = listOf(
            item("srcA", "b1", 0, 0, 9f, "九"),
            item("srcA", "b2", 0, 0, 8f, "八"),
            item("srcA", "b3", 0, 0, 7f, "七"),
            item("srcA", "b4", 0, 0, 6f, "六"),
        )
        val (merged, trace) = MergeHits.merge(items)
        val (kept, afterTrace) = MergeLimit.apply(merged, perBookCap = 0, globalCap = 2, trace)

        assertEquals(2, kept.size)
        assertEquals(listOf("九", "八"), kept.map { it.snippet }) // 跨书取前两名
        assertEquals(0, afterTrace.trimmedByBook)
        assertEquals(2, afterTrace.trimmedGlobal) // 全局档裁两条
    }

    @Test
    fun `上限为零或负值不限制`() {
        val items = listOf(
            item("srcA", "b1", 0, 0, 9f, "一"),
            item("srcA", "b1", 0, 1, 7f, "二"),
            item("srcA", "b2", 0, 0, 8f, "三"),
        )
        val (merged, trace) = MergeHits.merge(items)
        val (kept, afterTrace) = MergeLimit.apply(merged, perBookCap = -1, globalCap = 0, trace)

        assertEquals(3, kept.size) // 负上限与 0 都视为不限制
        assertEquals(0, afterTrace.trimmedByBook)
        assertEquals(0, afterTrace.trimmedGlobal)
    }

    @Test
    fun `空输入返回空表与零痕`() {
        val (merged, trace) = MergeHits.merge(emptyList())
        val (kept, afterTrace) = MergeLimit.apply(merged, 3, 5, trace)

        assertEquals(0, merged.size)
        assertEquals(0, kept.size)
        assertEquals(0, trace.inputCount)
        assertEquals(0, trace.dedupCount)
        assertEquals(0, trace.perBookKept.size)
        assertEquals(0, afterTrace.droppedTotal)
    }
}
