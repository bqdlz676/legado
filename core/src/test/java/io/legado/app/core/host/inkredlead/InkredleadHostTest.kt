package io.legado.app.core.host.inkredlead

import io.legado.app.core.host.inkredlead.InkredleadEvent
import io.legado.app.core.host.inkredlead.InkredleadHost
import io.legado.app.core.host.inkredlead.InkredleadMark
import io.legado.app.core.host.inkredlead.InkredleadStage
import io.legado.app.core.host.inkredlead.InkredleadStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铅丹状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkredleadHostTest {

    @Test
    fun `fresh host starts empty with baseline spec and zero opacity`() {
        val h = InkredleadHost()
        assertEquals(InkredleadStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.fineness, 1e-4f)
        assertEquals(0f, h.state.spec.oilRatio, 1e-4f)
        assertEquals(0f, h.state.opacity, 1e-4f)
        assertFalse(h.state.effloresced)
    }

    @Test
    fun `set fine seeds condition and lands ready`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.5f))
        assertEquals(InkredleadStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.fineness, 1e-4f)
        assertFalse(h.state.effloresced)
    }

    @Test
    fun `fine below zero clamps to zero and counts clamped`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(-0.2f))
        assertEquals(0f, h.state.spec.fineness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkredleadStage.Degraded, h.stage)
        assertEquals(InkredleadMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `fine above one clamps to one`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(1.4f))
        assertEquals(1f, h.state.spec.fineness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `oil below zero clamps to zero`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.5f))
        h.dispatch(InkredleadEvent.SetOil(-0.3f))
        assertEquals(0f, h.state.spec.oilRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkredleadStage.Degraded, h.stage)
    }

    @Test
    fun `oil above one clamps to one`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.5f))
        h.dispatch(InkredleadEvent.SetOil(1.8f))
        assertEquals(1f, h.state.spec.oilRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `oil above point seven effloresces and counts effloresced`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.6f))
        h.dispatch(InkredleadEvent.SetOil(0.75f))
        assertTrue(h.state.effloresced)
        assertEquals(1, h.stats.efflorescedCount)
        assertEquals(InkredleadStage.Degraded, h.stage)
        assertEquals(InkredleadMark.EFFLORESCED, h.lastMark)
    }

    @Test
    fun `oil exactly point seven does not effloresce`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.6f))
        h.dispatch(InkredleadEvent.SetOil(0.7f))
        assertFalse(h.state.effloresced)
        assertEquals(0, h.stats.efflorescedCount)
        assertEquals(InkredleadStage.Ready, h.stage)
    }

    @Test
    fun `set oil before fine is rejected and stays empty`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetOil(0.4f))
        assertEquals(InkredleadStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkredleadMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.oilRatio, 1e-4f)
    }

    @Test
    fun `repeating same fine is idempotent and does not double count`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.4f))
        h.dispatch(InkredleadEvent.SetFine(0.4f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkredleadMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.4f, h.state.spec.fineness, 1e-4f)
    }

    @Test
    fun `full fine and full oil yield full opacity`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(1f))
        h.dispatch(InkredleadEvent.SetOil(1f))
        assertEquals(1f, h.state.opacity, 1e-4f)
    }

    @Test
    fun `mid fine and mid oil yield half opacity`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.5f))
        h.dispatch(InkredleadEvent.SetOil(0.5f))
        assertEquals(0.5f, h.state.opacity, 1e-4f)
        assertEquals(InkredleadStage.Ready, h.stage)
    }

    @Test
    fun `non finite fine enters failed and later events are rejected`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(Float.NaN))
        assertEquals(InkredleadStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkredleadEvent.SetFine(0.3f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkredleadMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite oil enters failed`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.5f))
        h.dispatch(InkredleadEvent.SetOil(Float.POSITIVE_INFINITY))
        assertEquals(InkredleadStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.8f))
        h.dispatch(InkredleadEvent.SetOil(0.9f))
        h.dispatch(InkredleadEvent.Reset)
        assertEquals(InkredleadStage.Empty, h.stage)
        assertFalse(h.state.effloresced)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.efflorescedCount > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(1.4f))
        h.dispatch(InkredleadEvent.SetFine(1.4f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkredleadStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names fine field`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(Float.NaN))
        assertTrue(h.reason!!.contains("细度"))
    }

    @Test
    fun `failed reason names oil field`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(0.5f))
        h.dispatch(InkredleadEvent.SetOil(Float.NaN))
        assertTrue(h.reason!!.contains("油性媒材比例"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkredleadHost()
        h.dispatch(InkredleadEvent.SetFine(Float.POSITIVE_INFINITY))
        h.dispatch(InkredleadEvent.Reset)
        assertEquals(InkredleadStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkredleadMark.PLAIN, h.lastMark)
    }
}
