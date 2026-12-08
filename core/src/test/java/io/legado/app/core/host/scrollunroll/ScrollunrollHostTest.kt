package io.legado.app.core.host.scrollunroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷轴收展判定单测：逐条对照派单判据，断言均为具体值。
 * 文案键与建议为内置固定值，nowMs 由入参携带。
 */
class ScrollunrollHostTest {

    @Test
    fun `fresh host starts empty with baseline placeholder`() {
        val h = ScrollunrollHost()
        assertTrue(h.state is UnrollHostState.Empty)
        assertEquals(UnrollKind.Exhausted, h.state.snap().kind)
        assertEquals("", h.state.snap().copyKey)
    }

    @Test
    fun `normal progress computes turns permille and ready`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 250L, axleDiameter = 10, nowMs = 61L))
        val s = h.state.snap()
        assertTrue(h.state is UnrollHostState.Ready)
        assertEquals(750L, s.remainingLen)
        assertEquals(25L, s.remainingTurns)
        assertEquals(250, s.exposedPermille)
        assertFalse(s.fullyUnrolled)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `near end gives degraded with high permille`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 950L, axleDiameter = 10, nowMs = 62L))
        val s = h.state.snap()
        assertTrue(h.state is UnrollHostState.Degraded)
        assertEquals(50L, s.remainingLen)
        assertEquals(1L, s.remainingTurns)
        assertEquals(950, s.exposedPermille)
        assertEquals("scroll.unroll.near_end", s.copyKey)
    }

    @Test
    fun `fully unrolled gives exhausted empty`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 1000L, axleDiameter = 10, nowMs = 63L))
        val s = h.state.snap()
        assertTrue(h.state is UnrollHostState.Empty)
        assertEquals(0L, s.remainingLen)
        assertEquals(0L, s.remainingTurns)
        assertEquals(1000, s.exposedPermille)
        assertTrue(s.fullyUnrolled)
        assertEquals("scroll.unroll.exhausted", s.copyKey)
    }

    @Test
    fun `permille at near line ninety percent is degraded`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 900L, axleDiameter = 10, nowMs = 64L))
        assertTrue(h.state is UnrollHostState.Degraded)
        assertEquals(900, h.state.snap().exposedPermille)
    }

    @Test
    fun `permille just below near line stays ready`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 899L, axleDiameter = 10, nowMs = 65L))
        assertTrue(h.state is UnrollHostState.Ready)
        assertEquals(899, h.state.snap().exposedPermille)
    }

    @Test
    fun `zero axle diameter enters invalid failed`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 100L, axleDiameter = 0, nowMs = 66L))
        assertTrue(h.state is UnrollHostState.Failed)
        assertEquals(UnrollKind.Invalid, h.state.snap().kind)
        assertEquals("scroll.unroll.invalid", h.state.snap().copyKey)
    }

    @Test
    fun `negative total length enters invalid failed`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = -1L, unrolledLen = 0L, axleDiameter = 10, nowMs = 67L))
        assertTrue(h.state is UnrollHostState.Failed)
    }

    @Test
    fun `negative unrolled length enters invalid failed`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = -5L, axleDiameter = 10, nowMs = 68L))
        assertTrue(h.state is UnrollHostState.Failed)
    }

    @Test
    fun `unrolled beyond total enters invalid failed`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 1200L, axleDiameter = 10, nowMs = 69L))
        assertTrue(h.state is UnrollHostState.Failed)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero total length guarded as invalid failed`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 0L, unrolledLen = 0L, axleDiameter = 10, nowMs = 70L))
        assertTrue(h.state is UnrollHostState.Failed)
    }

    @Test
    fun `data missing enters failed with recorded reason`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.DataMissing("卷轴数据尚未加载"))
        val s = h.state.snap()
        assertTrue(h.state is UnrollHostState.Failed)
        assertEquals("卷轴数据尚未加载", s.reason)
        assertEquals(UnrollMark.INVALID, h.mark)
    }

    @Test
    fun `evaluate after failed is rejected and counted`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.DataMissing("缺数据"))
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 100L, axleDiameter = 10, nowMs = 71L))
        assertTrue(h.state is UnrollHostState.Failed)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 250L, axleDiameter = 10, nowMs = 72L))
        h.dispatch(UnrollEvent.Reset)
        assertTrue(h.state is UnrollHostState.Empty)
        assertEquals(UnrollKind.Exhausted, h.state.snap().kind)
    }

    @Test
    fun `stats snapshot carries six stable keys`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 250L, axleDiameter = 10, nowMs = 73L))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["evaluateCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `large axle diameter yields zero remaining turns`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 100L, unrolledLen = 10L, axleDiameter = 1000, nowMs = 74L))
        assertEquals(0L, h.state.snap().remainingTurns)
    }

    @Test
    fun `permille uses integer division rounding down`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 3L, unrolledLen = 1L, axleDiameter = 10, nowMs = 75L))
        assertEquals(333, h.state.snap().exposedPermille)
    }

    @Test
    fun `near end carries two built in suggestions`() {
        val h = ScrollunrollHost()
        h.dispatch(UnrollEvent.Evaluate(totalLen = 1000L, unrolledLen = 950L, axleDiameter = 10, nowMs = 76L))
        assertEquals(2, h.state.snap().suggestions.size)
    }

    private fun UnrollHostState.snap(): UnrollSnapshot = when (this) {
        is UnrollHostState.Ready -> snapshot
        is UnrollHostState.Degraded -> snapshot
        is UnrollHostState.Empty -> snapshot
        is UnrollHostState.Failed -> snapshot
    }
}
