package io.legado.app.core.host.inkripple

import io.legado.app.core.host.inkripple.InkRippleHost
import io.legado.app.core.host.inkripple.InkRippleStats
import io.legado.app.core.host.inkripple.RippleEvent
import io.legado.app.core.host.inkripple.RippleMark
import io.legado.app.core.host.inkripple.RippleStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨滴涟漪状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkRippleHostTest {

    @Test
    fun `fresh host starts empty with default capacity and life`() {
        val h = InkRippleHost()
        assertEquals(RippleStage.Empty, h.stage)
        assertEquals(4, h.state.maxActive)
        assertEquals(900L, h.state.lifeMs)
        assertTrue(h.state.active.isEmpty())
    }

    @Test
    fun `one drop lands ready with single active ripple`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(0.5f, 0.5f, 10L))
        assertEquals(RippleStage.Ready, h.stage)
        assertEquals(1, h.state.active.size)
    }

    @Test
    fun `overflow capacity displaces the earliest ripple and counts displaced`() {
        val h = InkRippleHost()
        for (at in 0L..4L) {
            h.dispatch(RippleEvent.Drop(0.2f, 0.2f, at))
        }
        assertEquals(4, h.state.active.size)
        assertEquals(1, h.stats.displacedCount)
        assertEquals(0, h.state.active.first().id)
    }

    @Test
    fun `ripple past life ms is expired on tick and removed`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(0.5f, 0.5f, 0L))
        h.dispatch(RippleEvent.Tick(1000L))
        assertTrue(h.state.active.isEmpty())
        assertEquals(1, h.stats.expiredCount)
        assertEquals(RippleMark.EXPIRED, h.lastMark)
    }

    @Test
    fun `out of range coordinates are clamped and stage degrades`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(1.7f, -0.3f, 20L))
        assertEquals(1f, h.state.active.first().x, 1e-4f)
        assertEquals(0f, h.state.active.first().y, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(RippleStage.Degraded, h.stage)
    }

    @Test
    fun `same millisecond repeated drop keeps last one and counts debounced`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(0.3f, 0.3f, 100L))
        h.dispatch(RippleEvent.Drop(0.6f, 0.6f, 100L))
        assertEquals(1, h.state.active.size)
        assertEquals(1, h.stats.debouncedCount)
        assertEquals(RippleMark.DEBOUNCED, h.lastMark)
    }

    @Test
    fun `backward tick removes nothing and counts invalid`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(0.5f, 0.5f, 100L))
        h.dispatch(RippleEvent.Tick(50L))
        assertEquals(1, h.state.active.size)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RippleMark.INVALID, h.lastMark)
    }

    @Test
    fun `set max shrinks active while non positive max is rejected`() {
        val h = InkRippleHost()
        for (at in 0L..3L) {
            h.dispatch(RippleEvent.Drop(0.2f, 0.2f, at))
        }
        h.dispatch(RippleEvent.SetMax(2))
        assertEquals(2, h.state.active.size)
        assertEquals(2, h.stats.displacedCount)
        h.dispatch(RippleEvent.SetMax(0))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RippleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(0.5f, 0.5f, 1L))
        h.dispatch(RippleEvent.Drop(0.5f, 0.5f, 2L))
        h.dispatch(RippleEvent.Reset)
        assertEquals(RippleStage.Empty, h.stage)
        assertTrue(h.state.active.isEmpty())
        assertEquals(4, h.state.maxActive)
    }

    @Test
    fun `non finite coordinate enters failed with reason`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(Float.NaN, 0.5f, 1L))
        assertEquals(RippleStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `tick on empty wall is rejected`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Tick(300L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RippleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(0.5f, 0.5f, 0L))
        h.dispatch(RippleEvent.Tick(1000L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["expiredCount"])
        val emptySnap = InkRippleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `degraded flag stays set after later plain drop`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(1.7f, 0.5f, 1L))
        h.dispatch(RippleEvent.Drop(0.5f, 0.5f, 2L))
        assertEquals(RippleStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `failed reason names coordinate field`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(Float.NaN, 0.5f, 1L))
        val reason = requireNotNull(h.reason) { "failed reason names coordinate field 用例应产出 reason" }
        assertTrue(reason.contains("落点坐标"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(Float.POSITIVE_INFINITY, 0.5f, 1L))
        h.dispatch(RippleEvent.Reset)
        assertEquals(RippleStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(RippleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `tick at exactly life ms keeps ripple alive`() {
        val h = InkRippleHost()
        h.dispatch(RippleEvent.Drop(0.5f, 0.5f, 0L))
        h.dispatch(RippleEvent.Tick(900L))
        assertEquals(1, h.state.active.size)
        assertEquals(0, h.stats.expiredCount)
    }
}
