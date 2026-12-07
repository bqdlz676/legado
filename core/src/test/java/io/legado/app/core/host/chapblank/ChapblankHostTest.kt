package io.legado.app.core.host.chapblank

import io.legado.app.core.host.chapblank.BlankEvent
import io.legado.app.core.host.chapblank.BlankMark
import io.legado.app.core.host.chapblank.BlankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节过渡空态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChapblankHostTest {

    private fun host() = ChapblankHost()

    @Test
    fun `initial state empty with no entries`() {
        val h = host()
        assertTrue(h.frame.entries.isEmpty())
        assertFalse(h.frame.checked)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.OFF, h.lastMark)
    }

    @Test
    fun `bad duration registers duration blank with key and suggestion`() {
        val h = host()
        h.dispatch(BlankEvent.CheckDuration(durationMs = 0L))
        assertEquals(1, h.frame.entries.size)
        val entry = h.frame.entries.first()
        assertEquals("BAD_DURATION", entry.kind)
        assertEquals("chap.blank.duration.invalid", entry.textKey)
        assertEquals("durationMs > 0", entry.suggested)
        assertEquals(1, h.stats.durationBlankCount)
        assertEquals(1, h.stats.blankTotal)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.DURATION, h.lastMark)
    }

    @Test
    fun `valid duration clears blank and lands degraded`() {
        val h = host()
        h.dispatch(BlankEvent.CheckDuration(durationMs = 0L))
        h.dispatch(BlankEvent.CheckDuration(durationMs = 1000L))
        assertTrue(h.frame.entries.isEmpty())
        assertEquals(1, h.stats.clearedCount)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `zero width canvas registers canvas blank`() {
        val h = host()
        h.dispatch(BlankEvent.CheckCanvas(width = 0, height = 800))
        val entry = h.frame.entries.first()
        assertEquals("ZERO_CANVAS", entry.kind)
        assertEquals("chap.blank.canvas.zero", entry.textKey)
        assertEquals("width > 0 且 height > 0", entry.suggested)
        assertEquals(1, h.stats.canvasBlankCount)
    }

    @Test
    fun `zero height canvas registers canvas blank`() {
        val h = host()
        h.dispatch(BlankEvent.CheckCanvas(width = 1000, height = 0))
        assertEquals("chap.blank.canvas.zero", h.frame.entries.first().textKey)
        assertEquals(1, h.stats.canvasBlankCount)
    }

    @Test
    fun `valid canvas clears blank`() {
        val h = host()
        h.dispatch(BlankEvent.CheckCanvas(width = 0, height = 800))
        h.dispatch(BlankEvent.CheckCanvas(width = 1000, height = 800))
        assertTrue(h.frame.entries.isEmpty())
        assertEquals(1, h.stats.clearedCount)
    }

    @Test
    fun `negative progress registers range blank`() {
        val h = host()
        h.dispatch(BlankEvent.CheckProgress(progress = -1))
        val entry = h.frame.entries.first()
        assertEquals("OUT_OF_RANGE", entry.kind)
        assertEquals("chap.blank.progress.range", entry.textKey)
        assertEquals("progress 落在 0..1000", entry.suggested)
        assertEquals(1, h.stats.rangeBlankCount)
    }

    @Test
    fun `progress above thousand registers range blank`() {
        val h = host()
        h.dispatch(BlankEvent.CheckProgress(progress = 1001))
        assertEquals("chap.blank.progress.range", h.frame.entries.first().textKey)
        assertEquals(1, h.stats.rangeBlankCount)
    }

    @Test
    fun `valid progress clears blank`() {
        val h = host()
        h.dispatch(BlankEvent.CheckProgress(progress = -1))
        h.dispatch(BlankEvent.CheckProgress(progress = 500))
        assertTrue(h.frame.entries.isEmpty())
        assertEquals(1, h.stats.clearedCount)
    }

    @Test
    fun `two different blanks coexist as separate entries`() {
        val h = host()
        h.dispatch(BlankEvent.CheckDuration(durationMs = -5L))
        h.dispatch(BlankEvent.CheckCanvas(width = 0, height = 0))
        assertEquals(2, h.frame.entries.size)
        assertTrue(h.frame.entries.any { it.kind == "BAD_DURATION" })
        assertTrue(h.frame.entries.any { it.kind == "ZERO_CANVAS" })
    }

    @Test
    fun `all valid after blanks restores degraded with no entries`() {
        val h = host()
        h.dispatch(BlankEvent.CheckDuration(durationMs = 0L))
        h.dispatch(BlankEvent.CheckCanvas(width = 0, height = 0))
        h.dispatch(BlankEvent.CheckDuration(durationMs = 1000L))
        h.dispatch(BlankEvent.CheckCanvas(width = 1000, height = 800))
        h.dispatch(BlankEvent.CheckProgress(progress = 500))
        assertTrue(h.frame.entries.isEmpty())
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears entries and marks unchecked`() {
        val h = host()
        h.dispatch(BlankEvent.CheckDuration(durationMs = 0L))
        h.dispatch(BlankEvent.Reset)
        assertTrue(h.frame.entries.isEmpty())
        assertFalse(h.frame.checked)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `first valid check lands ready`() {
        val h = host()
        h.dispatch(BlankEvent.CheckDuration(durationMs = 1000L))
        assertTrue(h.frame.entries.isEmpty())
        assertTrue(h.frame.checked)
        assertEquals(BlankStage.Ready, h.stage)
    }
}
