package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全书搜索分组 / 选中 / 段内命中区间纯逻辑单测（S02）。
 */
class InkBookSearchCoreTest {

    private fun hit(chapter: Int, snippet: String, query: String = "明月") =
        BookSearchHit(
            chapterIndex = chapter,
            chapterTitle = "第 ${chapter + 1} 章",
            pageIndex = 0,
            snippet = snippet,
            query = query,
        )

    @Test
    fun `回传清单默认选中第一条空清单下标负一`() {
        val hits = listOf(hit(0, "床前明月光"), hit(2, "明月何时照我还"))
        val state = InkBookSearchCore.applyHits("明月", hits)
        assertEquals(2, state.count)
        assertEquals(0, state.selected)
        assertTrue(state.current != null)

        val empty = InkBookSearchCore.applyHits("明月", emptyList())
        assertEquals(0, empty.count)
        assertEquals(-1, empty.selected)
        assertTrue(empty.current == null)
    }

    @Test
    fun `按章分组保留首次出现顺序组内保序`() {
        val hits = listOf(
            hit(2, "乙"),
            hit(0, "甲"),
            hit(2, "丙"),
            hit(0, "丁"),
        )
        val groups = InkBookSearchCore.groupByChapter(hits)
        assertEquals(2, groups.size)
        assertEquals(2, groups[0].chapterIndex)
        assertEquals(2, groups[0].hits.size)
        assertEquals(0, groups[1].chapterIndex)
        assertEquals(2, groups[1].hits.size)
    }

    @Test
    fun `选中下标越界夹取空清单原样返回`() {
        val state = InkBookSearchCore.applyHits("明月", listOf(hit(0, "a"), hit(0, "b")))
        assertEquals(1, InkBookSearchCore.select(state, 5).selected)
        assertEquals(0, InkBookSearchCore.select(state, -3).selected)

        val empty = InkBookSearchCore.empty("明月")
        assertEquals(-1, InkBookSearchCore.select(empty, 2).selected)
    }

    @Test
    fun `段内命中区间大小写不敏感空查询无命中`() {
        val ranges = InkBookSearchCore.highlightRanges("床前明月光 明月", "明月")
        assertEquals(2, ranges.size)
        assertEquals(2..4, ranges[0])
        assertEquals(6..8, ranges[1])

        val ci = InkBookSearchCore.highlightRanges("Moon Moon", "moon")
        assertEquals(2, ci.size)

        assertTrue(InkBookSearchCore.highlightRanges("正文", "").isEmpty())
        assertTrue(InkBookSearchCore.highlightRanges("", "明月").isEmpty())
        assertTrue(InkBookSearchCore.highlightRanges("没有命中", "繁星").isEmpty())
    }
}
