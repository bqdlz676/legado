package io.legado.app.core.host.rubyblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** rubyblank 空态兜底纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class RubyblankHostTest {

    @Test
    fun `text empty outranks ruby empty`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(true, true, 30, 20, 1000L))
        assertEquals(BlankKind.TextEmpty, h.state.kind)
        assertEquals(RubyblankStage.Empty, h.stage)
        assertEquals("ruby.blank.text_empty", h.state.messageKey)
        assertEquals(RubyBlankMark.TEXT_EMPTY, h.lastMark)
    }

    @Test
    fun `ruby empty yields ruby blank key`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, true, 30, 20, 1000L))
        assertEquals(BlankKind.RubyEmpty, h.state.kind)
        assertEquals("ruby.blank.ruby_empty", h.state.messageKey)
        assertEquals(RubyBlankMark.RUBY_EMPTY, h.lastMark)
    }

    @Test
    fun `short line yields line short key`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, false, 15, 20, 1000L))
        assertEquals(BlankKind.LineShort, h.state.kind)
        assertEquals("ruby.blank.line_short", h.state.messageKey)
        assertEquals(RubyBlankMark.LINE_SHORT, h.lastMark)
    }

    @Test
    fun `filled input lands ready none`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, false, 30, 20, 1000L))
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(RubyblankStage.Ready, h.stage)
        assertEquals("", h.state.messageKey)
    }

    @Test
    fun `negative line height fails`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, false, -1, 20, 1000L))
        assertEquals(RubyblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative min line height fails`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, false, 30, -5, 1000L))
        assertEquals(RubyblankStage.Failed, h.stage)
        assertEquals(RubyBlankMark.FAILED, h.lastMark)
    }

    @Test
    fun `text empty suggestion concrete`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(true, false, 30, 20, 1000L))
        assertTrue(h.state.suggestion.startsWith("正文为空"))
    }

    @Test
    fun `ruby empty suggestion concrete`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, true, 30, 20, 1000L))
        assertTrue(h.state.suggestion.startsWith("注音为空"))
    }

    @Test
    fun `line short suggestion concrete`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, false, 15, 20, 1000L))
        assertTrue(h.state.suggestion.startsWith("行高不足"))
    }

    @Test
    fun `reset returns to ready none`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, true, 15, 20, 1000L))
        h.dispatch(RubyblankEvent.Reset)
        assertEquals(RubyblankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `blank batch stat increments and snapshot baseline zeros`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, true, 30, 20, 1000L))
        assertEquals(1, h.stats.blankBatches)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertTrue(RubyblankStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `text empty wins even when line also short`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(true, false, 10, 20, 1000L))
        assertEquals(BlankKind.TextEmpty, h.state.kind)
        assertEquals("ruby.blank.text_empty", h.state.messageKey)
        assertEquals(RubyblankStage.Empty, h.stage)
    }

    @Test
    fun `equal line height and minimum is not short`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, false, 20, 20, 1000L))
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(RubyblankStage.Ready, h.stage)
    }

    @Test
    fun `failed host rejects following dispatch`() {
        val h = RubyblankHost()
        h.dispatch(RubyblankEvent.Assess(false, false, -1, 20, 1000L))
        h.dispatch(RubyblankEvent.Assess(false, false, 30, 20, 2000L))
        assertEquals(RubyblankStage.Failed, h.stage)
        assertEquals(RubyBlankMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }
}
