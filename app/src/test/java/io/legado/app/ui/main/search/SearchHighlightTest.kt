package io.legado.app.ui.main.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 高亮切分单测：覆盖命中 / 未命中 / 空文本 / 空查询 / 多命中 / 长查询 / 大小写 / CJK / 合并相邻。
 */
class SearchHighlightTest {

    @Test
    fun `empty text yields empty segments`() {
        assertEquals(emptyList<MatchSegment>(), SearchHighlight.split("", "左传"))
    }

    @Test
    fun `blank query keeps whole text normal`() {
        val seg = SearchHighlight.split("春秋左传", "")
        assertEquals(1, seg.size)
        assertFalse(seg.single().highlighted)
        assertEquals("春秋左传", seg.single().text)
    }

    @Test
    fun `whitespace only query keeps whole text normal`() {
        val seg = SearchHighlight.split("史记", "   ")
        assertEquals("史记", seg.single().text)
        assertFalse(seg.single().highlighted)
    }

    @Test
    fun `no match keeps whole text normal`() {
        val seg = SearchHighlight.split("春秋左传", "史记")
        assertEquals(1, seg.size)
        assertFalse(seg.single().highlighted)
    }

    @Test
    fun `single match splits normal and highlighted`() {
        // 非汉字样例（ASCII）：普通段 + 高亮段各一，切分结构不变量与原 CJK 用例一致。
        val seg = SearchHighlight.split("ab ac", "ac")
        assertEquals(
            listOf(
                MatchSegment("ab ", false),
                MatchSegment("ac", true),
            ),
            seg,
        )
    }

    @Test
    fun `multiple matches each highlighted`() {
        val seg = SearchHighlight.split("左传·庄公十年 左传", "左传")
        assertEquals(
            listOf(
                MatchSegment("左传", true),
                MatchSegment("·庄公十年 ", false),
                MatchSegment("左传", true),
            ),
            seg,
        )
    }

    @Test
    fun `case insensitive latin match`() {
        val seg = SearchHighlight.split("Spring and Autumn", "spring")
        assertEquals(true, seg.first().highlighted)
        assertEquals("Spring", seg.first().text)
    }

    @Test
    fun `query longer than text falls back to normal`() {
        val seg = SearchHighlight.split("春秋", "春秋左传")
        assertEquals(1, seg.size)
        assertFalse(seg.single().highlighted)
    }

    @Test
    fun `adjacent same color segments merge`() {
        // "aa" 命中两次相邻 → 合并为一段高亮 "aaaa"
        val seg = SearchHighlight.split("aaaa", "aa")
        assertEquals(1, seg.size)
        assertEquals(true, seg.single().highlighted)
        assertEquals("aaaa", seg.single().text)
    }

    @Test
    fun `cjk substring match at head and tail`() {
        val seg = SearchHighlight.split("史记·廉颇蔺相如列传", "史记")
        assertEquals("史记", seg.first().text)
        assertEquals(true, seg.first().highlighted)
    }

    @Test
    fun `oversized 10k needle matches truncated prefix without inflating segments`() {
        val prefix = "春".repeat(SearchHighlight.MAX_HIGHLIGHT_NEEDLE_LENGTH)
        val hay = prefix + "末"
        val needle = "春".repeat(10_000)
        val seg = SearchHighlight.split(hay, needle)

        // 不抛异常；超长 needle 先截断到上限，只拿前缀命中；高亮段长度等于上限而非 10k；
        // 片段拼回仍等于原文，总长不增、不越界。
        assertEquals(2, seg.size)
        assertEquals(true, seg.first().highlighted)
        assertEquals(prefix, seg.first().text)
        assertEquals(SearchHighlight.MAX_HIGHLIGHT_NEEDLE_LENGTH, seg.first().text.length)
        assertFalse(seg.last().highlighted)
        assertEquals("末", seg.last().text)
        assertEquals(hay.length, seg.sumOf { it.text.length })
    }

    @Test
    fun `needle exactly at upper bound still matches`() {
        val needle = "史".repeat(SearchHighlight.MAX_HIGHLIGHT_NEEDLE_LENGTH)
        val hay = needle + "附文"
        val seg = SearchHighlight.split(hay, needle)

        assertEquals(2, seg.size)
        assertEquals(true, seg.first().highlighted)
        assertEquals(SearchHighlight.MAX_HIGHLIGHT_NEEDLE_LENGTH, seg.first().text.length)
        assertEquals(hay.length, seg.sumOf { it.text.length })
    }

    @Test
    fun `text shorter than bound needle falls back to normal`() {
        val hay = "春秋"
        val needle = "春秋左传·庄公十年" // 10 字，在守卫上限内，但长于正文
        val seg = SearchHighlight.split(hay, needle)

        assertEquals(1, seg.size)
        assertFalse(seg.single().highlighted)
        assertEquals(hay.length, seg.sumOf { it.text.length })
    }

    @Test
    fun `mixed case query matches case insensitively within guard`() {
        val hay = "Spring and Autumn Annals"
        val seg = SearchHighlight.split(hay, "SPRING and autumn")

        assertEquals(true, seg.first().highlighted)
        assertEquals("Spring and Autumn", seg.first().text)
        assertEquals(hay.length, seg.sumOf { it.text.length })
    }
}
