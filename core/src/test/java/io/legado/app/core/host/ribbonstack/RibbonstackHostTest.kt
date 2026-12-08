package io.legado.app.core.host.ribbonstack

import io.legado.app.core.host.ribbonstack.RibbonstackEvent
import io.legado.app.core.host.ribbonstack.RibbonstackHost
import io.legado.app.core.host.ribbonstack.RibbonstackMark
import io.legado.app.core.host.ribbonstack.RibbonstackStage
import io.legado.app.core.host.ribbonstack.RibbonstackStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签叠放状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbonstackHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = RibbonstackHost()
        assertEquals(RibbonstackStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `first bookmark sits at layer zero with full visibility`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 120, nowMs = 1001L))
        assertEquals(RibbonstackStage.Ready, h.stage)
        val e = h.state.entries[0]
        assertEquals(0, e.layer)
        assertEquals(0, e.offsetX)
        assertEquals(1000, e.visiblePermille)
        assertEquals(120, e.sourcePos)
    }

    @Test
    fun `second bookmark offsets four and keeps eight hundred visibility`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 120, nowMs = 1001L))
        h.dispatch(RibbonstackEvent.Add(posY = 300, nowMs = 1002L))
        val second = h.state.entries[1]
        assertEquals(1, second.layer)
        assertEquals(4, second.offsetX)
        assertEquals(800, second.visiblePermille)
    }

    @Test
    fun `third bookmark offsets eight and keeps six hundred visibility`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 120, nowMs = 1001L))
        h.dispatch(RibbonstackEvent.Add(posY = 300, nowMs = 1002L))
        h.dispatch(RibbonstackEvent.Add(posY = 500, nowMs = 1003L))
        val third = h.state.entries[2]
        assertEquals(2, third.layer)
        assertEquals(8, third.offsetX)
        assertEquals(600, third.visiblePermille)
    }

    @Test
    fun `visibility floors at zero after five layers`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        repeat(6) { h.dispatch(RibbonstackEvent.Add(posY = it * 100, nowMs = 1001L + it)) }
        assertEquals(200, h.state.entries[4].visiblePermille)
        assertEquals(0, h.state.entries[5].visiblePermille)
        assertEquals(20, h.state.entries[5].offsetX)
    }

    @Test
    fun `position below zero clamps to top`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = -40, nowMs = 1001L))
        assertEquals(0, h.state.entries[0].sourcePos)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RibbonstackStage.Degraded, h.stage)
    }

    @Test
    fun `position above page height clamps to bottom`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 860, nowMs = 1001L))
        assertEquals(800, h.state.entries[0].sourcePos)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `remove existing entry recomputes layer of the remainder`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 100, nowMs = 1001L))
        h.dispatch(RibbonstackEvent.Add(posY = 200, nowMs = 1002L))
        h.dispatch(RibbonstackEvent.Remove(index = 0, nowMs = 1003L))
        assertEquals(1, h.state.entries.size)
        val e = h.state.entries[0]
        assertEquals(0, e.layer)
        assertEquals(0, e.offsetX)
        assertEquals(1000, e.visiblePermille)
        assertEquals(200, e.sourcePos)
        assertEquals(1, h.stats.removedCount)
    }

    @Test
    fun `remove out of range index is rejected`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 100, nowMs = 1001L))
        h.dispatch(RibbonstackEvent.Remove(index = 4, nowMs = 1002L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonstackMark.REJECTED, h.lastMark)
    }

    @Test
    fun `clear empties list and second clear is idempotent`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 100, nowMs = 1001L))
        h.dispatch(RibbonstackEvent.Clear(nowMs = 1002L))
        assertTrue(h.state.entries.isEmpty())
        h.dispatch(RibbonstackEvent.Clear(nowMs = 1003L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(RibbonstackMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `non positive page height enters failed and later events are rejected`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 0, nowMs = 1000L))
        assertEquals(RibbonstackStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(RibbonstackEvent.Add(posY = 100, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `add before bind is rejected`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Add(posY = 100, nowMs = 1000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonstackStage.Empty, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 100, nowMs = 1001L))
        h.dispatch(RibbonstackEvent.Reset)
        assertEquals(RibbonstackStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = -10, nowMs = 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2L, snap["eventTotal"])
        assertEquals(1L, snap["addedCount"])
        assertEquals(1L, snap["clampedCount"])
        assertEquals(1001L, snap["lastStamp"])
        val emptySnap = RibbonstackStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }

    @Test
    fun `pos zero sits on lower bound without clamp`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 0, nowMs = 1001L))
        assertEquals(0, h.state.entries[0].sourcePos)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(RibbonstackMark.PLAIN, h.lastMark)
        assertEquals(RibbonstackStage.Ready, h.stage)
    }

    @Test
    fun `pos page height sits on upper bound without clamp`() {
        val h = RibbonstackHost()
        h.dispatch(RibbonstackEvent.Bind(pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonstackEvent.Add(posY = 800, nowMs = 1001L))
        assertEquals(800, h.state.entries[0].sourcePos)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(RibbonstackMark.PLAIN, h.lastMark)
    }
}
