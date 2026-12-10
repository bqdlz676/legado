package io.legado.app.core.host.inkcarmine

import io.legado.app.core.host.inkcarmine.InkcarmineEvent
import io.legado.app.core.host.inkcarmine.InkcarmineHost
import io.legado.app.core.host.inkcarmine.InkcarmineMark
import io.legado.app.core.host.inkcarmine.InkcarmineStage
import io.legado.app.core.host.inkcarmine.InkcarmineStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 洋红墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcarmineHostTest {

    @Test
    fun `fresh host starts empty with zero saturation and no bleed`() {
        val h = InkcarmineHost()
        assertEquals(InkcarmineStage.Empty, h.stage)
        assertEquals(0f, h.state.saturation, 1e-4f)
        assertFalse(h.state.bled)
    }

    @Test
    fun `set acid seeds condition and leaves host non empty`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        assertTrue(h.stage != InkcarmineStage.Empty)
        assertEquals(0.5f, h.state.spec.acidRatio, 1e-4f)
    }

    @Test
    fun `moderate acid and mordant land ready without bleed`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(0.4f))
        // 0.5×0.7 = 0.35；0.4/0.8×0.3 = 0.15；饱和 = 0.5，不判渗化。
        assertEquals(0.5f, h.state.saturation, 1e-4f)
        assertFalse(h.state.bled)
        assertEquals(InkcarmineStage.Ready, h.stage)
    }

    @Test
    fun `saturation blends acid and mordant parts`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.25f))
        h.dispatch(InkcarmineEvent.SetMordant(0.2f))
        // 0.25×0.7 = 0.175；0.2/0.8×0.3 = 0.075；饱和 = 0.25。
        assertEquals(0.25f, h.state.saturation, 1e-4f)
    }

    @Test
    fun `full acid and mordant caps saturation at one`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(1f))
        h.dispatch(InkcarmineEvent.SetMordant(0.8f))
        assertEquals(1f, h.state.saturation, 1e-4f)
    }

    @Test
    fun `acid below zero clamps to zero and counts clamped`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(-0.5f))
        assertEquals(0f, h.state.spec.acidRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcarmineMark.CLAMPED, h.lastMark)
        assertEquals(InkcarmineStage.Degraded, h.stage)
    }

    @Test
    fun `acid above one clamps to one`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(1.5f))
        assertEquals(1f, h.state.spec.acidRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `mordant below zero clamps to zero`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(-0.2f))
        assertEquals(0f, h.state.spec.mordantRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcarmineMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `mordant above point eight clamps to point eight`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(1f))
        assertEquals(0.8f, h.state.spec.mordantRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `mordant below point one is flagged bled`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(0.05f))
        assertTrue(h.state.bled)
        assertEquals(1, h.stats.bledCount)
        assertEquals(InkcarmineMark.BLED, h.lastMark)
        assertEquals(InkcarmineStage.Degraded, h.stage)
    }

    @Test
    fun `mordant exactly point one does not bleed`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(0.1f))
        assertFalse(h.state.bled)
        assertEquals(0, h.stats.bledCount)
    }

    @Test
    fun `repeating same acid and mordant is idempotent`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(0.4f))
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkcarmineMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.saturation, 1e-4f)
    }

    @Test
    fun `mordant before acid is rejected and stays empty`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetMordant(0.4f))
        assertEquals(InkcarmineStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcarmineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite acid enters failed and later events are rejected`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetAcid(Float.NaN))
        assertEquals(InkcarmineStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkcarmineEvent.SetMordant(0.4f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcarmineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite mordant enters failed`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(Float.POSITIVE_INFINITY))
        assertEquals(InkcarmineStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(0.4f))
        h.dispatch(InkcarmineEvent.Reset)
        assertEquals(InkcarmineStage.Empty, h.stage)
        assertEquals(0f, h.state.saturation, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(1.5f))
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        assertEquals(InkcarmineStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(1.5f))
        h.dispatch(InkcarmineEvent.SetMordant(0.4f))
        h.dispatch(InkcarmineEvent.SetMordant(0.4f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkcarmineStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names acid field`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(Float.NaN))
        assertTrue(h.reason!!.contains("胭脂酸"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcarmineHost()
        h.dispatch(InkcarmineEvent.SetAcid(0.5f))
        h.dispatch(InkcarmineEvent.SetMordant(Float.POSITIVE_INFINITY))
        h.dispatch(InkcarmineEvent.Reset)
        assertEquals(InkcarmineStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcarmineMark.PLAIN, h.lastMark)
    }
}
