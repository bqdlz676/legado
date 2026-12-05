package io.legado.app.core.host.shelfoven

import io.legado.app.core.host.shelfoven.ShelfovenEvent
import io.legado.app.core.host.shelfoven.ShelfovenHost
import io.legado.app.core.host.shelfoven.ShelfovenMark
import io.legado.app.core.host.shelfoven.ShelfovenStage
import io.legado.app.core.host.shelfoven.ShelfovenStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架烘托状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfovenHostTest {

    @Test
    fun `fresh host starts empty with zero glow`() {
        val h = ShelfovenHost()
        assertEquals(ShelfovenStage.Empty, h.stage)
        assertEquals(0f, h.state.glow, 1e-4f)
        assertFalse(h.state.settled)
        assertEquals(0, h.state.spec.bookCount)
    }

    @Test
    fun `enter moves to ready with glow still zero`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 12))
        assertEquals(ShelfovenStage.Ready, h.stage)
        assertEquals(0f, h.state.glow, 1e-4f)
        assertEquals(12, h.state.spec.bookCount)
        assertEquals(0L, h.state.spec.elapsedMs)
    }

    @Test
    fun `tick before entering is a noop that changes nothing`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Tick(500L))
        assertEquals(1, h.stats.noopCount)
        assertEquals(ShelfovenMark.NOOP, h.lastMark)
        assertEquals(ShelfovenStage.Empty, h.stage)
        assertEquals(0f, h.state.glow, 1e-4f)
    }

    @Test
    fun `tick earlier than enter time is rejected`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 5))
        h.dispatch(ShelfovenEvent.Tick(900L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfovenMark.REJECTED, h.lastMark)
        assertEquals(0L, h.state.spec.elapsedMs)
    }

    @Test
    fun `glow ramps linearly to half at three hundred ms`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 0))
        h.dispatch(ShelfovenEvent.Tick(1300L))
        assertEquals(300L, h.state.spec.elapsedMs)
        assertEquals(0.225f, h.state.glow, 1e-4f)
        assertFalse(h.state.settled)
    }

    @Test
    fun `settled turns true at six hundred ms`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 0))
        h.dispatch(ShelfovenEvent.Tick(1600L))
        assertTrue(h.state.settled)
        assertEquals(1, h.stats.settledCount)
        assertEquals(ShelfovenMark.SETTLED, h.lastMark)
        assertEquals(0.45f, h.state.glow, 1e-4f)
    }

    @Test
    fun `book count above two hundred is clamped and degrades`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 300))
        assertEquals(200, h.state.spec.bookCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfovenMark.CLAMPED, h.lastMark)
        assertEquals(ShelfovenStage.Degraded, h.stage)
    }

    @Test
    fun `negative book count clamps to zero`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = -7))
        assertEquals(0, h.state.spec.bookCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfovenStage.Degraded, h.stage)
    }

    @Test
    fun `crowded shelf dims the target glow`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 200))
        h.dispatch(ShelfovenEvent.Tick(1600L))
        // 200 册：目标亮度 = 0.45 × (1 - 200/400) = 0.225。
        assertEquals(0.225f, h.state.glow, 1e-4f)
    }

    @Test
    fun `glow holds at top after ramp finishes`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 0))
        h.dispatch(ShelfovenEvent.Tick(3000L))
        assertEquals(0.45f, h.state.glow, 1e-4f)
        assertTrue(h.state.settled)
    }

    @Test
    fun `leave returns to empty and later tick is noop`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 9))
        h.dispatch(ShelfovenEvent.Leave)
        assertEquals(ShelfovenStage.Empty, h.stage)
        assertEquals(0f, h.state.glow, 1e-4f)
        assertFalse(h.state.settled)
        h.dispatch(ShelfovenEvent.Tick(2000L))
        assertEquals(1, h.stats.noopCount)
    }

    @Test
    fun `reset clears degraded flag and returns to empty`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 500))
        h.dispatch(ShelfovenEvent.Reset)
        assertEquals(ShelfovenStage.Empty, h.stage)
        assertEquals(0, h.state.spec.bookCount)
        assertFalse(h.state.settled)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = ShelfovenHost()
        h.dispatch(ShelfovenEvent.Enter(atMs = 1000L, bookCount = 0))
        h.dispatch(ShelfovenEvent.Tick(1600L))
        h.dispatch(ShelfovenEvent.Tick(900L))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["settledCount"])
        assertEquals(1, snap["rejectedCount"])
        val emptySnap = ShelfovenStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
