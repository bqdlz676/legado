package io.legado.app.core.host.readingcavaedium

import io.legado.app.core.host.readingcavaedium.ReadingcavaediumEvent
import io.legado.app.core.host.readingcavaedium.ReadingcavaediumHost
import io.legado.app.core.host.readingcavaedium.ReadingcavaediumMark
import io.legado.app.core.host.readingcavaedium.ReadingcavaediumStage
import io.legado.app.core.host.readingcavaedium.ReadingcavaediumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 中庭厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcavaediumHostTest {

    @Test
    fun `fresh host starts empty with zero brightness and not damp`() {
        val h = ReadingcavaediumHost()
        assertEquals(ReadingcavaediumStage.Empty, h.stage)
        assertEquals(0f, h.state.brightness, 1e-6f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `set court lands ready with configured court`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        assertEquals(ReadingcavaediumStage.Ready, h.stage)
        assertEquals(4000, h.state.spec.courtMm)
    }

    @Test
    fun `full court and zero roof computes full brightness`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(7000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(0))
        assertEquals(1f, h.state.brightness, 1e-6f)
        assertEquals(ReadingcavaediumStage.Ready, h.stage)
    }

    @Test
    fun `min court and full roof computes low brightness`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(1000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(100))
        assertEquals(0.0714f, h.state.brightness, 1e-3f)
    }

    @Test
    fun `mid values compute locked brightness`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(50))
        assertEquals(0.5357f, h.state.brightness, 1e-3f)
    }

    @Test
    fun `court below thousand and above seven-thousand both clamp`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(400))
        assertEquals(1000, h.state.spec.courtMm)
        h.dispatch(ReadingcavaediumEvent.SetCourt(9000))
        assertEquals(7000, h.state.spec.courtMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcavaediumStage.Degraded, h.stage)
    }

    @Test
    fun `roof below zero and above hundred both clamp`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(-5))
        assertEquals(0, h.state.spec.roofPct)
        h.dispatch(ReadingcavaediumEvent.SetRoof(120))
        assertEquals(100, h.state.spec.roofPct)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy roof marks damp and counts`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(80))
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingcavaediumStage.Degraded, h.stage)
        assertEquals(ReadingcavaediumMark.DAMP, h.lastMark)
    }

    @Test
    fun `roof at seventy stays not damp`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(70))
        assertFalse(h.state.damp)
        assertEquals(0, h.stats.dampCount)
    }

    @Test
    fun `repeated same court is idempotent and state unchanged`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        val before = h.state.brightness
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcavaediumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.brightness, 1e-6f)
        assertEquals(4000, h.state.spec.courtMm)
    }

    @Test
    fun `repeated same roof is idempotent`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(50))
        h.dispatch(ReadingcavaediumEvent.SetRoof(50))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(50, h.state.spec.roofPct)
    }

    @Test
    fun `set roof before court is rejected`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetRoof(50))
        assertEquals(ReadingcavaediumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcavaediumMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.roofPct)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(400))
        h.dispatch(ReadingcavaediumEvent.SetRoof(120))
        h.dispatch(ReadingcavaediumEvent.Reset)
        assertEquals(ReadingcavaediumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.courtMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(400))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingcavaediumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(50))
        h.dispatch(ReadingcavaediumEvent.SetRoof(50))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `damp clears when roof lowers`() {
        val h = ReadingcavaediumHost()
        h.dispatch(ReadingcavaediumEvent.SetCourt(4000))
        h.dispatch(ReadingcavaediumEvent.SetRoof(80))
        assertTrue(h.state.damp)
        h.dispatch(ReadingcavaediumEvent.SetRoof(50))
        assertFalse(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingcavaediumStage.Degraded, h.stage)
    }
}
