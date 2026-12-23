package io.legado.app.core.host.shelfhypotrachelium2

import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Event
import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Host
import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Mark
import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Stage
import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱颈状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfhypotrachelium2HostTest {

    @Test
    fun `fresh host starts empty with zero transition and not pinched`() {
        val h = Shelfhypotrachelium2Host()
        assertEquals(Shelfhypotrachelium2Stage.Empty, h.stage)
        assertEquals(0f, h.state.transition, 1e-6f)
        assertFalse(h.state.pinched)
    }

    @Test
    fun `set neck lands ready with configured neck`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(70))
        assertEquals(Shelfhypotrachelium2Stage.Ready, h.stage)
        assertEquals(70, h.state.spec.neckMm)
    }

    @Test
    fun `full neck and full flutes compute full transition`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(140))
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(24))
        assertEquals(1f, h.state.transition, 1e-6f)
        assertEquals(Shelfhypotrachelium2Stage.Ready, h.stage)
    }

    @Test
    fun `low neck and low flutes compute low transition`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(20))
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(8))
        assertEquals(0.2286f, h.state.transition, 1e-3f)
    }

    @Test
    fun `mid neck and mid flutes compute half transition`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(70))
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(16))
        assertEquals(0.575f, h.state.transition, 1e-3f)
    }

    @Test
    fun `neck below min and above max both clamp`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(-5))
        assertEquals(20, h.state.spec.neckMm)
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(200))
        assertEquals(140, h.state.spec.neckMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `flutes below min and above max both clamp`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(70))
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(3))
        assertEquals(8, h.state.spec.flutes)
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(30))
        assertEquals(24, h.state.spec.flutes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `short neck marks pinched and counts`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(30))
        assertTrue(h.state.pinched)
        assertEquals(1, h.stats.pinchedCount)
        assertEquals(Shelfhypotrachelium2Stage.Degraded, h.stage)
        assertEquals(Shelfhypotrachelium2Mark.PINCHED, h.lastMark)
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(16))
    }

    @Test
    fun `neck at forty stays not pinched`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(40))
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(16))
        assertFalse(h.state.pinched)
        assertEquals(0, h.stats.pinchedCount)
    }

    @Test
    fun `repeated same neck is idempotent and state unchanged`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(70))
        val before = h.state.transition
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(70))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfhypotrachelium2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.transition, 1e-6f)
        assertEquals(70, h.state.spec.neckMm)
    }

    @Test
    fun `repeated same flutes is idempotent`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(70))
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(16))
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(16))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(16, h.state.spec.flutes)
    }

    @Test
    fun `flutes before neck is rejected`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(16))
        assertEquals(Shelfhypotrachelium2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfhypotrachelium2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(-5))
        h.dispatch(Shelfhypotrachelium2Event.SetFlutes(30))
        h.dispatch(Shelfhypotrachelium2Event.Reset)
        assertEquals(Shelfhypotrachelium2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.neckMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfhypotrachelium2Host()
        h.dispatch(Shelfhypotrachelium2Event.SetNeck(-5))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfhypotrachelium2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
