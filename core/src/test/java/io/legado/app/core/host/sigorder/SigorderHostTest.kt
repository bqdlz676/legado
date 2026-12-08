package io.legado.app.core.host.sigorder

import io.legado.app.core.host.sigorder.OrderEntry
import io.legado.app.core.host.sigorder.SigOrderEvent
import io.legado.app.core.host.sigorder.SigOrderMark
import io.legado.app.core.host.sigorder.SigOrderStage
import io.legado.app.core.host.sigorder.SigorderHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帖序校核状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SigorderHostTest {

    private fun entries(vararg pairs: Pair<Int, Int>): List<OrderEntry> =
        pairs.map { OrderEntry(sigNo = it.first, mark = it.second) }

    private fun arrange(vararg pairs: Pair<Int, Int>, nowMs: Long = 0L) =
        SigOrderEvent.Arrange(entries = entries(*pairs), nowMs = nowMs)

    @Test
    fun `strictly increasing ordered`() {
        val h = SigorderHost()
        h.dispatch(arrange(1 to 1, 2 to 2, 3 to 3))
        assertTrue(h.state.ordered)
        assertEquals(-1, h.state.firstDisorder)
        assertEquals(0, h.state.swapCount)
        assertEquals(0, h.state.disorderPairs)
        assertEquals(SigOrderStage.Ready, h.stage)
    }

    @Test
    fun `equal adjacent is disorder`() {
        val h = SigorderHost()
        h.dispatch(arrange(2 to 1, 2 to 2))
        assertFalse(h.state.ordered)
        assertEquals(0, h.state.firstDisorder)
        assertEquals(1, h.state.disorderPairs)
        assertEquals(SigOrderMark.DISORDER, h.lastMark)
    }

    @Test
    fun `descending three counts three swaps`() {
        val h = SigorderHost()
        h.dispatch(arrange(3 to 1, 2 to 2, 1 to 3))
        assertEquals(3, h.state.swapCount)
        assertEquals(0, h.state.firstDisorder)
        assertEquals(2, h.state.disorderPairs)
        assertEquals(SigOrderStage.Degraded, h.stage)
    }

    @Test
    fun `first mismatch index in mixed`() {
        val h = SigorderHost()
        h.dispatch(arrange(1 to 1, 3 to 2, 2 to 3, 4 to 4))
        assertEquals(1, h.state.firstDisorder)
        assertEquals(1, h.state.swapCount)
        assertEquals(1, h.state.disorderPairs)
    }

    @Test
    fun `empty list falls empty`() {
        val h = SigorderHost()
        h.dispatch(arrange())
        assertEquals(SigOrderStage.Empty, h.stage)
        assertEquals(SigOrderMark.EMPTY, h.lastMark)
        assertEquals(-1, h.state.firstDisorder)
        assertEquals(0, h.state.swapCount)
    }

    @Test
    fun `negative sig fails`() {
        val h = SigorderHost()
        h.dispatch(arrange(-1 to 1))
        assertEquals(SigOrderStage.Failed, h.stage)
        assertEquals(SigOrderMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative mark fails`() {
        val h = SigorderHost()
        h.dispatch(arrange(1 to -1))
        assertEquals(SigOrderStage.Failed, h.stage)
        assertEquals(SigOrderMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `single entry ordered`() {
        val h = SigorderHost()
        h.dispatch(arrange(5 to 5))
        assertTrue(h.state.ordered)
        assertEquals(0, h.state.swapCount)
        assertEquals(-1, h.state.firstDisorder)
    }

    @Test
    fun `reverse four counts six swaps`() {
        val h = SigorderHost()
        h.dispatch(arrange(4 to 1, 3 to 2, 2 to 3, 1 to 4))
        assertEquals(6, h.state.swapCount)
        assertEquals(3, h.state.disorderPairs)
    }

    @Test
    fun `disorder pairs counts adjacent only`() {
        val h = SigorderHost()
        h.dispatch(arrange(1 to 1, 3 to 2, 2 to 3, 4 to 4, 0 to 5))
        assertEquals(2, h.state.disorderPairs)
        assertEquals(1, h.state.firstDisorder)
    }

    @Test
    fun `stats accumulate disorder and entries`() {
        val h = SigorderHost()
        h.dispatch(arrange(3 to 1, 2 to 2, 1 to 3))
        h.dispatch(arrange(1 to 1, 2 to 2, 3 to 3, 4 to 4))
        assertEquals(1, h.stats.disorderCount)
        assertEquals(7, h.stats.entryTotal)
        assertEquals(3, h.stats.swapTotal)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reset clears result`() {
        val h = SigorderHost()
        h.dispatch(arrange(3 to 1, 2 to 2))
        h.dispatch(SigOrderEvent.Reset)
        assertTrue(h.state.entries.isEmpty())
        assertTrue(h.state.ordered)
        assertEquals(-1, h.state.firstDisorder)
        assertEquals(SigOrderStage.Empty, h.stage)
    }

    @Test
    fun `entries preserved in result`() {
        val h = SigorderHost()
        h.dispatch(arrange(7 to 2, 5 to 4))
        assertEquals(listOf(7, 5), h.state.entries.map { it.sigNo })
        assertEquals(listOf(2, 4), h.state.entries.map { it.mark })
    }

    @Test
    fun `snapshot keys match`() {
        val h = SigorderHost()
        h.dispatch(arrange(1 to 1, 2 to 2))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["eventTotal"])
        assertEquals(2, snap["entryTotal"])
    }

    @Test
    fun `equal sequence disorder pairs without swaps`() {
        val h = SigorderHost()
        h.dispatch(arrange(2 to 1, 2 to 2, 2 to 3))
        assertFalse(h.state.ordered)
        assertEquals(2, h.state.disorderPairs)
        assertEquals(0, h.state.swapCount)
    }

    @Test
    fun `ready batch hint empty`() {
        val h = SigorderHost()
        h.dispatch(arrange(1 to 1, 2 to 2))
        assertEquals("", h.lastHint)
        assertEquals(SigOrderMark.READY, h.lastMark)
    }
}
