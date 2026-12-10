package io.legado.app.core.host.bookclasp

import io.legado.app.core.host.bookclasp.BookclaspEvent
import io.legado.app.core.host.bookclasp.BookclaspHost
import io.legado.app.core.host.bookclasp.BookclaspMark
import io.legado.app.core.host.bookclasp.BookclaspStage
import io.legado.app.core.host.bookclasp.BookclaspStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书扣状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookclaspHostTest {

    @Test
    fun `fresh host starts empty at base angle and smooth`() {
        val h = BookclaspHost()
        assertEquals(BookclaspStage.Empty, h.stage)
        assertEquals(30f, h.state.angleDeg, 1e-6f)
        assertTrue(h.state.smooth)
    }

    @Test
    fun `set tongue lands ready with configured length`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(10f))
        assertEquals(BookclaspStage.Ready, h.stage)
        assertEquals(10f, h.state.spec.tongueMm, 1e-6f)
    }

    @Test
    fun `set tension computes angle and keeps smooth`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(10f))
        h.dispatch(BookclaspEvent.SetTension(0.5f))
        assertEquals(90f, h.state.angleDeg, 1e-6f)
        assertTrue(h.state.smooth)
    }

    @Test
    fun `tongue below four clamps to four and counts clamped`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(1f))
        assertEquals(4f, h.state.spec.tongueMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BookclaspStage.Degraded, h.stage)
        assertEquals(BookclaspMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tongue above forty clamps to forty`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(80f))
        assertEquals(40f, h.state.spec.tongueMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tension below zero clamps to zero and above one clamps to one`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTension(-0.2f))
        assertEquals(0f, h.state.spec.tension, 1e-6f)
        h.dispatch(BookclaspEvent.SetTension(1.4f))
        assertEquals(1f, h.state.spec.tension, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high tension makes clasp stiff and counts stiff`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(10f))
        h.dispatch(BookclaspEvent.SetTension(0.9f))
        assertFalse(h.state.smooth)
        assertEquals(1, h.stats.stiffCount)
        assertEquals(BookclaspStage.Degraded, h.stage)
        assertEquals(BookclaspMark.STIFF, h.lastMark)
    }

    @Test
    fun `tension at eighty five stays smooth`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(10f))
        h.dispatch(BookclaspEvent.SetTension(0.85f))
        assertTrue(h.state.smooth)
        assertEquals(0, h.stats.stiffCount)
    }

    @Test
    fun `angle spans base to full across tension range`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(10f))
        h.dispatch(BookclaspEvent.SetTension(0f))
        assertEquals(30f, h.state.angleDeg, 1e-6f)
        h.dispatch(BookclaspEvent.SetTension(1f))
        assertEquals(150f, h.state.angleDeg, 1e-6f)
    }

    @Test
    fun `clasp before tongue is rejected and stays empty`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.Clasp)
        assertEquals(BookclaspStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookclaspMark.REJECTED, h.lastMark)
    }

    @Test
    fun `clasp after tongue succeeds`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(10f))
        h.dispatch(BookclaspEvent.Clasp)
        assertEquals(BookclaspStage.Ready, h.stage)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `non finite tension fails the host`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTension(Float.NaN))
        assertEquals(BookclaspStage.Failed, h.stage)
        assertEquals(BookclaspMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(10f))
        h.dispatch(BookclaspEvent.SetTension(0.9f))
        h.dispatch(BookclaspEvent.Reset)
        assertEquals(BookclaspStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.tongueMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(1f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = BookclaspStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clean run success counters and clasp`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(10f))
        h.dispatch(BookclaspEvent.SetTension(0.5f))
        h.dispatch(BookclaspEvent.Clasp)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(3, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["stiffCount"])
        assertEquals(BookclaspStage.Ready, h.stage)
    }

    @Test
    fun `failed stage locks later events`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTension(Float.NaN))
        h.dispatch(BookclaspEvent.SetTongue(10f))
        h.dispatch(BookclaspEvent.Clasp)
        assertEquals(BookclaspStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset keeps stats and clears reason`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(1f))
        h.dispatch(BookclaspEvent.Reset)
        assertEquals(BookclaspStage.Empty, h.stage)
        assertTrue(h.reason == null)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non finite tongue fails host`() {
        val h = BookclaspHost()
        h.dispatch(BookclaspEvent.SetTongue(Float.POSITIVE_INFINITY))
        assertEquals(BookclaspStage.Failed, h.stage)
        assertEquals(BookclaspMark.INVALID, h.lastMark)
    }
}
