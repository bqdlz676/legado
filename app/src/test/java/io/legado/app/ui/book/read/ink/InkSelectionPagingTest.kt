package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [spanAcrossPages] 纯 JVM 单测：同页退化 / 跨一页正序 / 跨页逆序（反手拖）/ 跨多页 /
 * 空白位吸附 / 页序颠倒 / 空提供者 / 单页末字贴页尾，另补同页逆序与焦点页空两例。
 */
class InkSelectionPagingTest {

    private fun cells(vararg offsets: Int): List<PagingCell> =
        offsets.map { PagingCell(char = 'a', offset = it, x = 0f, y = 0f, width = 1f, height = 1f) }

    private fun provider(vararg pages: Pair<Int, List<PagingCell>>): PageCellsProvider {
        val map = pages.toMap()
        return PageCellsProvider { map[it].orEmpty() }
    }

    @Test
    fun `同页退化为普通区间`() {
        val p = provider(0 to cells(0, 1, 2, 3, 4))
        val span = requireNotNull(
            spanAcrossPages(p, anchorPage = 0, anchorOffset = 2, focusPage = 0, focusOffset = 4)
        ) { "同页两端均有字位，应归并出非空选区" }

        assertTrue(span.isSinglePage)
        assertEquals(0, span.startPage)
        assertEquals(0, span.endPage)
        assertEquals(2, span.startOffset)
        assertEquals(5, span.endExclusive)
        assertEquals(3, span.length)
        assertEquals(setOf(0), span.cellsByPage.keys)
    }

    @Test
    fun `跨一页正序归并两端页字位`() {
        val p = provider(
            0 to cells(0, 1, 2, 3, 4),
            1 to cells(5, 6, 7, 8, 9),
        )
        val span = requireNotNull(
            spanAcrossPages(p, anchorPage = 0, anchorOffset = 1, focusPage = 1, focusOffset = 7)
        ) { "跨一页正序两端均有字位，应归并出非空选区" }

        assertTrue(!span.isSinglePage)
        assertEquals(0, span.startPage)
        assertEquals(1, span.endPage)
        assertEquals(1, span.startOffset)
        assertEquals(8, span.endExclusive)
        assertEquals(2, span.cellsByPage.size)
        assertEquals(5, span.cellsByPage.getValue(0).size)
        assertEquals(5, span.cellsByPage.getValue(1).size)
    }

    @Test
    fun `跨页逆序反手拖归一为起点在前`() {
        val p = provider(
            0 to cells(0, 1, 2, 3, 4),
            1 to cells(5, 6, 7, 8, 9),
        )
        // 锚点在第二页末尾，焦点在第一页前部（反手拖）。
        val span = requireNotNull(
            spanAcrossPages(p, anchorPage = 1, anchorOffset = 9, focusPage = 0, focusOffset = 1)
        ) { "反手拖两端均有字位，归一后应归并出非空选区" }

        assertEquals(0, span.startPage)
        assertEquals(1, span.endPage)
        assertEquals(1, span.startOffset)
        assertEquals(10, span.endExclusive)
        assertEquals(9, span.length)
    }

    @Test
    fun `跨多页收齐中间全部页`() {
        val p = provider(
            0 to cells(0, 1, 2, 3, 4),
            1 to cells(5, 6, 7, 8, 9),
            2 to cells(10, 11, 12, 13, 14),
        )
        val span = requireNotNull(
            spanAcrossPages(p, anchorPage = 0, anchorOffset = 0, focusPage = 2, focusOffset = 12)
        ) { "跨多页两端均有字位，应收齐出非空选区" }

        assertTrue(!span.isSinglePage)
        assertEquals(0, span.startPage)
        assertEquals(2, span.endPage)
        assertEquals(0, span.startOffset)
        assertEquals(13, span.endExclusive)
        assertEquals(3, span.cellsByPage.size)
        assertEquals(5, span.cellsByPage.getValue(1).size)
    }

    @Test
    fun `端点落在空白靶位就近吸附最近字位`() {
        val p = provider(0 to cells(0, 2, 4))
        // 下标 3 无字形：前驱 2（距离 1）、后继 4（距离 1），平局吸附前驱。
        val span = requireNotNull(
            spanAcrossPages(p, anchorPage = 0, anchorOffset = 3, focusPage = 0, focusOffset = 4)
        ) { "空白靶位应吸附到最近字位，返回非空选区" }

        assertEquals(2, span.startOffset)
        assertEquals(5, span.endExclusive)
        assertEquals(3, span.length)
    }

    @Test
    fun `页序颠倒两端交换归一`() {
        val p = provider(
            0 to cells(0, 1, 2, 3, 4),
            1 to cells(5, 6, 7, 8, 9),
            2 to cells(10, 11, 12, 13, 14),
        )
        // 锚点第三页、焦点第一页：输入页序颠倒。
        val span = requireNotNull(
            spanAcrossPages(p, anchorPage = 2, anchorOffset = 14, focusPage = 0, focusOffset = 0)
        ) { "页序颠倒两端均有字位，交换归一后应返回非空选区" }

        assertEquals(0, span.startPage)
        assertEquals(2, span.endPage)
        assertEquals(0, span.startOffset)
        assertEquals(15, span.endExclusive)
        assertEquals(3, span.cellsByPage.size)
    }

    @Test
    fun `空提供者返回 null`() {
        val p = provider(0 to emptyList(), 1 to emptyList())
        val span = spanAcrossPages(p, anchorPage = 0, anchorOffset = 0, focusPage = 1, focusOffset = 0)
        assertNull(span)
    }

    @Test
    fun `单页末字贴页尾选区长度为一`() {
        val p = provider(0 to cells(0, 1, 2, 3, 4, 5, 6, 7, 8, 9))
        val span = requireNotNull(
            spanAcrossPages(p, anchorPage = 0, anchorOffset = 9, focusPage = 0, focusOffset = 9)
        ) { "末字贴页尾应返回长度为一的非空选区" }

        assertTrue(span.isSinglePage)
        assertEquals(9, span.startOffset)
        assertEquals(10, span.endExclusive)
        assertEquals(1, span.length)
    }

    @Test
    fun `同页逆序锚点在后归一为起点在前`() {
        val p = provider(0 to cells(0, 1, 2, 3, 4))
        val span = requireNotNull(
            spanAcrossPages(p, anchorPage = 0, anchorOffset = 4, focusPage = 0, focusOffset = 1)
        ) { "同页逆序两端均有字位，归一后应返回非空选区" }

        assertTrue(span.isSinglePage)
        assertEquals(1, span.startOffset)
        assertEquals(5, span.endExclusive)
        assertEquals(4, span.length)
    }

    @Test
    fun `焦点页无字位返回 null`() {
        val p = provider(0 to cells(0, 1, 2), 1 to emptyList())
        val span = spanAcrossPages(p, anchorPage = 0, anchorOffset = 0, focusPage = 1, focusOffset = 0)
        assertNull(span)
    }
}
