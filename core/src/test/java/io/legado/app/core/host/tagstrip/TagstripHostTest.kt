package io.legado.app.core.host.tagstrip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸条排版单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TagstripHostTest {

    @Test
    fun `fresh host starts empty with zero snapshot`() {
        val h = TagstripHost()
        assertEquals(StripStage.Empty, h.stage)
        assertEquals(0, h.state.stripLength)
        assertEquals(0, h.state.charHeight)
        assertEquals(0, h.state.capacityChars)
        assertEquals(0, h.state.sparePx)
        assertFalse(h.state.needsWrap)
    }

    @Test
    fun `long strip stays ready with full capacity`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(100, 20, 1000L))
        assertEquals(StripStage.Ready, h.stage)
        assertEquals(5, h.state.capacityChars)
        assertEquals(0, h.state.sparePx)
        assertFalse(h.state.needsWrap)
    }

    @Test
    fun `capacity divides length by height`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(90, 20, 1000L))
        assertEquals(4, h.state.capacityChars)
    }

    @Test
    fun `spare pixels are the division remainder`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(95, 20, 1000L))
        assertEquals(4, h.state.capacityChars)
        assertEquals(15, h.state.sparePx)
    }

    @Test
    fun `short line wraps and degrades`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(60, 20, 1000L))
        assertEquals(3, h.state.capacityChars)
        assertTrue(h.state.needsWrap)
        assertEquals(StripStage.Degraded, h.stage)
        assertEquals(StripMark.WRAP, h.lastMark)
        assertEquals(1, h.stats.wrapCount)
    }

    @Test
    fun `boundary capacity four stays ready`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(80, 20, 1000L))
        assertEquals(4, h.state.capacityChars)
        assertFalse(h.state.needsWrap)
        assertEquals(StripStage.Ready, h.stage)
    }

    @Test
    fun `boundary capacity three wraps`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(40, 20, 1000L))
        assertEquals(2, h.state.capacityChars)
        assertTrue(h.state.needsWrap)
        assertEquals(StripStage.Degraded, h.stage)
    }

    @Test
    fun `one glyph strip wraps with zero spare`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(20, 20, 1000L))
        assertEquals(1, h.state.capacityChars)
        assertEquals(0, h.state.sparePx)
        assertTrue(h.state.needsWrap)
    }

    @Test
    fun `zero length lands empty`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(0, 20, 1000L))
        assertEquals(StripStage.Empty, h.stage)
        assertEquals(0, h.state.capacityChars)
        assertEquals(0, h.state.sparePx)
    }

    @Test
    fun `zero height enters failed`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(100, 0, 1000L))
        assertEquals(StripStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(StripMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative height enters failed`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(100, -5, 1000L))
        assertEquals(StripStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative length enters failed`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(-10, 20, 1000L))
        assertEquals(StripStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(100, 20, 1000L))
        h.dispatch(StripEvent.SetStrip(100, 20, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(StripMark.IDEMPOTENT, h.lastMark)
        assertEquals(5, h.state.capacityChars)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(100, 20, 1000L))
        h.dispatch(StripEvent.Reset)
        assertEquals(StripStage.Empty, h.stage)
        assertEquals(0, h.state.stripLength)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(StripMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(100, 0, 1000L))
        h.dispatch(StripEvent.SetStrip(100, 20, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(StripMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = TagstripHost()
        h.dispatch(StripEvent.SetStrip(60, 20, 1000L))
        h.dispatch(StripEvent.SetStrip(60, 20, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["wrapCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = TagstripStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
