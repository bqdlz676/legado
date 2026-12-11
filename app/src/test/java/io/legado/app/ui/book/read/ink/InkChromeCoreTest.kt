package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页眉页脚四段装配 / 空态规则纯逻辑单测（H01 / H02 / H05）。
 */
class InkChromeCoreTest {

    @Test
    fun `空白书名章节与缺页落空态段`() {
        val segments = InkChromeCore.assemble(
            bookName = "   ",
            chapterName = null,
            currentPage1 = 0,
            totalPages = 0,
            percent = 0,
            remainMinutes = 0,
        )
        assertEquals("", segments.bookName)
        assertEquals("", segments.chapterName)
        assertEquals("", segments.pageLabel)
        assertEquals("", segments.remainLabel)
        assertFalse(segments.headerVisible)
        assertFalse(segments.footerVisible)
    }

    @Test
    fun `页码标签边界夹取与空总页`() {
        assertEquals("", InkChromeCore.pageLabel(1, 0))
        assertEquals("", InkChromeCore.pageLabel(0, 10))
        assertEquals("1 / 10", InkChromeCore.pageLabel(1, 10))
        assertEquals("10 / 10", InkChromeCore.pageLabel(12, 10))
        assertEquals("3 / 8", InkChromeCore.pageLabel(3, 8))
    }

    @Test
    fun `进度百分比夹取与剩余时长标签`() {
        assertEquals("0%", InkChromeCore.progressLabel(-5))
        assertEquals("100%", InkChromeCore.progressLabel(130))
        assertEquals("42%", InkChromeCore.progressLabel(42))
        assertEquals("", InkChromeCore.remainLabel(0))
        assertEquals("", InkChromeCore.remainLabel(-3))
        assertEquals("剩 12 分钟", InkChromeCore.remainLabel(12))
    }

    @Test
    fun `四段汇总清洗首尾空白`() {
        val segments = InkChromeCore.assemble(
            bookName = "  红楼梦  ",
            chapterName = "  第一回  ",
            currentPage1 = 2,
            totalPages = 6,
            percent = 33,
            remainMinutes = 25,
        )
        assertEquals("红楼梦", segments.bookName)
        assertEquals("第一回", segments.chapterName)
        assertTrue(segments.headerVisible)
        assertTrue(segments.footerVisible)
    }

    @Test
    fun `总页为零与当前页为零分别落空态页脚且章未就绪`() {
        val noTotal = InkChromeCore.assemble(
            bookName = "书",
            chapterName = "章",
            currentPage1 = 2,
            totalPages = 0,
            percent = 50,
            remainMinutes = 10,
        )
        assertFalse(noTotal.chapterReady)
        assertFalse(noTotal.footerVisible)

        val noCursor = InkChromeCore.assemble(
            bookName = "书",
            chapterName = "章",
            currentPage1 = 0,
            totalPages = 6,
            percent = 50,
            remainMinutes = 10,
        )
        assertFalse(noCursor.chapterReady)
        assertFalse(noCursor.footerVisible)
    }
}
