package io.legado.app.core.host.menupick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菜单取舍单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MenupickHostTest {

    private fun host() = MenupickHost()

    @Test
    fun `ready with all flags keeps fixed order`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, true, true, 12)))
        assertEquals(PickStage.Ready, h.stage)
        assertEquals(
            listOf(PickItem.Copy, PickItem.Lookup, PickItem.Note, PickItem.Translate, PickItem.Share, PickItem.More),
            h.state.items,
        )
        assertEquals(5, h.state.actionable)
    }

    @Test
    fun `without dictionary lookup item is dropped`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, false, true, 8)))
        assertEquals(
            listOf(PickItem.Copy, PickItem.Note, PickItem.Translate, PickItem.Share, PickItem.More),
            h.state.items,
        )
        assertFalse(h.state.items.contains(PickItem.Lookup))
    }

    @Test
    fun `without note note item is dropped`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, true, false, 8)))
        assertFalse(h.state.items.contains(PickItem.Note))
        assertTrue(h.state.items.contains(PickItem.Lookup))
    }

    @Test
    fun `no selection settles empty`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(false, true, true, 8)))
        assertEquals(PickStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
        assertEquals(0, h.state.actionable)
    }

    @Test
    fun `selection flagged but zero length degrades inconsistent`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, true, true, 0)))
        assertEquals(PickStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.items.isEmpty())
    }

    @Test
    fun `negative selection length clamps to zero and degrades`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, true, true, -3)))
        assertEquals(PickStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.input.selectionLength)
    }

    @Test
    fun `dictionary and note flags are ignored without selection`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(false, true, true, 5)))
        assertTrue(h.state.items.isEmpty())
        assertEquals(PickStage.Empty, h.stage)
    }

    @Test
    fun `context missing settles failed with reason`() {
        val h = host()
        h.dispatch(PickEvent.ContextMissing("selection context offline"))
        assertEquals(PickStage.Failed, h.stage)
        assertEquals("selection context offline", h.reason)
        assertEquals(PickMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears picked items back to empty`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, true, true, 12)))
        h.dispatch(PickEvent.Reset)
        assertEquals(PickStage.Empty, h.stage)
        assertTrue(h.state.items.isEmpty())
    }

    @Test
    fun `reset while empty counts rejected`() {
        val h = host()
        h.dispatch(PickEvent.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PickMark.INVALID, h.lastMark)
    }

    @Test
    fun `more item absent when nothing actionable`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(false, false, false, 0)))
        assertFalse(h.state.items.contains(PickItem.More))
    }

    @Test
    fun `translate and share follow selection without dict or note`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, false, false, 4)))
        assertEquals(
            listOf(PickItem.Copy, PickItem.Translate, PickItem.Share, PickItem.More),
            h.state.items,
        )
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, true, true, 12)))
        val snap = MenupickStats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("degradedCount"))
        assertTrue(snap.containsKey("cycleCount"))
    }

    @Test
    fun `degraded inconsistent still publishes normalized empty state`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, false, false, -1)))
        assertEquals(PickStage.Degraded, h.stage)
        assertEquals(0, h.state.input.selectionLength)
        assertTrue(h.state.input.hasDictionary.not())
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, true, true, 12)))
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable six keys`() {
        val snap = host().stats.snapshot()
        assertEquals(6, snap.size)
        assertTrue(snap.containsKey("rejectedCount"))
        assertTrue(snap.containsKey("invalidCount"))
    }

    @Test
    fun `empty baseline snapshot all zero`() {
        assertTrue(MenupickStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `actionable count excludes more without dict or note`() {
        val h = host()
        h.dispatch(PickEvent.ContextReady(PickInput(true, false, false, 4)))
        assertEquals(3, h.state.actionable)
    }
}
