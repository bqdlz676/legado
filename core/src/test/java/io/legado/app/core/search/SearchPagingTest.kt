package io.legado.app.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [SearchPaging] 去重 / 分页 / 双路归并单测（纯 JVM，只用 org.junit，不引平台 / ui 类型）。 */
class SearchPagingTest {

    private fun hit(docId: String, chapter: Int, line: Int, score: Int, snippet: String = ""):
        SearchHit = SearchHit(docId = docId, chapterIndex = chapter, lineIndex = line,
        score = score, snippet = snippet)

    @Test
    fun `去重同键保留高分条目`() {
        val hits = listOf(
            hit("d1", 0, 3, 5, "低分行"),
            hit("d1", 0, 3, 9, "高分行"),
            hit("d2", 1, 0, 7, "另一处"),
        )
        val out = dedup(hits)
        assertEquals(listOf("d1", "d2"), out.map { it.docId })
        assertEquals(9, out[0].score)
        assertEquals("高分行", out[0].snippet)
        assertEquals(7, out[1].score)
    }

    @Test
    fun `同分同键保留先出现者`() {
        val hits = listOf(
            hit("d1", 0, 0, 6, "先出现"),
            hit("d1", 0, 0, 6, "后出现"),
        )
        val out = dedup(hits)
        assertEquals(1, out.size)
        assertEquals("先出现", out.single().snippet)
    }

    @Test
    fun `分页跨页不丢不重拼接等于去重序列`() {
        val hits = (0 until 8).map { hit("d$it", 0, it, 8 - it, "s$it") }
        val p1 = page(hits, 0, 3)
        assertEquals(listOf("d0", "d1", "d2"), p1.items.map { it.docId })
        assertEquals(true, p1.hasMore)
        assertEquals(8, p1.totalAfterDedup)

        val p2 = page(hits, p1.cursor + p1.items.size, 3)
        assertEquals(listOf("d3", "d4", "d5"), p2.items.map { it.docId })
        assertEquals(true, p2.hasMore)

        val p3 = page(hits, p2.cursor + p2.items.size, 3)
        assertEquals(listOf("d6", "d7"), p3.items.map { it.docId })
        assertEquals(false, p3.hasMore)

        val concat = p1.items + p2.items + p3.items
        assertEquals(dedup(hits), concat)
    }

    @Test
    fun `cursor 越界夹取且 hasMore 为假`() {
        val hits = listOf(hit("d1", 0, 0, 5), hit("d2", 0, 1, 4))

        val over = page(hits, 99, 5)
        assertEquals(0, over.items.size)
        assertEquals(false, over.hasMore)
        assertEquals(2, over.totalAfterDedup)
        assertEquals(2, over.cursor)

        val neg = page(hits, -7, 5)
        assertEquals(listOf("d1", "d2"), neg.items.map { it.docId })
        assertEquals(false, neg.hasMore) // 非法游标强制 false，不承诺后续页
        assertEquals(0, neg.cursor)
    }

    @Test
    fun `size 小于等于 0 视为 1`() {
        val hits = listOf(hit("d1", 0, 0, 5), hit("d2", 0, 1, 4), hit("d3", 0, 2, 3))

        val zero = page(hits, 0, 0)
        assertEquals(1, zero.items.size)
        assertEquals("d1", zero.items.single().docId)
        assertEquals(true, zero.hasMore)

        val negative = page(hits, 0, -4)
        assertEquals(1, negative.items.size)
        assertEquals("d1", negative.items.single().docId)
        assertEquals(true, negative.hasMore)
    }

    @Test
    fun `双路归并按 score 降序交错出队`() {
        val a = listOf(hit("a1", 0, 0, 90), hit("a3", 0, 2, 70), hit("a5", 0, 4, 50))
        val b = listOf(hit("b2", 0, 1, 80), hit("b4", 0, 3, 60))
        val merged = mergeSorted(a, b)
        assertEquals(listOf("a1", "b2", "a3", "b4", "a5"), merged.map { it.docId })
    }

    @Test
    fun `双路归并同分按 docId 字典序且全同键稳定`() {
        // 同分：docId 字典序升序，b 路的 "a" 排到 a 路的 "b" 前面。
        val byDoc = mergeSorted(
            listOf(hit("b", 0, 0, 70)),
            listOf(hit("a", 0, 1, 70)),
        )
        assertEquals(listOf("a", "b"), byDoc.map { it.docId })

        // score 与 docId 全同：稳定序，a 路条目先出。
        val stable = mergeSorted(
            listOf(hit("same", 0, 0, 70, "甲")),
            listOf(hit("same", 0, 1, 70, "乙")),
        )
        assertEquals("甲", stable[0].snippet)
        assertEquals("乙", stable[1].snippet)
    }

    @Test
    fun `空输入各入口均为空态`() {
        assertEquals(0, dedup(emptyList()).size)

        val emptyPage = page(emptyList(), 0, 5)
        assertEquals(0, emptyPage.items.size)
        assertEquals(false, emptyPage.hasMore)
        assertEquals(0, emptyPage.totalAfterDedup)

        assertEquals(0, mergeSorted(emptyList(), emptyList()).size)
        assertEquals(
            listOf("x"),
            mergeSorted(listOf(hit("x", 0, 0, 1)), emptyList()).map { it.docId },
        )
    }

    @Test
    fun `全重复去重后仅剩一条且取最高分`() {
        val hits = List(5) { hit("d9", 2, 4, it, "s$it") }
        val out = dedup(hits)
        assertEquals(1, out.size)
        assertEquals(4, out.single().score)
        assertEquals("d9", out.single().docId)
    }
}
