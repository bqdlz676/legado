package io.legado.app.core.host.earblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书耳空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EarblankHostTest {

    @Test
    fun `fresh host starts empty with no copy key`() {
        val h = EarblankHost()
        assertEquals(EarblankStage.Empty, h.stage)
        assertEquals(EarblankKind.None, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
    }

    @Test
    fun `valid triple lands ready with ready copy key`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(40, 16, 120, 1000L))
        assertEquals(EarblankStage.Ready, h.stage)
        assertEquals(EarblankKind.Ready, h.state.kind)
        assertEquals("ear.blank.ready", h.state.copyKey)
        assertEquals("", h.state.advice)
        assertEquals(1, h.stats.successCount)
        assertEquals(EarblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero ear width flags zero width blank`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(0, 16, 120, 1000L))
        assertEquals(EarblankStage.Degraded, h.stage)
        assertEquals(EarblankKind.ZeroWidth, h.state.kind)
        assertEquals("ear.blank.zero_width", h.state.copyKey)
        assertTrue(h.state.advice.isNotEmpty())
        assertEquals(1, h.stats.blankWidthCount)
        assertEquals(EarblankMark.BLANK_WIDTH, h.lastMark)
    }

    @Test
    fun `zero glyph height flags bad height blank`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(40, 0, 120, 1000L))
        assertEquals(EarblankKind.BadHeight, h.state.kind)
        assertEquals("ear.blank.bad_height", h.state.copyKey)
        assertTrue(h.state.advice.isNotEmpty())
        assertEquals(1, h.stats.blankHeightCount)
        assertEquals(EarblankMark.BLANK_HEIGHT, h.lastMark)
    }

    @Test
    fun `negative glyph height still flags bad height blank`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(40, -3, 120, 1000L))
        assertEquals(EarblankKind.BadHeight, h.state.kind)
        assertEquals("ear.blank.bad_height", h.state.copyKey)
        assertEquals(1, h.stats.blankHeightCount)
    }

    @Test
    fun `zero line width flags zero line blank`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(40, 16, 0, 1000L))
        assertEquals(EarblankKind.ZeroLine, h.state.kind)
        assertEquals("ear.blank.zero_line", h.state.copyKey)
        assertTrue(h.state.advice.isNotEmpty())
        assertEquals(1, h.stats.blankLineCount)
        assertEquals(EarblankMark.BLANK_LINE, h.lastMark)
    }

    @Test
    fun `zero width wins over bad height in priority`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(0, 0, 120, 1000L))
        assertEquals(EarblankKind.ZeroWidth, h.state.kind)
        assertEquals("ear.blank.zero_width", h.state.copyKey)
    }

    @Test
    fun `zero width wins over zero line in priority`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(0, 16, 0, 1000L))
        assertEquals(EarblankKind.ZeroWidth, h.state.kind)
        assertEquals("ear.blank.zero_width", h.state.copyKey)
    }

    @Test
    fun `bad height wins over zero line in priority`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(40, 0, 0, 1000L))
        assertEquals(EarblankKind.BadHeight, h.state.kind)
        assertEquals("ear.blank.bad_height", h.state.copyKey)
    }

    @Test
    fun `negative ear width enters failed`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(-1, 16, 120, 1000L))
        assertEquals(EarblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(EarblankMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative line width enters failed`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(40, 16, -8, 1000L))
        assertEquals(EarblankStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `later events after failed are rejected`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(-1, 16, 120, 1000L))
        h.dispatch(EarblankEvent.CheckBlank(40, 16, 120, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EarblankMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(40, 16, 120, 1000L))
        h.dispatch(EarblankEvent.CheckBlank(40, 16, 120, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(EarblankMark.IDEMPOTENT, h.lastMark)
        assertEquals("ear.blank.ready", h.state.copyKey)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(40, 16, 120, 1000L))
        h.dispatch(EarblankEvent.Reset)
        assertEquals(EarblankStage.Empty, h.stage)
        assertEquals(EarblankKind.None, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(EarblankMark.RESET, h.lastMark)
    }

    @Test
    fun `plain follow-up after blank returns ready`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(0, 16, 120, 1000L))
        assertEquals(EarblankStage.Degraded, h.stage)
        h.dispatch(EarblankEvent.CheckBlank(40, 16, 120, 1001L))
        assertEquals(EarblankStage.Ready, h.stage)
        assertEquals(EarblankKind.Ready, h.state.kind)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = EarblankHost()
        h.dispatch(EarblankEvent.CheckBlank(0, 16, 120, 1000L))
        h.dispatch(EarblankEvent.CheckBlank(40, 0, 120, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["blankWidthCount"])
        assertEquals(1, snap["blankHeightCount"])
        val emptySnap = EarblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
