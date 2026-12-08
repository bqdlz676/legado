package io.legado.app.core.host.cliptrunc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 截断单测：逐条对照派单判据，断言停点边界、省略号、原长保留长与统计具体值。
 */
class CliptruncHostTest {

    private fun host() = CliptruncHost()

    @Test
    fun `body within limit keeps whole text without ellipsis`() {
        val h = host()
        val r = h.truncate("甲乙丙", 10, 100L)
        assertEquals("甲乙丙", r.text)
        assertEquals(3, r.originalLength)
        assertEquals(3, r.retainedLength)
        assertFalse(r.ellipsisAdded)
        assertEquals("无", r.boundary)
        assertEquals(TruncStage.Ready, h.stage())
    }

    @Test
    fun `truncation stops at last sentence period`() {
        val h = host()
        val r = h.truncate("春风又绿江南岸。明月何时照我还。", 8, 100L)
        assertEquals("春风又绿江南岸。……", r.text)
        assertEquals(8, r.retainedLength)
        assertEquals("句末", r.boundary)
        assertTrue(r.ellipsisAdded)
    }

    @Test
    fun `truncation falls back to comma when no period`() {
        val h = host()
        val r = h.truncate("桃之夭夭，灼灼其华。", 6, 100L)
        assertEquals("桃之夭夭，……", r.text)
        assertEquals(5, r.retainedLength)
        assertEquals("逗号", r.boundary)
        assertEquals(TruncStage.Ready, h.stage())
    }

    @Test
    fun `no punctuation hard cuts and degrades`() {
        val h = host()
        val r = h.truncate("春风又绿江南岸明月", 4, 100L)
        assertEquals("春风又绿……", r.text)
        assertEquals(4, r.retainedLength)
        assertEquals("硬切", r.boundary)
        assertEquals(TruncStage.Degraded, h.stage())
    }

    @Test
    fun `zero limit yields failed stage`() {
        val h = host()
        val r = h.truncate("正文", 0, 100L)
        assertEquals(TruncStage.Failed, h.stage())
        assertEquals("", r.text)
        assertEquals(0, r.retainedLength)
    }

    @Test
    fun `blank body yields empty stage`() {
        val h = host()
        val r = h.truncate("   \t", 5, 100L)
        assertEquals(TruncStage.Empty, h.stage())
        assertEquals(0, r.originalLength)
    }

    @Test
    fun `ellipsis flag true only when truncated`() {
        val h = host()
        val short = h.truncate("短", 5, 1L)
        val long = h.truncate("一段很长很长很长很长的正文", 6, 2L)
        assertFalse(short.ellipsisAdded)
        assertTrue(long.ellipsisAdded)
    }

    @Test
    fun `original length equals input body length`() {
        val h = host()
        val r = h.truncate("一二三四五六七八九十", 5, 100L)
        assertEquals(10, r.originalLength)
    }

    @Test
    fun `retained length excludes ellipsis`() {
        val h = host()
        val r = h.truncate("甲乙丙丁戊己庚辛", 5, 100L)
        assertEquals(r.retainedLength + 2, r.text.length)
        assertEquals(5, r.cutAt)
    }

    @Test
    fun `stats record sentence comma and hard cuts`() {
        val h = host()
        h.truncate("甲。乙丙丁戊", 3, 1L)
        h.truncate("桃之夭夭，灼灼", 4, 2L)
        h.truncate("甲乙丙丁戊己", 3, 3L)
        val snap = h.stats().snapshot()
        // snapshot 计数为 Long（CliptruncStats:36），断言按 Long 字面量钉值
        assertEquals(3L, snap["events"])
        assertEquals(1L, snap["sentenceCut"])
        assertEquals(1L, snap["commaCut"])
        assertEquals(1L, snap["hardCut"])
        assertEquals(2L, snap["ellipsis"])
    }

    @Test
    fun `last sentence punctuation inside limit wins`() {
        val h = host()
        val r = h.truncate("甲。乙。丙丁戊己", 6, 100L)
        assertEquals("甲。乙。……", r.text)
        assertEquals(4, r.retainedLength)
        assertEquals("句末", r.boundary)
    }

    @Test
    fun `exclamation mark counts as sentence end`() {
        val h = host()
        val r = h.truncate("快走！前面就是终点", 3, 100L)
        assertEquals("快走！……", r.text)
        assertEquals("句末", r.boundary)
        assertEquals(3, r.cutAt)
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.truncate("一段正文", 3, 100L)
        h.accept(TruncEvent.Reset)
        assertEquals(TruncStage.Empty, h.stage())
        assertEquals("", h.state().text)
        assertEquals(0, h.state().originalLength)
    }

    @Test
    fun `question mark and semicolon treated as sentence end`() {
        val h = host()
        val asked = h.truncate("为何？前路漫漫", 3, 1L)
        val listed = h.truncate("其一；其二其三", 4, 2L)
        assertEquals("为何？……", asked.text)
        assertEquals("句末", asked.boundary)
        assertEquals("其一；……", listed.text)
        assertEquals("句末", listed.boundary)
    }
}
