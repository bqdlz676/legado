package io.legado.app.core.host.dictpick2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 长按取词单测：逐条对照派单判据，断言均为具体值——改坏扩展 / 截断 / 成词规则即变红。
 */
class Dictpick2HostTest {

    private fun host() = Dictpick2Host()

    @Test
    fun `plain two hanzi kept whole`() {
        val h = host()
        val r = h.locate("春风", 0)
        assertEquals("春风", r.word)
        assertEquals(Pick2Span(0, 2), r.span)
        assertEquals(2, r.length)
        assertTrue(r.isWord)
        assertEquals(Pick2Mark.OK, r.mark)
        assertEquals(Pick2Stage.Ready, h.stage())
    }

    @Test
    fun `longer run expands to whole hanzi chain`() {
        val h = host()
        val r = h.locate("春风拂面", 1)
        assertEquals("春风拂面", r.word)
        assertEquals(Pick2Span(0, 4), r.span)
        assertTrue(r.isWord)
    }

    @Test
    fun `expansion stops at comma`() {
        val h = host()
        val r = h.locate("春风，拂面", 1)
        assertEquals("春风", r.word)
        assertEquals(Pick2Span(0, 2), r.span)
    }

    @Test
    fun `expansion stops at whitespace`() {
        val h = host()
        val r = h.locate("春风 拂面", 1)
        assertEquals("春风", r.word)
        assertEquals(Pick2Span(0, 2), r.span)
    }

    @Test
    fun `expansion stops at digit`() {
        val h = host()
        val r = h.locate("春风3拂面", 1)
        assertEquals("春风", r.word)
        assertEquals(Pick2Span(0, 2), r.span)
    }

    @Test
    fun `expansion stops at latin letter`() {
        val h = host()
        val r = h.locate("春风abc", 1)
        assertEquals("春风", r.word)
        assertEquals(Pick2Span(0, 2), r.span)
    }

    @Test
    fun `single hanzi not a word`() {
        val h = host()
        val r = h.locate("风", 0)
        assertEquals("风", r.word)
        assertEquals(1, r.length)
        assertFalse(r.isWord)
    }

    @Test
    fun `long run capped at twelve`() {
        val h = host()
        val text = "一二三四五六七八九十一二三四五"
        val r = h.locate(text, 7)
        assertEquals(12, r.length)
        assertEquals(Pick2Mark.CAPPED, r.mark)
        assertEquals(Pick2Stage.Degraded, h.stage())
    }

    @Test
    fun `pivot on punctuation yields empty`() {
        val h = host()
        val r = h.locate("春风，拂面", 2)
        assertTrue(r.word.isEmpty())
        assertEquals(Pick2Mark.EMPTY, r.mark)
        assertEquals(Pick2Stage.Empty, h.stage())
    }

    @Test
    fun `pivot on digit yields empty`() {
        val h = host()
        val r = h.locate("春风3拂面", 2)
        assertTrue(r.word.isEmpty())
        assertEquals(Pick2Mark.EMPTY, r.mark)
    }

    @Test
    fun `negative offset rejected as invalid`() {
        val h = host()
        val r = h.locate("春风", -1)
        assertEquals(Pick2Mark.INVALID, r.mark)
        assertEquals(Pick2Span(0, 0), r.span)
        assertEquals(Pick2Stage.Failed, h.stage())
    }

    @Test
    fun `offset beyond length rejected as invalid`() {
        val h = host()
        val r = h.locate("春风", 2)
        assertEquals(Pick2Mark.INVALID, r.mark)
        assertEquals(Pick2Stage.Failed, h.stage())
    }

    @Test
    fun `empty text rejected as invalid`() {
        val h = host()
        val r = h.locate("", 0)
        assertEquals(Pick2Mark.INVALID, r.mark)
        assertEquals(Pick2Stage.Failed, h.stage())
    }

    @Test
    fun `first char expands right only`() {
        val h = host()
        val r = h.locate("春风", 0)
        assertEquals("春风", r.word)
        assertEquals(Pick2Span(0, 2), r.span)
    }

    @Test
    fun `last char expands left only`() {
        val h = host()
        val r = h.locate("春风", 1)
        assertEquals("春风", r.word)
        assertEquals(Pick2Span(0, 2), r.span)
    }

    @Test
    fun `span matches source interval inside sentence`() {
        val h = host()
        val r = h.locate("看春风拂面吧", 2)
        // 整串均为汉字，按主件口径逐字扩到连续汉字首尾（Dictpick2Host:54-55），得全句 6 字、区间 [0,6)
        assertEquals("看春风拂面吧", r.word)
        assertEquals(Pick2Span(0, 6), r.span)
    }

    @Test
    fun `cap clamps against left edge`() {
        val h = host()
        val text = "一二三四五六七八九十一二三四五"
        val r = h.locate(text, 0)
        assertEquals(12, r.length)
        assertEquals(Pick2Span(0, 12), r.span)
        assertEquals(Pick2Mark.CAPPED, r.mark)
    }

    @Test
    fun `stats count locate empty invalid word`() {
        val h = host()
        h.locate("春风", 0)
        h.locate("春风，拂面", 2)
        h.locate("春风", -1)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（Dictpick2Stats:31）
        assertEquals(3L, snap["locates"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1L, snap["words"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.locate("春风", 0)
        h.accept(Pick2Event.Reset)
        assertEquals(Pick2Stage.Empty, h.stage())
    }

    @Test
    fun `run does not cross punctuation into next chain`() {
        val h = host()
        val r = h.locate("春风，得意", 1)
        assertEquals("春风", r.word)
        assertFalse(r.word.contains("得意"))
    }

    // 对账 · 复位只清轨迹，累计定位与成词计数保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.locate("春风", 0)
        h.accept(Pick2Event.Reset)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["locates"])
        assertEquals(1L, snap["words"])
    }

    // 对账 · 超上限截断登记 capped，定位次数同时计入 locates。
    @Test
    fun `capped recorded in stats`() {
        val h = host()
        h.locate("一二三四五六七八九十一二三四五", 7)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["capped"])
        assertEquals(1L, snap["locates"])
    }
}
