package io.legado.app.core.host.linegrid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** linegrid 行网格对齐纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class LinegridHostTest {

    @Test
    fun `three row tops follow line height`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(3, 20f, 16f, 0f, 0f, 1000L))
        assertEquals(0f, h.state.rows[0].top, 0.0001f)
        assertEquals(20f, h.state.rows[1].top, 0.0001f)
        assertEquals(40f, h.state.rows[2].top, 0.0001f)
        assertEquals(LinegridStage.Ready, h.stage)
    }

    @Test
    fun `baseline and bottom per row concrete`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 0f, 0f, 1000L))
        val row = h.state.rows[0]
        assertEquals(16f, row.baseline, 0.0001f)
        assertEquals(20f, row.bottom, 0.0001f)
    }

    @Test
    fun `first drop shifts every top`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(3, 20f, 16f, 8f, 0f, 1000L))
        assertEquals(8f, h.state.rows[0].top, 0.0001f)
        assertEquals(28f, h.state.rows[1].top, 0.0001f)
        assertEquals(48f, h.state.rows[2].top, 0.0001f)
    }

    @Test
    fun `content height includes tail whitespace`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 0f, 6f, 1000L))
        assertEquals(46f, h.state.contentHeight, 0.0001f)
    }

    @Test
    fun `content height formula with drop and tail`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 4f, 6f, 1000L))
        assertEquals(50f, h.state.contentHeight, 0.0001f)
    }

    @Test
    fun `drop over one line degrades`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 25f, 0f, 1000L))
        assertEquals(LinegridStage.Degraded, h.stage)
        assertEquals(LinegridMark.DROP_OVER, h.lastMark)
        assertEquals(1, h.stats.degradedBatches)
    }

    @Test
    fun `tail space over one line degrades`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 0f, 25f, 1000L))
        assertEquals(LinegridStage.Degraded, h.stage)
        assertEquals(LinegridMark.TAIL_OVER, h.lastMark)
    }

    @Test
    fun `zero line count lands empty`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(0, 20f, 16f, 0f, 0f, 1000L))
        assertEquals(LinegridStage.Empty, h.stage)
        assertEquals(0f, h.state.contentHeight, 0.0001f)
    }

    @Test
    fun `non positive line height fails`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 0f, 16f, 0f, 0f, 1000L))
        assertEquals(LinegridStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `non finite layout params fail and snapshot keeps finite height`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, Float.POSITIVE_INFINITY, 16f, 0f, 0f, 1000L))
        assertEquals(LinegridStage.Failed, h.stage)
        assertFalse(h.state.contentHeight.isNaN())
        h.dispatch(LinegridEvent.Reset)
        h.dispatch(LinegridEvent.Layout(2, 20f, Float.NaN, 0f, 0f, 1000L))
        assertEquals(LinegridStage.Failed, h.stage)
        assertFalse(h.state.contentHeight.isNaN())
        h.dispatch(LinegridEvent.Reset)
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, Float.NEGATIVE_INFINITY, 0f, 1000L))
        assertEquals(LinegridStage.Failed, h.stage)
    }

    @Test
    fun `baseline above line height fails`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 21f, 0f, 0f, 1000L))
        assertEquals(LinegridStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative line count fails`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(-1, 20f, 16f, 0f, 0f, 1000L))
        assertEquals(LinegridStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative first drop fails`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, -1f, 0f, 1000L))
        assertEquals(LinegridStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `row index preserved in order`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(3, 20f, 16f, 0f, 0f, 1000L))
        assertEquals(0, h.state.rows[0].index)
        assertEquals(1, h.state.rows[1].index)
        assertEquals(2, h.state.rows[2].index)
    }

    @Test
    fun `reset returns to empty`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 0f, 0f, 1000L))
        h.dispatch(LinegridEvent.Reset)
        assertEquals(LinegridStage.Empty, h.stage)
        assertTrue(h.state.rows.isEmpty())
        assertEquals(0f, h.state.contentHeight, 0.0001f)
    }

    @Test
    fun `stats snapshot baseline zeros`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 0f, 0f, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(2, snap["laidRows"])
        assertTrue(LinegridStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset keeps laid rows and success tally`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 0f, 0f, 1000L))
        h.dispatch(LinegridEvent.Reset)
        assertEquals(2, h.stats.laidRows)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 0f, 0f, 1000L))
        h.dispatch(LinegridEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `empty host snapshot all zero`() {
        val snap = LinegridHost().stats.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["laidRows"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `failed stage rejects later layout without recompute`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 0f, 16f, 0f, 0f, 1000L))
        h.dispatch(LinegridEvent.Layout(2, 20f, 16f, 0f, 0f, 1000L))
        assertEquals(LinegridMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `baseline equal to line height stays valid`() {
        val h = LinegridHost()
        h.dispatch(LinegridEvent.Layout(2, 20f, 20f, 0f, 0f, 1000L))
        assertEquals(LinegridStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable five keys`() {
        val snap = LinegridHost().stats.snapshot()
        assertEquals(5, snap.size)
        assertTrue(snap.containsKey("degradedBatches"))
        assertTrue(snap.containsKey("successCount"))
    }
}
