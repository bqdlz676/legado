package io.legado.app.core.host.readingbell

import io.legado.app.core.host.readingbell.ReadingbellEvent
import io.legado.app.core.host.readingbell.ReadingbellMark
import io.legado.app.core.host.readingbell.ReadingbellStage
import io.legado.app.core.host.readingbell.ReadingbellHost
import io.legado.app.core.host.readingbell.ReadingbellStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读铃状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbellHostTest {

    @Test
    fun `fresh host starts empty with zero rings`() {
        val h = ReadingbellHost()
        assertEquals(ReadingbellStage.Empty, h.stage)
        assertEquals(0, h.state.rings)
        assertEquals(0, h.state.nextAtMin)
        assertFalse(h.state.spec.muted)
    }

    @Test
    fun `set interval lands ready with configured minutes`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(30))
        assertEquals(ReadingbellStage.Ready, h.stage)
        assertEquals(30, h.state.spec.intervalMin)
    }

    @Test
    fun `successful ring increments rings and computes next minute`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(30))
        h.dispatch(ReadingbellEvent.Ring)
        assertEquals(1, h.state.rings)
        assertEquals(30, h.state.nextAtMin)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `consecutive duplicate ring is idempotent and leaves rings unchanged`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(30))
        h.dispatch(ReadingbellEvent.Ring)
        h.dispatch(ReadingbellEvent.Ring)
        assertEquals(1, h.state.rings)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingbellMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `ring while muted is rejected`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(30))
        h.dispatch(ReadingbellEvent.SetMuted(true))
        h.dispatch(ReadingbellEvent.Ring)
        assertEquals(0, h.state.rings)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbellMark.REJECTED, h.lastMark)
    }

    @Test
    fun `ring before interval is rejected and stays empty`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.Ring)
        assertEquals(ReadingbellStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `interval below five clamps to five and counts clamped`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(1))
        assertEquals(5, h.state.spec.intervalMin)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbellStage.Degraded, h.stage)
    }

    @Test
    fun `interval above one hundred twenty clamps to one hundred twenty`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(200))
        assertEquals(120, h.state.spec.intervalMin)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `interval change remaps next minute proportionally and counts remapped`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(30))
        h.dispatch(ReadingbellEvent.Ring)
        h.dispatch(ReadingbellEvent.SetInterval(60))
        assertEquals(60, h.state.nextAtMin)
        assertEquals(1, h.stats.remappedCount)
    }

    @Test
    fun `next minute beyond day wraps around and counts wrapped`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(120))
        repeat(13) {
            h.dispatch(ReadingbellEvent.Ring)
            h.dispatch(ReadingbellEvent.SetInterval(120))
        }
        assertEquals(13, h.state.rings)
        assertEquals(120, h.state.nextAtMin)
        assertTrue(h.stats.wrappedCount > 0)
        assertEquals(ReadingbellStage.Degraded, h.stage)
    }

    @Test
    fun `unmute then ring succeeds`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(30))
        h.dispatch(ReadingbellEvent.SetMuted(true))
        h.dispatch(ReadingbellEvent.SetMuted(false))
        h.dispatch(ReadingbellEvent.Ring)
        assertEquals(1, h.state.rings)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(30))
        h.dispatch(ReadingbellEvent.Ring)
        h.dispatch(ReadingbellEvent.Reset)
        assertEquals(ReadingbellStage.Empty, h.stage)
        assertEquals(0, h.state.rings)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingbellStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(30))
        h.dispatch(ReadingbellEvent.Ring)
        h.dispatch(ReadingbellEvent.Ring)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `wrap around counts one and lands at remainder minute`() {
        val h = ReadingbellHost()
        h.dispatch(ReadingbellEvent.SetInterval(120))
        repeat(13) {
            h.dispatch(ReadingbellEvent.Ring)
            h.dispatch(ReadingbellEvent.SetInterval(120))
        }
        assertEquals(13, h.state.rings)
        assertEquals(120, h.state.nextAtMin)
        assertEquals(1, h.stats.wrappedCount)
    }
}
