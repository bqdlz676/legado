package io.legado.app.core.host.clipfmt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引用格式单测：逐条对照派单判据，断言四套成品字符串、缺失项数、状态与统计具体值。
 */
class ClipfmtHostTest {

    private fun host() = ClipfmtHost()

    @Test
    fun `full metadata passes ready and plain has book author chapter body`() {
        val h = host()
        val r = h.format("红楼梦", "曹雪芹", "第一回", "满纸荒唐言", 0, 100L)
        assertEquals(FormatStage.Ready, h.stage())
        assertEquals("《红楼梦》 曹雪芹｜章节：第一回\n满纸荒唐言", r.plain)
        assertEquals(0, r.missingMeta)
    }

    @Test
    fun `missing author degrades and falls back to anonymous`() {
        val h = host()
        val r = h.format("红楼梦", "", "第一回", "满纸荒唐言", 0, 100L)
        assertEquals(FormatStage.Degraded, h.stage())
        assertEquals(1, r.missingMeta)
        assertTrue(r.plain.contains("佚名"))
    }

    @Test
    fun `blank body yields empty stage`() {
        val h = host()
        val r = h.format("红楼梦", "曹雪芹", "第一回", "   ", 0, 100L)
        assertEquals(FormatStage.Empty, h.stage())
        assertEquals("", r.plain)
        assertEquals(0, r.charCount)
    }

    @Test
    fun `negative page yields failed stage`() {
        val h = host()
        val r = h.format("红楼梦", "曹雪芹", "第一回", "正文", -1, 100L)
        assertEquals(FormatStage.Failed, h.stage())
        assertEquals("", r.paged)
    }

    @Test
    fun `positive page appears in paged format`() {
        val h = host()
        val r = h.format("红楼梦", "曹雪芹", "第一回", "正文", 12, 100L)
        assertTrue(r.paged.contains("第 12 页"))
        assertTrue(r.paged.contains("《红楼梦》曹雪芹 第一回"))
    }

    @Test
    fun `plain char count equals plain length`() {
        val h = host()
        val r = h.format("书", "作者", "章节", "正文", 0, 100L)
        assertEquals(r.plain.length, r.charCount)
        assertTrue(r.charCount > 0)
    }

    @Test
    fun `all metadata missing fills three placeholders`() {
        val h = host()
        val r = h.format("", "", "", "正文", 0, 100L)
        assertEquals(3, r.missingMeta)
        assertEquals("> 正文\n>\n> ——《无题》·佚名（未分章）", r.markdown)
        assertTrue(r.markdown.contains("无题"))
        assertTrue(r.markdown.contains("佚名"))
        assertTrue(r.markdown.contains("未分章"))
    }

    @Test
    fun `minimal format flattens body newline into space`() {
        val h = host()
        val r = h.format("书", "作者", "章节", "甲\n乙", 0, 100L)
        assertEquals("《书》·作者：甲 乙", r.minimal)
    }

    @Test
    fun `markdown quote keeps body line and dash attribution`() {
        val h = host()
        val r = h.format("书", "作者", "章节", "正文", 0, 100L)
        assertEquals("> 正文\n>\n> ——《书》·作者（章节）", r.markdown)
    }

    @Test
    fun `stats accumulate ready degraded empty failed`() {
        val h = host()
        h.format("书", "作者", "章节", "正文", 0, 1L)
        h.format("书", "", "章节", "正文", 0, 2L)
        h.format("书", "作者", "章节", "", 0, 3L)
        h.format("书", "作者", "章节", "正文", -2, 4L)
        val snap = h.stats().snapshot()
        assertEquals(4, snap["events"])
        assertEquals(1, snap["ready"])
        assertEquals(1, snap["degraded"])
        assertEquals(1, snap["empty"])
        assertEquals(1, snap["failed"])
    }

    @Test
    fun `formatted count records every nonblank body`() {
        val h = host()
        h.format("书", "作者", "章节", "正文", 0, 1L)
        h.format("书", "作者", "章节", "另一段", 0, 2L)
        h.format("书", "作者", "章节", "", 0, 3L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap["formatted"])
    }

    @Test
    fun `meta missing accumulates across reports`() {
        val h = host()
        h.format("", "作者", "章节", "正文", 0, 1L)
        h.format("书", "", "", "正文", 0, 2L)
        val snap = h.stats().snapshot()
        assertEquals(3, snap["metaMissing"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.format("书", "作者", "章节", "正文", 0, 100L)
        h.accept(FormatEvent.Reset)
        assertEquals(FormatStage.Empty, h.stage())
        assertEquals("", h.state().plain)
        assertEquals(0, h.state().charCount)
    }

    @Test
    fun `accept report event routes to format`() {
        val h = host()
        val event = FormatEvent.Report(FormatInput("书", "作者", "章节", "正文", 0, 7L))
        val r = h.accept(event)
        assertEquals(FormatStage.Ready, h.stage())
        assertEquals("《书》·作者：正文", r.minimal)
        assertEquals(7L, r.nowMs)
    }
}
