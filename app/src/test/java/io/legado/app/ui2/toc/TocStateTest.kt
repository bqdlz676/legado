package io.legado.app.ui2.toc

import io.legado.app.ui2.toc.state.ChapterNode
import io.legado.app.ui2.toc.state.TocUiState
import io.legado.app.ui2.toc.state.flatten
import io.legado.app.ui2.toc.state.indexOfTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 四态构造与文案/重试标记；flatten 深度优先顺序；indexOfTitle 命中与 -1；嵌套深度。 */
class TocStateTest {

    private fun chapter(
        index: Int,
        title: String,
        chars: Int = 0,
        volume: Boolean = false,
        children: List<ChapterNode> = emptyList(),
    ) = ChapterNode(index, title, chars, volume, children)

    private fun sampleTree(): List<ChapterNode> = listOf(
        chapter(0, "卷一 开篇", volume = true, children = listOf(
            chapter(1, "第1回 石门初见", chars = 120),
            chapter(2, "第2回 雨夜投宿", chars = 90),
        )),
        chapter(3, "卷二 续篇", volume = true, children = listOf(
            chapter(4, "第3回 雪夜重逢", chars = 200),
        )),
        chapter(5, "第4回 尾声", chars = 60),
    )

    @Test
    fun `loading state is loading`() {
        val state: TocUiState = TocUiState.Loading
        assertTrue(state is TocUiState.Loading)
    }

    @Test
    fun `ready state retains chapters and current`() {
        val chapters = sampleTree()
        val state: TocUiState = TocUiState.Ready(chapters, current = 2)
        assertTrue(state is TocUiState.Ready)
        assertEquals(2, (state as TocUiState.Ready).current)
        assertEquals(chapters, (state as TocUiState.Ready).chapters)
    }

    @Test
    fun `empty state is singleton empty`() {
        val state: TocUiState = TocUiState.Empty
        assertTrue(state is TocUiState.Empty)
    }

    @Test
    fun `failed state retains message`() {
        val state: TocUiState = TocUiState.Failed("网络断开")
        assertTrue(state is TocUiState.Failed)
        assertEquals("网络断开", (state as TocUiState.Failed).msg)
    }

    @Test
    fun `loading headline is placeholder`() {
        assertEquals("目录加载中…", TocUiState.Loading.headline())
    }

    @Test
    fun `ready headline reports chapter count`() {
        val state = TocUiState.Ready(sampleTree(), current = 0)
        assertEquals("共 6 章", state.headline())
    }

    @Test
    fun `empty headline says no catalog`() {
        assertEquals("尚无目录", TocUiState.Empty.headline())
    }

    @Test
    fun `failed headline echoes message`() {
        assertEquals("书籍已损坏", TocUiState.Failed("书籍已损坏").headline())
    }

    @Test
    fun `failed blank message falls back to default`() {
        assertEquals("目录解析失败", TocUiState.Failed("").headline())
    }

    @Test
    fun `only failed state can retry`() {
        assertTrue(TocUiState.Failed("x").canRetry())
        assertFalse(TocUiState.Ready(sampleTree(), 0).canRetry())
        assertFalse(TocUiState.Loading.canRetry())
        assertFalse(TocUiState.Empty.canRetry())
    }

    @Test
    fun `flatten walks volume before its children`() {
        val flat = flatten(sampleTree())
        assertEquals(6, flat.size)
        assertEquals("卷一 开篇", flat[0].title)
        assertEquals("第1回 石门初见", flat[1].title)
        assertEquals("第2回 雨夜投宿", flat[2].title)
    }

    @Test
    fun `flatten keeps nested depth order across volumes`() {
        val flat = flatten(sampleTree())
        assertEquals("卷二 续篇", flat[3].title)
        assertEquals("第3回 雪夜重逢", flat[4].title)
        assertEquals("第4回 尾声", flat[5].title)
    }

    @Test
    fun `flatten empty list stays empty`() {
        assertTrue(flatten(emptyList()).isEmpty())
    }

    @Test
    fun `indexOfTitle returns flattened index on hit`() {
        assertEquals(1, indexOfTitle(sampleTree(), "石门"))
    }

    @Test
    fun `indexOfTitle returns minus one when missing`() {
        assertEquals(-1, indexOfTitle(sampleTree(), "不存在的回目"))
    }

    @Test
    fun `indexOfTitle empty keyword returns minus one`() {
        assertEquals(-1, indexOfTitle(sampleTree(), "   "))
    }

    @Test
    fun `nested tree depth is preserved after flatten`() {
        val tree = listOf(
            chapter(0, "上卷", volume = true, children = listOf(
                chapter(1, "甲", children = listOf(chapter(2, "甲之子"))),
            )),
        )
        val flat = flatten(tree)
        assertEquals(listOf("上卷", "甲", "甲之子"), flat.map { it.title })
    }
}
