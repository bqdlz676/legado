package io.legado.app.core.host.excerptblankk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摘录空态单测：逐条对照派单判据，断言场景码、文案键、建议键与状态均为具体值。
 */
class ExcerptblankkHostTest {

    private fun host() = ExcerptblankkHost()

    @Test
    fun `empty excerpt assembles empty excerpt copy`() {
        val h = host()
        val r = h.report("", 100, 100L)
        assertEquals("empty_excerpt", r.causeCode)
        assertEquals("excerpt.blank.empty_excerpt", r.copyKey)
        assertEquals("excerpt.blank.fix.write", r.fixKey)
        assertEquals(BlankStage.Empty, h.stage())
        assertFalse(r.retryable)
    }

    @Test
    fun `whitespace only assembles blank only copy`() {
        val h = host()
        val r = h.report("   \t ", 100, 100L)
        assertEquals("blank_only", r.causeCode)
        assertEquals("excerpt.blank.blank_only", r.copyKey)
        assertEquals("excerpt.blank.fix.trim", r.fixKey)
        assertEquals(BlankStage.Empty, h.stage())
        assertFalse(r.retryable)
    }

    @Test
    fun `oversized without valid sentence degrades`() {
        val h = host()
        val r = h.report("aaaaaaaaaaaaaaaaaaaaaaaaaaaa", 10, 100L)
        assertEquals("oversized_no_sentence", r.causeCode)
        assertEquals("excerpt.blank.oversized", r.copyKey)
        assertEquals("excerpt.blank.fix.shorten", r.fixKey)
        assertEquals(BlankStage.Degraded, h.stage())
        assertTrue(r.retryable)
    }

    @Test
    fun `valid excerpt passes ready`() {
        val h = host()
        val r = h.report("青山横北郭，白水绕东城。", 100, 100L)
        assertEquals("", r.causeCode)
        assertEquals("", r.copyKey)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `blank only cause is not retryable`() {
        val h = host()
        assertFalse(h.report("  ", 100, 1L).retryable)
    }

    @Test
    fun `oversized cause is retryable`() {
        val h = host()
        assertTrue(h.report("aaaaaaaaaaaaaaaaaaaaaaaaaaaa", 10, 1L).retryable)
    }

    @Test
    fun `zero max len is failed`() {
        val h = host()
        h.report("青山横北郭", 0, 100L)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `negative max len is failed`() {
        val h = host()
        h.report("青山横北郭", -5, 100L)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `oversized text with cjk passes ready`() {
        val h = host()
        val longText = "春风得意马蹄疾".repeat(10)
        val r = h.report(longText, 10, 100L)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `oversized text ending with punctuation passes ready`() {
        val h = host()
        val r = h.report("aaaaaaaaaaaaaaaaaaaaaaaaaaaa!", 10, 100L)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `stats accumulate ready degraded and empty`() {
        val h = host()
        h.report("青山横北郭", 100, 1L)
        h.report("aaaaaaaaaaaaaaaaaaaaaaaaaaaa", 10, 2L)
        h.report("", 100, 3L)
        h.report("  ", 100, 4L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（ExcerptblankkStats:27），字面量用 Long
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(2L, snap["empty"])
        assertEquals(1L, snap["oversized"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.report("青山横北郭", 100, 100L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("", h.state().copyKey)
    }

    @Test
    fun `empty excerpt fix key is write`() {
        val h = host()
        val r = h.report("", 100, 100L)
        assertEquals("excerpt.blank.fix.write", r.fixKey)
    }

    // 对账 · 复位只回空闲面孔，事件总数与放行计数保留。
    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.report("青山横北郭", 100, 1L)
        h.accept(BlankEvent.Reset)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（ExcerptblankkStats:27），字面量用 Long
        assertEquals(1L, snap["events"])
        assertEquals(1L, snap["ready"])
    }

    // 对账 · 回执时刻原样留痕，不取系统钟。
    @Test
    fun `now ms carried in snapshot state`() {
        val h = host()
        h.report("青山横北郭", 100, 100L)
        assertEquals(100L, h.state().nowMs)
    }
}
