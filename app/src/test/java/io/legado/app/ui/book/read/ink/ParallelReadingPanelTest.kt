package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 对照阅读纯函数单测（Y-04）。
 *
 * 覆盖：相同文本零差异、单字插入、全异两侧全长、空串对非空串、600dp 断点边界、
 * 多注本初始选中逻辑；另补公共前后缀保留、单字删除、联动滚动比例折算三组边界。
 * 本类只打纯函数，不实例化 Composable，无 Android / Compose 运行时依赖。
 */
class ParallelReadingPanelTest {

    private fun variant(id: String, name: String, body: String) = ParallelText(id, name, body)

    @Test
    fun `逐字相同的两侧不产出差异区间`() {
        assertEquals(emptyList<IntRange>(), diffRanges("学而时习之", "学而时习之"))
    }

    @Test
    fun `单字插入只在多出一侧标出插入区间`() {
        val a = "abc"
        val b = "abxc"
        assertEquals(emptyList<IntRange>(), diffRanges(a, b))
        assertEquals(listOf(2..2), diffRanges(b, a))
    }

    @Test
    fun `完全不同的两串两侧各自返回全长区间`() {
        assertEquals(listOf(0..2), diffRanges("abc", "xyz"))
        assertEquals(listOf(0..2), diffRanges("xyz", "abc"))
    }

    @Test
    fun `空串对非空串：空侧不落标，非空侧整段落标`() {
        assertEquals(emptyList<IntRange>(), diffRanges("", "abc"))
        assertEquals(listOf(0..2), diffRanges("abc", ""))
    }

    @Test
    fun `600dp 断点边界：599 上下堆叠，600 左右并排`() {
        assertFalse(shouldSplitHorizontally(599))
        assertTrue(shouldSplitHorizontally(600))
        assertTrue(shouldSplitHorizontally(601))
        assertFalse(shouldSplitHorizontally(0))
    }

    @Test
    fun `多注本初始选中第 0 个，空列表返回 -1`() {
        assertEquals(-1, initialVariantIndex(emptyList()))
        val variants = listOf(
            variant("zhongs", "中华书局本", "正文一"),
            variant("jigu", "汲古阁本", "正文二"),
        )
        assertEquals(0, initialVariantIndex(variants))
    }

    @Test
    fun `公共前后缀保留，仅异文字落标`() {
        assertEquals(listOf(3..3), diffRanges("学而第一", "学而第二"))
        assertEquals(listOf(3..3), diffRanges("学而第二", "学而第一"))
    }

    @Test
    fun `单字替换两侧各落一处异文`() {
        assertEquals(listOf(1..1), diffRanges("axc", "abc"))
        assertEquals(listOf(1..1), diffRanges("abc", "axc"))
    }

    @Test
    fun `联动滚动比例按条目数折算并越界收敛`() {
        assertEquals(0, proportionalIndex(0, 4, 2))
        assertEquals(1, proportionalIndex(3, 4, 2))
        assertEquals(2, proportionalIndex(5, 1, 3))
    }
}
