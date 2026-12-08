package io.legado.app.core.host.overlaystack

import io.legado.app.core.host.overlaystack.Overlay
import io.legado.app.core.host.overlaystack.OverlayKind
import io.legado.app.core.host.overlaystack.StackEvent
import io.legado.app.core.host.overlaystack.StackMark
import io.legado.app.core.host.overlaystack.StackStage
import io.legado.app.core.host.overlaystack.OverlayStackHost
import io.legado.app.core.host.overlaystack.OverlayStackStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 浮层栈状态机单测：逐条对照派单 §3 判据，断言均为具体值——改坏行为即变红。
 */
class OverlayStackHostTest {

    private fun push(
        host: OverlayStackHost,
        id: String,
        kind: OverlayKind = OverlayKind.SHEET,
        dismissible: Boolean = true,
        scrim: Boolean = false,
    ) {
        host.dispatch(StackEvent.Push(Overlay(id, kind, dismissible, scrim)))
    }

    @Test
    fun `push sheet lands on top`() {
        val h = OverlayStackHost()
        push(h, "a")
        assertEquals("a", h.state.stack.last().id)
        assertEquals(StackStage.Ready, h.stage)
    }

    @Test
    fun `same id re push reorders to top without adding`() {
        val h = OverlayStackHost()
        push(h, "a")
        push(h, "b")
        push(h, "a")
        assertEquals(2, h.state.stack.size)
        assertEquals("a", h.state.stack.last().id)
        assertEquals("b", h.state.stack.first().id)
        assertEquals(1, h.stats.reorderedCount)
        assertEquals(StackMark.REORDERED, h.lastMark)
    }

    @Test
    fun `toast bypasses stack and pop has no effect`() {
        val h = OverlayStackHost()
        push(h, "toast-1", OverlayKind.TOAST)
        assertEquals(1, h.stats.bypassedCount)
        assertEquals(StackMark.BYPASSED, h.lastMark)
        assertTrue(h.state.stack.isEmpty())
        h.dispatch(StackEvent.Pop)
        assertTrue(h.state.stack.isEmpty())
    }

    @Test
    fun `stack cap five rejects sixth push`() {
        val h = OverlayStackHost()
        repeat(5) { push(h, "s$it") }
        push(h, "s5")
        assertEquals(5, h.state.stack.size)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(StackMark.REJECTED, h.lastMark)
    }

    @Test
    fun `back pressed closes dismissible top`() {
        val h = OverlayStackHost()
        push(h, "a")
        push(h, "b")
        h.dispatch(StackEvent.BackPressed)
        assertTrue(h.lastConsumed)
        assertEquals(1, h.state.stack.size)
        assertEquals("a", h.state.stack.last().id)
        assertEquals(StackMark.CONSUMED, h.lastMark)
    }

    @Test
    fun `back pressed on non dismissible top keeps stack`() {
        val h = OverlayStackHost()
        push(h, "a")
        push(h, "b", dismissible = false)
        h.dispatch(StackEvent.BackPressed)
        assertFalse(h.lastConsumed)
        assertEquals(2, h.state.stack.size)
        assertEquals(1, h.stats.blockedCount)
        assertEquals(StackMark.BLOCKED, h.lastMark)
    }

    @Test
    fun `scrim tap matching scrim dismissible top closes`() {
        val h = OverlayStackHost()
        push(h, "a", scrim = true)
        push(h, "b", scrim = true)
        h.dispatch(StackEvent.ScrimTap("b"))
        assertTrue(h.lastConsumed)
        assertEquals("a", h.state.stack.last().id)
    }

    @Test
    fun `scrim tap non top id penetrates`() {
        val h = OverlayStackHost()
        push(h, "a", scrim = true)
        push(h, "b", scrim = true)
        h.dispatch(StackEvent.ScrimTap("a"))
        assertFalse(h.lastConsumed)
        assertEquals(2, h.state.stack.size)
        assertEquals(StackMark.BLOCKED, h.lastMark)
    }

