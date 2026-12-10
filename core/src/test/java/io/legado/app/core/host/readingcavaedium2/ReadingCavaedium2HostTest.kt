package io.legado.app.core.host.readingcavaedium2

import io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Host
import io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Mark
import io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Stage
import io.legado.app.core.host.readingcavaedium2.ReadingCavaedium2Stats
import io.legado.app.core.host.readingcavaedium2.Readingcavaedium2Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 中庭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingCavaedium2HostTest {

    @Test
    fun `fresh host starts empty with zero atrium and not leaky`() {
        val h = ReadingCavaedium2Host()
        assertEquals(ReadingCavaedium2Stage.Empty, h.stage)
        assertEquals(0f, h.state.atrium, 1e-6f)
        assertFalse(h.state.leaky)
    }

    @Test
    fun `six impluvia and full roof computes full atrium`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(6))
        h.dispatch(Readingcavaedium2Event.SetRoof(8000))
        assertEquals(1f, h.state.atrium, 1e-6f)
        assertEquals(ReadingCavaedium2Stage.Ready, h.stage)
    }

    @Test
    fun `one impluvia and minimal roof computes low atrium`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(1))
        h.dispatch(Readingcavaedium2Event.SetRoof(2000))
        assertEquals(0.2167f, h.state.atrium, 1e-3f)
    }

    @Test
    fun `three impluvia and middle roof computes middle atrium`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        assertEquals(0.575f, h.state.atrium, 1e-3f)
    }

    @Test
    fun `roof below thirty hundred marks leaky and counts`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(2800))
        assertTrue(h.state.leaky)
        assertEquals(1, h.stats.leakyCount)
        assertEquals(ReadingCavaedium2Mark.LEAKY, h.lastMark)
        assertEquals(ReadingCavaedium2Stage.Degraded, h.stage)
    }

    @Test
    fun `roof at thirty hundred stays not leaky`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(3000))
        assertFalse(h.state.leaky)
        assertEquals(0, h.stats.leakyCount)
    }

    @Test
    fun `impluvia below one and above six both clamp`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(-2))
        assertEquals(1, h.state.spec.impluvia)
        h.dispatch(Readingcavaedium2Event.SetImpluvia(9))
        assertEquals(6, h.state.spec.impluvia)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingCavaedium2Stage.Degraded, h.stage)
    }

    @Test
    fun `roof below two thousand and above eight thousand both clamp`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(1500))
        assertEquals(2000, h.state.spec.roofMm)
        h.dispatch(Readingcavaedium2Event.SetRoof(9200))
        assertEquals(8000, h.state.spec.roofMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setting roof before impluvia stays empty and rejected`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        assertEquals(ReadingCavaedium2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingCavaedium2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `impluvia alone must not be judged leaky`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(6))
        assertFalse(h.state.leaky)
        assertEquals(0, h.stats.leakyCount)
    }

    @Test
    fun `repeated identical impluvia is idempotent`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingCavaedium2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical roof is idempotent`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingCavaedium2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `leaky clears after roof rises above threshold`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(2500))
        assertTrue(h.state.leaky)
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        assertFalse(h.state.leaky)
        assertEquals(1, h.stats.leakyCount)
    }

    @Test
    fun `clamped boundary repeated again is idempotent`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(9))
        assertEquals(6, h.state.spec.impluvia)
        h.dispatch(Readingcavaedium2Event.SetImpluvia(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(9))
        h.dispatch(Readingcavaedium2Event.SetRoof(9200))
        h.dispatch(Readingcavaedium2Event.Reset)
        assertEquals(ReadingCavaedium2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.impluvia)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(9))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingCavaedium2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `accepted events increment success count`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        assertEquals(2, h.stats.successCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `idempotent event does not raise success count`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        h.dispatch(Readingcavaedium2Event.SetRoof(5000))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `threshold roof computes mid atrium without leak`() {
        val h = ReadingCavaedium2Host()
        h.dispatch(Readingcavaedium2Event.SetImpluvia(3))
        h.dispatch(Readingcavaedium2Event.SetRoof(3000))
        assertEquals(0.425f, h.state.atrium, 1e-3f)
        assertFalse(h.state.leaky)
    }
}
