package io.legado.app.core.host.scrollrod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 撑棒余量判定单测：逐条对照派单判据，断言均为具体值。
 * 文案键与建议为内置固定值，nowMs 由入参携带。
 */
class ScrollrodHostTest {

    @Test
    fun `fresh host starts empty with baseline placeholder`() {
        val h = ScrollrodHost()
        assertTrue(h.state is RodHostState.Empty)
        assertEquals(RodKind.Short, h.state.snap().kind)
        assertEquals("", h.state.snap().copyKey)
    }

    @Test
    fun `safe remainder gives ready and no replace`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 140, exposedEnd = 10, nowMs = 61L))
        val s = h.state.snap()
        assertTrue(h.state is RodHostState.Ready)
        assertEquals(20, s.remainder)
        assertFalse(s.needReplace)
        assertEquals(10, s.suggestedExposed)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `tight remainder below safe line gives degraded`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 130, exposedEnd = 10, nowMs = 62L))
        val s = h.state.snap()
        assertTrue(h.state is RodHostState.Degraded)
        assertEquals(10, s.remainder)
        assertFalse(s.needReplace)
        assertEquals("scroll.rod.tight", s.copyKey)
    }

    @Test
    fun `negative remainder gives short and replace`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 90, exposedEnd = 10, nowMs = 63L))
        val s = h.state.snap()
        assertTrue(h.state is RodHostState.Empty)
        assertEquals(-30, s.remainder)
        assertTrue(s.needReplace)
        assertEquals("scroll.rod.short", s.copyKey)
    }

    @Test
    fun `large both end exposure drives remainder negative`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 120, exposedEnd = 20, nowMs = 64L))
        val s = h.state.snap()
        assertTrue(h.state is RodHostState.Empty)
        assertEquals(-20, s.remainder)
        assertTrue(s.needReplace)
    }

    @Test
    fun `negative width enters invalid failed`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = -1, rodLen = 100, exposedEnd = 10, nowMs = 65L))
        assertTrue(h.state is RodHostState.Failed)
        assertEquals(RodKind.Invalid, h.state.snap().kind)
    }

    @Test
    fun `negative rod length enters invalid failed`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = -5, exposedEnd = 10, nowMs = 66L))
        assertTrue(h.state is RodHostState.Failed)
    }

    @Test
    fun `negative exposed end enters invalid failed`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 140, exposedEnd = -3, nowMs = 67L))
        assertTrue(h.state is RodHostState.Failed)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `remainder nineteen is tight below safe line`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 139, exposedEnd = 10, nowMs = 68L))
        assertTrue(h.state is RodHostState.Degraded)
        assertEquals(19, h.state.snap().remainder)
    }

    @Test
    fun `suggested exposed clamped to free half`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 130, exposedEnd = 30, nowMs = 69L))
        assertEquals(15, h.state.snap().suggestedExposed)
    }

    @Test
    fun `suggested exposed kept when within free half`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 130, exposedEnd = 5, nowMs = 70L))
        assertEquals(5, h.state.snap().suggestedExposed)
    }

    @Test
    fun `rod equal width leaves zero suggested exposed`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 100, exposedEnd = 10, nowMs = 71L))
        val s = h.state.snap()
        assertEquals(0, s.suggestedExposed)
        assertTrue(s.needReplace)
    }

    @Test
    fun `data missing enters failed with recorded reason`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.DataMissing("撑棒尺寸尚未加载"))
        val s = h.state.snap()
        assertTrue(h.state is RodHostState.Failed)
        assertEquals("撑棒尺寸尚未加载", s.reason)
        assertEquals(RodMark.INVALID, h.mark)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 140, exposedEnd = 10, nowMs = 72L))
        h.dispatch(RodEvent.Reset)
        assertTrue(h.state is RodHostState.Empty)
        assertEquals(RodKind.Short, h.state.snap().kind)
    }

    @Test
    fun `stats snapshot carries six stable keys`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 140, exposedEnd = 10, nowMs = 73L))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["evaluateCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `tight state does not require replacement`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 130, exposedEnd = 10, nowMs = 74L))
        assertFalse(h.state.snap().needReplace)
    }

    @Test
    fun `short state carries two built in suggestions`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = 100, rodLen = 90, exposedEnd = 10, nowMs = 75L))
        assertEquals(2, h.state.snap().suggestions.size)
    }

    @Test
    fun `invalid state carries two built in suggestions`() {
        val h = ScrollrodHost()
        h.dispatch(RodEvent.Evaluate(width = -1, rodLen = 100, exposedEnd = 10, nowMs = 76L))
        assertEquals(2, h.state.snap().suggestions.size)
    }

    private fun RodHostState.snap(): RodSnapshot = when (this) {
        is RodHostState.Ready -> snapshot
        is RodHostState.Degraded -> snapshot
        is RodHostState.Empty -> snapshot
        is RodHostState.Failed -> snapshot
    }
}
