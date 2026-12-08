package io.legado.app.core.host.inkwoad

import io.legado.app.core.host.inkwoad.InkwoadEvent
import io.legado.app.core.host.inkwoad.InkwoadHost
import io.legado.app.core.host.inkwoad.InkwoadMark
import io.legado.app.core.host.inkwoad.InkwoadStage
import io.legado.app.core.host.inkwoad.InkwoadStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菘蓝墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkwoadHostTest {

    @Test
    fun `fresh host starts empty with zero indigo and no green`() {
        val h = InkwoadHost()
        assertEquals(InkwoadStage.Empty, h.stage)
        assertEquals(0f, h.state.indigo, 1e-4f)
        assertFalse(h.state.greened)
    }

    @Test
    fun `set days seeds condition and leaves host non empty`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        assertTrue(h.stage != InkwoadStage.Empty)
        assertEquals(15, h.state.spec.fermentDays)
    }

    @Test
    fun `full days and mild lime land ready without green`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(30))
        h.dispatch(InkwoadEvent.SetLime(0.2f))
        // 30/30×0.6 + 0.2/0.5×0.4 = 0.6 + 0.16 = 0.76；石灰 0.2 不大于 0.35，不发绿。
        assertEquals(0.76f, h.state.indigo, 1e-4f)
        assertFalse(h.state.greened)
        assertEquals(InkwoadStage.Ready, h.stage)
    }

    @Test
    fun `indigo blends days and lime parts`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(0.25f))
        // 15/30×0.6 + 0.25/0.5×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.indigo, 1e-4f)
    }

    @Test
    fun `days below one clamps to one and counts clamped`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(0))
        assertEquals(1, h.state.spec.fermentDays)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwoadMark.CLAMPED, h.lastMark)
        assertEquals(InkwoadStage.Degraded, h.stage)
    }

    @Test
    fun `days above thirty clamps to thirty`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(40))
        assertEquals(30, h.state.spec.fermentDays)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lime below zero clamps to zero`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(-0.1f))
        assertEquals(0f, h.state.spec.limeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwoadMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `lime above half clamps to half`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(0.8f))
        assertEquals(0.5f, h.state.spec.limeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `heavy lime is flagged greened`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(0.4f))
        // 石灰 0.4 > 0.35，判发绿。
        assertTrue(h.state.greened)
        assertEquals(1, h.stats.greenedCount)
        assertEquals(InkwoadMark.GREENED, h.lastMark)
        assertEquals(InkwoadStage.Degraded, h.stage)
    }

    @Test
    fun `lime exactly thirty five hundredths does not green`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(0.35f))
        // 石灰 0.35 不满足严格大于 0.35，不判发绿。
        assertFalse(h.state.greened)
        assertEquals(0, h.stats.greenedCount)
    }

    @Test
    fun `repeating same days and lime is idempotent`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(0.25f))
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(0.25f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkwoadMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.indigo, 1e-4f)
    }

    @Test
    fun `lime before days is rejected and stays empty`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetLime(0.25f))
        assertEquals(InkwoadStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwoadMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite lime enters failed and later events are rejected`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(Float.NaN))
        assertEquals(InkwoadStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkwoadEvent.SetLime(0.25f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwoadMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite lime enters failed`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(Float.POSITIVE_INFINITY))
        assertEquals(InkwoadStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(0.25f))
        h.dispatch(InkwoadEvent.Reset)
        assertEquals(InkwoadStage.Empty, h.stage)
        assertEquals(0f, h.state.indigo, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(40))
        h.dispatch(InkwoadEvent.SetDays(15))
        assertEquals(InkwoadStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(40))
        h.dispatch(InkwoadEvent.SetLime(0.4f))
        h.dispatch(InkwoadEvent.SetLime(0.4f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["greenedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkwoadStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names lime field`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(Float.NaN))
        assertTrue(h.reason!!.contains("石灰比例"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkwoadHost()
        h.dispatch(InkwoadEvent.SetDays(15))
        h.dispatch(InkwoadEvent.SetLime(Float.POSITIVE_INFINITY))
        h.dispatch(InkwoadEvent.Reset)
        assertEquals(InkwoadStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkwoadMark.PLAIN, h.lastMark)
    }
}
