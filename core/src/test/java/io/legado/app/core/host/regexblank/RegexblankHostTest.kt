package io.legado.app.core.host.regexblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 调试空态单测：逐条对照派单判据，断言文案键、建议键与状态均为具体值。
 */
class RegexblankHostTest {

    private fun host() = RegexblankHost()

    @Test
    fun `blank rule assembles rule empty copy`() {
        val h = host()
        val r = h.report("", "春风拂面", 100L)
        assertEquals("rule_empty", r.causeCode)
        assertEquals("regex.blank.rule_empty", r.copyKey)
        assertEquals("regex.blank.fix.rule", r.fixKey)
        assertFalse(r.retryable)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `blank sample assembles sample empty copy`() {
        val h = host()
        val r = h.report("春风", "", 100L)
        assertEquals("sample_empty", r.causeCode)
        assertEquals("regex.blank.sample_empty", r.copyKey)
        assertEquals("regex.blank.fix.sample", r.fixKey)
        assertFalse(r.retryable)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `syntax error assembles failed copy`() {
        val h = host()
        val r = h.report("[未闭合", "春风拂面", 100L)
        assertEquals("syntax_error", r.causeCode)
        assertEquals("regex.blank.syntax_error", r.copyKey)
        assertEquals("regex.blank.fix.syntax", r.fixKey)
        assertTrue(r.retryable)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `clean rule and sample pass ready`() {
        val h = host()
        val r = h.report("春风", "春风拂面", 100L)
        assertEquals("", r.causeCode)
        assertEquals("", r.copyKey)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `whitespace only rule counts empty`() {
        val h = host()
        val r = h.report("   ", "春风拂面", 100L)
        assertEquals("rule_empty", r.causeCode)
    }

    @Test
    fun `whitespace only sample counts empty`() {
        val h = host()
        val r = h.report("春风", "\t", 100L)
        assertEquals("sample_empty", r.causeCode)
    }

    @Test
    fun `report cause rule empty direct`() {
        val h = host()
        val r = h.reportCause(BlankCause.RuleEmpty, 100L)
        assertEquals("regex.blank.rule_empty", r.copyKey)
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `report cause syntax error direct failed`() {
        val h = host()
        val r = h.reportCause(BlankCause.SyntaxError, 100L)
        assertEquals("regex.blank.syntax_error", r.copyKey)
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `retryable flag matches cause`() {
        val h = host()
        assertFalse(h.report(" ", "x", 1L).retryable)
        assertFalse(h.report("x", " ", 1L).retryable)
        assertTrue(h.report("[", "x", 1L).retryable)
    }

    @Test
    fun `stats accumulate blank causes and ready`() {
        val h = host()
        h.report("", "春风拂面", 100L)
        h.report("春风", "", 100L)
        h.report("[", "春风拂面", 100L)
        h.report("春风", "春风拂面", 100L)
        val snap = h.stats().snapshot()
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ruleEmpty"])
        assertEquals(1L, snap["sampleEmpty"])
        assertEquals(1L, snap["syntaxError"])
        assertEquals(1L, snap["ready"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.report("春风", "春风拂面", 100L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("", h.state().copyKey)
    }

    @Test
    fun `report cause sample empty direct keys`() {
        val h = host()
        val r = h.reportCause(BlankCause.SampleEmpty, 100L)
        assertEquals("regex.blank.sample_empty", r.copyKey)
        assertEquals("regex.blank.fix.sample", r.fixKey)
    }
}
