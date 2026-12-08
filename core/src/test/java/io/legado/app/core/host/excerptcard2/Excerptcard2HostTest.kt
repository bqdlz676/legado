package io.legado.app.core.host.excerptcard2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书摘卡片装配单测：逐条对照派单判据，断言块顺序、块文本、字数与状态均为具体值。
 */
class Excerptcard2HostTest {

    private fun host() = Excerptcard2Host()

    @Test
    fun `ready card carries body and three attribution blocks in order`() {
        val h = host()
        val r = h.report("青山横北郭", "唐诗三百首", "卷一", "十二", 20, 100L)
        assertEquals(4, r.blocks.size)
        assertEquals("body", r.blocks[0].kind)
        assertEquals("book", r.blocks[1].kind)
        assertEquals("chapter", r.blocks[2].kind)
        assertEquals("page", r.blocks[3].kind)
        assertEquals(CardStage.Ready, h.stage())
        assertFalse(r.truncated)
    }

    @Test
    fun `body chars equals displayed body length`() {
        val h = host()
        val r = h.report("青山横北郭", "唐诗三百首", "卷一", "十二", 20, 100L)
        assertEquals("青山横北郭", r.bodyText)
        assertEquals(5, r.bodyChars)
    }

    @Test
    fun `missing attribution leaves only body block`() {
        val h = host()
        val r = h.report("静水绕南城", "", "", "", 20, 100L)
        assertEquals(1, r.blocks.size)
        assertEquals("body", r.blocks[0].kind)
        assertEquals(CardStage.Ready, h.stage())
    }

    @Test
    fun `whitespace only attribution blocks are omitted`() {
        val h = host()
        val r = h.report("静水绕南城", "   ", "\t", "", 20, 100L)
        assertEquals(1, r.blocks.size)
    }

    @Test
    fun `overlong body is truncated and degraded`() {
        val h = host()
        val r = h.report("一二三四五六七八九十", "诗集", "上", "三", 5, 100L)
        assertTrue(r.truncated)
        assertEquals(CardStage.Degraded, h.stage())
        assertEquals(5, r.bodyChars)
    }

    @Test
    fun `truncated body text is first maxChars`() {
        val h = host()
        val r = h.report("一二三四五六七八九十", "诗集", "上", "三", 5, 100L)
        assertEquals("一二三四五", r.bodyText)
    }

    @Test
    fun `blank body yields empty stage and no blocks`() {
        val h = host()
        val r = h.report("", "诗集", "上", "三", 20, 100L)
        assertEquals(CardStage.Empty, h.stage())
        assertTrue(r.blocks.isEmpty())
        assertEquals(0, r.bodyChars)
    }

    @Test
    fun `whitespace only body yields empty stage`() {
        val h = host()
        val r = h.report("   \t ", "诗集", "上", "三", 20, 100L)
        assertEquals(CardStage.Empty, h.stage())
    }

    @Test
    fun `zero max chars is failed`() {
        val h = host()
        val r = h.report("青山横北郭", "诗集", "上", "三", 0, 100L)
        assertEquals(CardStage.Failed, h.stage())
        assertTrue(r.blocks.isEmpty())
    }

    @Test
    fun `negative max chars is failed`() {
        val h = host()
        val r = h.report("青山横北郭", "诗集", "上", "三", -3, 100L)
        assertEquals(CardStage.Failed, h.stage())
    }

    @Test
    fun `stats accumulate ready degraded empty and failed`() {
        val h = host()
        h.report("青山横北郭", "诗集", "上", "三", 20, 1L)
        h.report("一二三四五六七八九十", "诗集", "上", "三", 5, 2L)
        h.report("", "诗集", "上", "三", 20, 3L)
        h.report("青山横北郭", "诗集", "上", "三", 0, 4L)
        val snap = h.stats().snapshot()
        assertEquals(4, snap["events"])
        assertEquals(1, snap["ready"])
        assertEquals(1, snap["degraded"])
        assertEquals(1, snap["empty"])
        assertEquals(1, snap["failed"])
        assertEquals(4, snap["blocksEmitted"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.report("青山横北郭", "诗集", "上", "三", 20, 100L)
        h.accept(CardEvent.Reset)
        assertEquals(CardStage.Empty, h.stage())
        assertEquals("", h.state().bodyText)
        assertTrue(h.state().blocks.isEmpty())
    }

    @Test
    fun `attribution block texts are recorded verbatim`() {
        val h = host()
        val r = h.report("静水绕南城", "东坡乐府", "江城子", "七", 20, 100L)
        assertEquals("东坡乐府", r.blocks[1].text)
        assertEquals("江城子", r.blocks[2].text)
        assertEquals("七", r.blocks[3].text)
    }

    @Test
    fun `ready body text keeps trimmed whitespace`() {
        val h = host()
        val r = h.report("  静水绕南城  ", "东坡乐府", "", "", 20, 100L)
        assertEquals("静水绕南城", r.bodyText)
        assertEquals(5, r.bodyChars)
    }

    // 对账 · 复位只回空闲面孔，事件总数、放行与累计块数保留。
    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.report("青山横北郭", "唐诗三百首", "卷一", "十二", 20, 1L)
        h.accept(CardEvent.Reset)
        val snap = h.stats().snapshot()
        assertEquals(1, snap["events"])
        assertEquals(1, snap["ready"])
        assertEquals(4, snap["blocksEmitted"])
    }

    // 对账 · 回执时刻原样留痕，不取系统钟。
    @Test
    fun `now ms carried in snapshot state`() {
        val h = host()
        h.report("青山横北郭", "诗集", "上", "三", 20, 100L)
        assertEquals(100L, h.state().nowMs)
    }
}
