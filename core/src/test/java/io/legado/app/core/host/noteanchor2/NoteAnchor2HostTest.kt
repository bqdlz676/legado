package io.legado.app.core.host.noteanchor2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锚点区间校验单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class NoteAnchor2HostTest {

    private fun newHost(): NoteAnchor2Host = NoteAnchor2Host()

    private fun validate(
        h: NoteAnchor2Host,
        start: Int,
        end: Int,
        length: Int,
        nowMs: Long = 1000L,
    ) {
        h.dispatch(Anchor2Event.Validate(start = start, end = end, length = length, nowMs = nowMs))
    }

    private fun span(h: NoteAnchor2Host): Anchor2Span = when (val s = h.state) {
        is Anchor2State.Ready -> s.span
        is Anchor2State.Degraded -> s.span
        is Anchor2State.Empty -> Anchor2Span(0, 0)
        is Anchor2State.Failed -> Anchor2Span(0, 0)
    }

    @Test
    fun `normal span yields Ready`() {
        val h = newHost()
        validate(h, 2, 8, 10)
        assertEquals(Anchor2Stage.Ready, h.stage)
        assertEquals(Anchor2Span(2, 8), span(h))
    }

    @Test
    fun `reversed start and end swapped`() {
        val h = newHost()
        validate(h, 8, 2, 10)
        assertEquals(Anchor2Span(2, 8), span(h))
        val degraded = h.state as Anchor2State.Degraded
        assertTrue(degraded.corrected)
        assertFalse(degraded.clamped)
    }

    @Test
    fun `negative offset clamped to zero`() {
        val h = newHost()
        validate(h, -3, 5, 10)
        assertEquals(Anchor2Span(0, 5), span(h))
        val degraded = h.state as Anchor2State.Degraded
        assertTrue(degraded.clamped)
    }

    @Test
    fun `offset above length clamped to length`() {
        val h = newHost()
        validate(h, 3, 12, 10)
        assertEquals(Anchor2Span(3, 10), span(h))
    }

    @Test
    fun `both sides out of range clamped`() {
        val h = newHost()
        validate(h, -4, 20, 10)
        assertEquals(Anchor2Span(0, 10), span(h))
        val degraded = h.state as Anchor2State.Degraded
        assertTrue(degraded.clamped)
    }

    @Test
    fun `equal offsets yield Empty`() {
        val h = newHost()
        validate(h, 5, 5, 10)
        assertEquals(Anchor2Stage.Empty, h.stage)
        assertEquals(NoteAnchor2Host.REASON_EMPTY_SPAN, h.reason)
    }

    @Test
    fun `zero length with zero offsets yields Empty`() {
        val h = newHost()
        validate(h, 0, 0, 0)
        assertEquals(Anchor2Stage.Empty, h.stage)
    }

    @Test
    fun `negative length yields Failed`() {
        val h = newHost()
        validate(h, 1, 2, -3)
        assertEquals(Anchor2Stage.Failed, h.stage)
        assertEquals(NoteAnchor2Host.REASON_INVALID_LENGTH, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `corrected counted in stats`() {
        val h = newHost()
        validate(h, 7, 1, 10)
        assertEquals(1, h.stats.correctedCount)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `clamped counted in stats`() {
        val h = newHost()
        validate(h, -2, 4, 10)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(0, h.stats.correctedCount)
    }

    @Test
    fun `now ms recorded from event`() {
        val h = newHost()
        validate(h, 1, 3, 10, nowMs = 9876543210L)
        assertEquals(9876543210L, h.lastNowMs)
    }

    @Test
    fun `reset yields Empty`() {
        val h = newHost()
        validate(h, 1, 3, 10)
        h.dispatch(Anchor2Event.Reset)
        assertEquals(Anchor2Stage.Empty, h.stage)
        assertEquals(NoteAnchor2Host.REASON_RESET, h.reason)
    }

    @Test
    fun `data missing yields Failed with reason`() {
        val h = newHost()
        h.dispatch(Anchor2Event.DataMissing("锚点源断了"))
        assertEquals(Anchor2Stage.Failed, h.stage)
        assertEquals("锚点源断了", h.reason)
    }

    @Test
    fun `swapped within range stays Degraded not Ready`() {
        val h = newHost()
        validate(h, 6, 2, 10)
        assertEquals(Anchor2Stage.Degraded, h.stage)
        assertEquals(Anchor2Mark.DEGRADED, h.lastMark)
    }

    @Test
    fun `clamped within range stays Degraded`() {
        val h = newHost()
        validate(h, 0, 11, 10)
        assertEquals(Anchor2Stage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot baseline all zero`() {
        val snap = NoteAnchor2Stats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
        val h = newHost()
        validate(h, 2, 4, 10)
        assertEquals(1, h.stats.snapshot()["eventTotal"])
    }

    @Test
    fun `snapshot six keys and reset keeps ledger`() {
        val h = newHost()
        validate(h, 7, 1, 10)
        assertEquals(6, h.stats.snapshot().size)
        h.dispatch(Anchor2Event.Reset)
        assertEquals(1, h.stats.correctedCount)
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(0, h.stats.missingChapterCount)
    }
}
