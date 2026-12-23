package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录装配与目录状态纯逻辑单测（交付 3）。
 */
class D20TocStateTest {

    private fun raw(index: Int, title: String, read: Boolean) =
        D20TocPanelModel.RawChapter(index = index, title = title, read = read)

    @Test
    fun `装配标题空白兜底第N章已读计数`() {
        val entries = D20TocPanelModel.build(
            listOf(
                raw(0, "第一章 开篇", true),
                raw(1, "", false),
            ),
        )
        assertEquals("第 2 章", entries[1].title)
        assertEquals(1, D20TocPanelModel.readCount(entries))
        assertFalse(D20TocPanelModel.isEmpty(entries))
    }

    @Test
    fun `选中下标越界回落空空目录安全空操作`() {
        val state = D20TocState(
            initial = D20TocPanelModel.build(listOf(raw(0, "章一", false))),
            orientation = ReaderScript.ClassicalVertical,
        )

        state.select(5)
        assertNull(state.selectedIndex)

        val empty = D20TocState(emptyList(), ReaderScript.ModernHorizontal)
        empty.select(0)
        assertNull(empty.selectedIndex)
        assertEquals(0, empty.readCount)
    }

    @Test
    fun `方向切换保留选中项与滚动锚定`() {
        val state = D20TocState(
            initial = D20TocPanelModel.build(listOf(raw(0, "章一", false), raw(1, "章二", false))),
            orientation = ReaderScript.ClassicalVertical,
        )
        state.select(1)
        state.anchorScroll(1)

        state.syncOrientation(ReaderScript.ModernHorizontal)
        assertEquals(ReaderScript.ModernHorizontal, state.orientation)
        assertEquals(1, state.selectedIndex)
        assertEquals(1, state.scrollIndex)
    }

    @Test
    fun `重建目录保留合法选中越界选中清空已读标记翻转`() {
        val state = D20TocState(
            initial = D20TocPanelModel.build(listOf(raw(0, "章一", false))),
            orientation = ReaderScript.ModernHorizontal,
        )
        state.select(0)

        state.replaceChapters(D20TocPanelModel.build(listOf(raw(0, "新章一", true), raw(1, "新章二", false))))
        assertEquals(0, state.selectedIndex)

        state.toggleRead(1)
        assertTrue(state.chapters[1].read)
        state.toggleRead(1)
        assertFalse(state.chapters[1].read)

        state.replaceChapters(D20TocPanelModel.build(emptyList()))
        assertNull(state.selectedIndex)
    }
}