    @Test
    fun `scrim tap on top without scrim penetrates`() {
        val h = OverlayStackHost()
        push(h, "a", scrim = false)
        h.dispatch(StackEvent.ScrimTap("a"))
        assertFalse(h.lastConsumed)
        assertEquals(1, h.state.stack.size)
    }

    @Test
    fun `pop to closes layers above target`() {
        val h = OverlayStackHost()
        push(h, "a")
        push(h, "b")
        push(h, "c")
        h.dispatch(StackEvent.PopTo("a"))
        assertTrue(h.lastConsumed)
        assertEquals(1, h.state.stack.size)
        assertEquals("a", h.state.stack.last().id)
    }

    @Test
    fun `pop to stops at non dismissible layer`() {
        val h = OverlayStackHost()
        push(h, "a")
        push(h, "b", dismissible = false)
        push(h, "c")
        h.dispatch(StackEvent.PopTo("a"))
        assertFalse(h.lastConsumed)
        assertEquals(2, h.state.stack.size)
        assertEquals("b", h.state.stack.last().id)
        assertEquals(1, h.stats.blockedCount)
        assertEquals(StackMark.BLOCKED, h.lastMark)
    }

    @Test
    fun `pop to missing id keeps stack`() {
        val h = OverlayStackHost()
        push(h, "a")
        h.dispatch(StackEvent.PopTo("ghost"))
        assertFalse(h.lastConsumed)
        assertEquals(1, h.state.stack.size)
        assertEquals(StackMark.INVALID, h.lastMark)
    }

    @Test
    fun `stages empty ready degraded failed`() {
        val empty = OverlayStackHost()
        assertEquals(StackStage.Empty, empty.stage)

        val ready = OverlayStackHost()
        push(ready, "a")
        assertEquals(StackStage.Ready, ready.stage)

        val degraded = OverlayStackHost()
        push(degraded, "a", dismissible = false)
        assertEquals(StackStage.Degraded, degraded.stage)

        val failed = OverlayStackHost()
        failed.dispatch(StackEvent.DataMissing("浮层配置丢失"))
        assertEquals(StackStage.Failed, failed.stage)
        assertEquals("浮层配置丢失", failed.reason)
    }

    @Test
    fun `dismiss all clears stack`() {
        val h = OverlayStackHost()
        push(h, "a")
        push(h, "b")
        h.dispatch(StackEvent.DismissAll)
        assertTrue(h.state.stack.isEmpty())
        assertEquals(StackStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = OverlayStackHost()
        push(h, "a")
        push(h, "a")
        push(h, "t", OverlayKind.TOAST)
        h.dispatch(StackEvent.BackPressed)
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["reorderedCount"])
        assertEquals(1, snap["bypassedCount"])
        val empty = OverlayStackStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `empty stack actions stay invalid and untouched`() {
        val h = OverlayStackHost()
        h.dispatch(StackEvent.Pop)
        assertEquals(StackMark.INVALID, h.lastMark)
        assertFalse(h.lastConsumed)

        h.dispatch(StackEvent.BackPressed)
        assertEquals(StackMark.INVALID, h.lastMark)
        assertFalse(h.lastConsumed)

        h.dispatch(StackEvent.ScrimTap("ghost"))
        assertEquals(StackMark.INVALID, h.lastMark)
        assertFalse(h.lastConsumed)
        assertTrue(h.state.stack.isEmpty())
    }

    @Test
    fun `failed host rejects later push and ready reason stays null`() {
        val failed = OverlayStackHost()
        failed.dispatch(StackEvent.DataMissing("浮层配置丢失"))
        push(failed, "late")
        assertEquals(StackMark.INVALID, failed.lastMark)
        assertTrue(failed.state.stack.isEmpty())

        val ready = OverlayStackHost()
        push(ready, "a")
        assertEquals(null, ready.reason)
    }
}
