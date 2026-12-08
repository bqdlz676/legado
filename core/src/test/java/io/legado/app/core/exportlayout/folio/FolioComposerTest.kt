package io.legado.app.core.exportlayout.folio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * exportlayout/folio 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空文档基线、首页免页眉、首页页脚保留、奇偶页对齐与侧别、页码递增、
 * 页眉带书名、关闭免页眉、整本关页眉、对齐口径留痕、时间戳回传。
 */
class FolioComposerTest {

    private fun spec(
        totalPages: Int,
        showHeader: Boolean = true,
        firstPageNoHeader: Boolean = true,
    ) = FolioSpec(
        totalPages = totalPages,
        showHeader = showHeader,
        firstPageNoHeader = firstPageNoHeader,
        oddAlign = FolioAlign.Right,
        evenAlign = FolioAlign.Left,
    )

    @Test
    fun `空文档返回空占位并留痕`() {
        val sheet = FolioComposer.compose(spec(0), title = "诗经", nowMs = 100)
        assertTrue(sheet.marks.isEmpty())
        assertTrue(sheet.traces.any { it is FolioTrace.EmptyDocument })
        assertEquals(100, sheet.recordedAtMs)
        assertFalse(sheet.invalid)
    }

    @Test
    fun `首页免页眉且侧别标记为首页`() {
        val sheet = FolioComposer.compose(spec(3), title = "诗经", nowMs = 200)
        val first = sheet.marks[0]
        assertNull(first.header)
        assertEquals(FolioSide.First, first.side)
        assertTrue(sheet.traces.any { it is FolioTrace.HeaderSuppressedFirst })
    }

    @Test
    fun `首页页脚页码保留`() {
        val sheet = FolioComposer.compose(spec(3), title = "诗经", nowMs = 210)
        assertEquals("1", sheet.marks[0].footer)
    }

    @Test
    fun `奇数页靠右对齐且侧别为奇`() {
        val sheet = FolioComposer.compose(spec(3), title = "诗经", nowMs = 220)
        val third = sheet.marks[2]
        assertEquals(FolioAlign.Right, third.align)
        assertEquals(FolioSide.Odd, third.side)
    }

    @Test
    fun `偶数页靠左对齐且侧别为偶`() {
        val sheet = FolioComposer.compose(spec(3), title = "诗经", nowMs = 230)
        val second = sheet.marks[1]
        assertEquals(FolioAlign.Left, second.align)
        assertEquals(FolioSide.Even, second.side)
    }

    @Test
    fun `页码从一递增到总页数`() {
        val sheet = FolioComposer.compose(spec(3), title = "诗经", nowMs = 240)
        assertEquals(listOf(1, 2, 3), sheet.marks.map { it.pageNo })
        assertEquals(3, sheet.marks.size)
    }

    @Test
    fun `非首页页眉带书名占位`() {
        val sheet = FolioComposer.compose(spec(3), title = "诗经", nowMs = 250)
        assertEquals("诗经", sheet.marks[1].header)
    }

    @Test
    fun `关闭首页免页眉后首页带页眉且无压制留痕`() {
        val sheet = FolioComposer.compose(spec(3, firstPageNoHeader = false), title = "诗经", nowMs = 260)
        assertEquals("诗经", sheet.marks[0].header)
        assertFalse(sheet.traces.any { it is FolioTrace.HeaderSuppressedFirst })
    }

    @Test
    fun `整本关闭页眉则各页页眉均为空`() {
        val sheet = FolioComposer.compose(spec(3, showHeader = false), title = "诗经", nowMs = 270)
        assertTrue(sheet.marks.all { it.header == null })
    }

    @Test
    fun `对齐口径落位留痕并带回奇偶方向`() {
        val sheet = FolioComposer.compose(spec(3), title = "诗经", nowMs = 280)
        val applied = sheet.traces.filterIsInstance<FolioTrace.AlignmentApplied>().firstOrNull()
        assertTrue(applied != null)
        assertEquals(FolioAlign.Right, applied!!.oddAlign)
        assertEquals(FolioAlign.Left, applied.evenAlign)
    }

    @Test
    fun `时间戳随回执回传`() {
        val sheet = FolioComposer.compose(spec(3), title = "诗经", nowMs = 290)
        assertEquals(290, sheet.recordedAtMs)
    }

    @Test
    fun `negative total pages rejected invalid`() {
        val sheet = FolioComposer.compose(spec(-2), title = "诗经", nowMs = 300)
        assertTrue(sheet.invalid)
        assertTrue(sheet.marks.isEmpty())
        assertEquals(300, sheet.recordedAtMs)
    }
}
