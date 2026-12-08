package io.legado.app.core.host.inkdutchpink2

import io.legado.app.core.host.inkdutchpink2.Inkdutchpink2Event
import io.legado.app.core.host.inkdutchpink2.InkDutchpink2Host
import io.legado.app.core.host.inkdutchpink2.InkDutchpink2Mark
import io.legado.app.core.host.inkdutchpink2.InkDutchpink2Stage
import io.legado.app.core.host.inkdutchpink2.InkDutchpink2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 荷兰粉状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkDutchpink2HostTest {

    @Test
    fun `fresh host starts empty with zero rose and not gritty`() {
        val h = InkDutchpink2Host()
        assertEquals(InkDutchpink2Stage.Empty, h.stage)
        assertEquals(0f, h.state.rose, 1e-6f)
        assertFalse(h.state.gritty)
    }

    @Test
    fun `set powder lands ready with configured powder`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(9))
        assertEquals(InkDutchpink2Stage.Ready, h.stage)
        assertEquals(9, h.state.spec.powder)
    }

    @Test
    fun `seventeen powder and full lakes computes full rose`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(17))
        h.dispatch(Inkdutchpink2Event.SetLakes(1f))
        assertEquals(1f, h.state.rose, 1e-6f)
        assertEquals(InkDutchpink2Stage.Ready, h.stage)
    }

    @Test
    fun `zero powder and zero lakes computes zero rose`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(0))
        h.dispatch(Inkdutchpink2Event.SetLakes(0f))
        assertEquals(0f, h.state.rose, 1e-6f)
    }

    @Test
    fun `eight powder and half lakes computes baseline rose`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(8))
        h.dispatch(Inkdutchpink2Event.SetLakes(0.5f))
        assertEquals(0.4824f, h.state.rose, 1e-3f)
    }

    @Test
    fun `lakes eighteen marks gritty and counts`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(9))
        h.dispatch(Inkdutchpink2Event.SetLakes(0.18f))
        assertTrue(h.state.gritty)
        assertEquals(1, h.stats.grittyCount)
        assertEquals(InkDutchpink2Mark.GRITTY, h.lastMark)
        assertEquals(InkDutchpink2Stage.Degraded, h.stage)
    }

    @Test
    fun `lakes twenty two stays not gritty`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(9))
        h.dispatch(Inkdutchpink2Event.SetLakes(0.22f))
        assertFalse(h.state.gritty)
        assertEquals(0, h.stats.grittyCount)
    }

    @Test
    fun `powder below zero and above seventeen both clamp`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(-3))
        assertEquals(0, h.state.spec.powder)
        h.dispatch(Inkdutchpink2Event.SetPowder(20))
        assertEquals(17, h.state.spec.powder)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkDutchpink2Stage.Degraded, h.stage)
    }

    @Test
    fun `lakes below zero and above one both clamp`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(9))
        h.dispatch(Inkdutchpink2Event.SetLakes(-0.2f))
        assertEquals(0f, h.state.spec.lakesRatio, 1e-6f)
        h.dispatch(Inkdutchpink2Event.SetLakes(1.3f))
        assertEquals(1f, h.state.spec.lakesRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setting lakes before powder stays empty and rejected`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetLakes(0.5f))
        assertEquals(InkDutchpink2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(InkDutchpink2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan lakes fails the host`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetLakes(Float.NaN))
        assertEquals(InkDutchpink2Stage.Failed, h.stage)
        assertEquals(InkDutchpink2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite lakes fails the host`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetLakes(Float.POSITIVE_INFINITY))
        assertEquals(InkDutchpink2Stage.Failed, h.stage)
        assertEquals(InkDutchpink2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetLakes(Float.NaN))
        h.dispatch(Inkdutchpink2Event.SetPowder(5))
        assertEquals(InkDutchpink2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkDutchpink2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical powder is idempotent`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(9))
        h.dispatch(Inkdutchpink2Event.SetPowder(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkDutchpink2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated identical lakes is idempotent`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(9))
        h.dispatch(Inkdutchpink2Event.SetLakes(0.5f))
        h.dispatch(Inkdutchpink2Event.SetLakes(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.lakesRatio, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(20))
        h.dispatch(Inkdutchpink2Event.SetLakes(1.3f))
        h.dispatch(Inkdutchpink2Event.Reset)
        assertEquals(InkDutchpink2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.powder)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(20))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkDutchpink2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `powder only leaves rose zero and gritty false under guard`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetPowder(17))
        assertEquals(InkDutchpink2Stage.Ready, h.stage)
        assertEquals(0f, h.state.rose, 1e-6f)
        assertFalse(h.state.gritty)
    }

    @Test
    fun `failed reason names lakes field`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetLakes(Float.NaN))
        assertTrue(h.reason!!.contains("色淀"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkDutchpink2Host()
        h.dispatch(Inkdutchpink2Event.SetLakes(Float.POSITIVE_INFINITY))
        h.dispatch(Inkdutchpink2Event.Reset)
        assertEquals(InkDutchpink2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkDutchpink2Mark.PLAIN, h.lastMark)
    }
}
