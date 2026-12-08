package io.legado.app.core.host.gestureblank

import io.legado.app.core.host.gestureblank.Blank2Event
import io.legado.app.core.host.gestureblank.Blank2Kind
import io.legado.app.core.host.gestureblank.Blank2Mark
import io.legado.app.core.host.gestureblank.Blank2Stage
import io.legado.app.core.host.gestureblank.GestureblankHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势空态判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GestureblankHostTest {

    private fun host() = GestureblankHost()

    @Test
    fun `initial state is none and empty`() {
        val h = host()
        assertEquals(Blank2Kind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals(Blank2Stage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `missing start coordinate reports coord missing`() {
        val h = host()
        h.handle(Blank2Event.Inspect(false, true, 100, 200, 10))
        assertEquals(Blank2Kind.COORD_MISSING, h.state.kind)
        assertEquals("gesture.blank.coord_missing", h.state.copyKey)
        assertTrue(h.state.suggestion.isNotEmpty())
        assertEquals(Blank2Stage.Empty, h.stage)
        assertEquals(Blank2Mark.MISSING_COORD, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `missing end coordinate reports coord missing`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, false, 100, 200, 10))
        assertEquals(Blank2Kind.COORD_MISSING, h.state.kind)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero canvas width reports canvas zero`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 0, 200, 10))
        assertEquals(Blank2Kind.CANVAS_ZERO, h.state.kind)
        assertEquals("gesture.blank.canvas_zero", h.state.copyKey)
        assertTrue(h.state.suggestion.isNotEmpty())
        assertEquals(Blank2Stage.Empty, h.stage)
        assertEquals(Blank2Mark.ZERO_CANVAS, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative canvas height reports canvas zero`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 100, -1, 10))
        assertEquals(Blank2Kind.CANVAS_ZERO, h.state.kind)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative threshold reports threshold illegal and failed`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 100, 200, -1))
        assertEquals(Blank2Kind.THRESHOLD_ILLEGAL, h.state.kind)
        assertEquals("gesture.blank.threshold_illegal", h.state.copyKey)
        assertTrue(h.state.suggestion.isNotEmpty())
        assertEquals(Blank2Stage.Failed, h.stage)
        assertEquals(Blank2Mark.BAD_THRESHOLD, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `ready context resolves none with empty copy`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 100, 200, 10))
        assertEquals(Blank2Kind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(Blank2Stage.Ready, h.stage)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `zero threshold is legal and ready`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 100, 200, 0))
        assertEquals(Blank2Stage.Ready, h.stage)
        assertEquals(Blank2Kind.NONE, h.state.kind)
    }

    @Test
    fun `coord missing takes priority over canvas zero and bad threshold`() {
        val h = host()
        h.handle(Blank2Event.Inspect(false, false, 0, 0, -1))
        assertEquals(Blank2Kind.COORD_MISSING, h.state.kind)
        assertEquals(Blank2Stage.Empty, h.stage)
    }

    @Test
    fun `canvas zero takes priority over bad threshold`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 0, 0, -1))
        assertEquals(Blank2Kind.CANVAS_ZERO, h.state.kind)
        assertEquals(Blank2Stage.Empty, h.stage)
    }

    @Test
    fun `reset clears snapshot but keeps totals`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 100, 200, 10))
        h.handle(Blank2Event.Reset)
        assertEquals(Blank2Stage.Empty, h.stage)
        assertEquals(Blank2Kind.NONE, h.state.kind)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `stats snapshot carries seven stable keys`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 100, 200, 10))
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertFalse(snap.containsKey("unknownKey"))
    }

    @Test
    fun `综合批次四类处置分项计数复位后保留`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 100, 200, 10))
        h.handle(Blank2Event.Inspect(false, true, 100, 200, 10))
        h.handle(Blank2Event.Inspect(true, true, 0, 200, 10))
        h.handle(Blank2Event.Inspect(true, true, 100, 200, -5))
        val s = h.stats
        assertEquals(4, s.eventTotal)
        assertEquals(1, s.finishedCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
        h.handle(Blank2Event.Reset)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(Blank2Stage.Empty, h.stage)
    }

    @Test
    fun `一格画布与零阈值齐备仍判通过`() {
        val h = host()
        h.handle(Blank2Event.Inspect(true, true, 1, 1, 0))
        assertEquals(Blank2Stage.Ready, h.stage)
        assertEquals(Blank2Kind.NONE, h.state.kind)
        assertEquals("", h.reason)
    }
}
