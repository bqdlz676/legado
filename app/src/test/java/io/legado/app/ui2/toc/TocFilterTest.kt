package io.legado.app.ui2.toc

import io.legado.app.ui2.toc.state.ChapterNode
import io.legado.app.ui2.toc.state.filter
import io.legado.app.ui2.toc.state.isCurrentVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 空关键词原样返回；命中子章保留父链；大小写/全半角不敏感；无结果；当前章可见性。 */
class TocFilterTest {

    private fun chapter(
        index: Int,
        title: String,
        children: List<ChapterNode> = emptyList(),
        volume: Boolean = false,
    ) = ChapterNode(index, title, 0, volume, children)

    private fun sampleTree(): List<ChapterNode> = listOf(
        chapter(0, "卷一 开篇", volume = true, children = listOf(
            chapter(1, "第1回 石门初见"),
            chapter(2, "第2回 雨夜投宿"),
        )),
        chapter(3, "卷二 续篇", volume = true, children = listOf(
            chapter(4, "第3回 雪夜重逢"),
        )),
        chapter(5, "第4回 尾声"),
    )

    @Test
    fun `blank keyword returns original list instance`() {
        val list = sampleTree()
        assertSame(list, filter(list, ""))
    }

    @Test
    fun `whitespace only keyword returns original list`() {
        val list = sampleTree()
        assertSame(list, filter(list, "   \u3000 "))
    }

    @Test
    fun `matched child keeps parent volume chain`() {
        val result = filter(sampleTree(), "雨夜")
        assertEquals(1, result.size)
        assertTrue(result[0].isVolume)
        assertEquals("卷一 开篇", result[0].title)
        assertEquals(listOf("第2回 雨夜投宿"), result[0].children.map { it.title })
    }

    @Test
    fun `unmatched sibling branch is dropped`() {
        val result = filter(sampleTree(), "雨夜")
        val titles = result.flatMap { it.children }.map { it.title }
        assertFalse(titles.contains("第3回 雪夜重逢"))
        assertFalse(titles.contains("第4回 尾声"))
    }

    @Test
    fun `match is case insensitive`() {
        val tree = listOf(chapter(0, "Chapter One 开篇"))
        assertEquals(1, filter(tree, "chapter").size)
    }

    @Test
    fun `full width digit matches half width keyword`() {
        val tree = listOf(chapter(0, "第１回 全角数字"))
        assertEquals(1, filter(tree, "1").size)
    }

    @Test
    fun `no result returns empty list`() {
        assertTrue(filter(sampleTree(), "火星上的图书馆").isEmpty())
    }

    @Test
    fun `volume title match retains whole subtree`() {
        val result = filter(sampleTree(), "卷二")
        assertEquals(1, result.size)
        assertEquals(1, result[0].children.size)
        assertEquals("第3回 雪夜重逢", result[0].children[0].title)
    }

    @Test
    fun `current chapter visible when present`() {
        assertTrue(isCurrentVisible(sampleTree(), 2))
    }

    @Test
    fun `current chapter not visible after filtering out`() {
        val filtered = filter(sampleTree(), "雨夜")
        assertFalse(isCurrentVisible(filtered, 4))
    }

    @Test
    fun `empty input list stays empty`() {
        assertTrue(filter(emptyList(), "回").isEmpty())
    }

    @Test
    fun `nested match keeps both ancestor levels`() {
        val tree = listOf(
            chapter(0, "上卷", volume = true, children = listOf(
                chapter(1, "甲篇", children = listOf(chapter(2, "甲之子 藏锋"))),
            )),
        )
        val result = filter(tree, "藏锋")
        assertEquals("上卷", result[0].title)
        assertEquals("甲篇", result[0].children[0].title)
        assertEquals("甲之子 藏锋", result[0].children[0].children[0].title)
    }

    @Test
    fun `spaces inside keyword are ignored`() {
        val tree = listOf(chapter(0, "石门初见"))
        assertEquals(1, filter(tree, "石 门").size)
    }

    @Test
    fun `negative current index is not visible`() {
        assertFalse(isCurrentVisible(sampleTree(), -1))
    }
}
