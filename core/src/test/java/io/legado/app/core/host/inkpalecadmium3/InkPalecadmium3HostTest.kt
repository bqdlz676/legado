package io.legado.app.core.host.inkpalecadmium3

import io.legado.app.core.host.inkpalecadmium3.Inkpalecadmium3Event
import io.legado.app.core.host.inkpalecadmium3.InkPalecadmium3Host
import io.legado.app.core.host.inkpalecadmium3.Inkpalecadmium3Mark
import io.legado.app.core.host.inkpalecadmium3.Inkpalecadmium3Stage
import io.legado.app.core.host.inkpalecadmium3.InkPalecadmium3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 淡镉黄状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkPalecadmium3HostTest {

    @Test
    fun `fresh host starts empty with zero lemon and not powdery`() {
        val h = InkPalecadmium3Host()
        assertEquals(Inkpalecadmium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.lemon, 1e-6f)
        assertFalse(h.state.powdery)
    }

    @Test
    fun `set charge lands ready with configured charge`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        assertEquals(Inkpalecadmium3Stage.Ready, h.stage)
        assertEquals(7, h.state.spec.charge)
    }

    @Test
    fun `full charge and full cadmium computes full lemon`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(14))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(1f))
        assertEquals(1f, h.state.lemon, 1e-6f)
        assertEquals(Inkpalecadmium3Stage.Ready, h.stage)
    }

    @Test
    fun `zero charge and zero cadmium computes zero lemon`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(0))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(0f))
        assertEquals(0f, h.state.lemon, 1e-6f)
    }

    @Test
    fun `mid charge and half cadmium computes half lemon`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(0.5f))
        assertEquals(0.5f, h.state.lemon, 1e-6f)
    }

    @Test
    fun `charge below zero and above fourteen both clamp`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(-1))
        assertEquals(0, h.state.spec.charge)
        h.dispatch(Inkpalecadmium3Event.SetCharge(15))
        assertEquals(14, h.state.spec.charge)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkpalecadmium3Stage.Degraded, h.stage)
    }

    @Test
    fun `cadmium below zero and above one both clamp`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(-0.2f))
        assertEquals(0f, h.state.spec.cadmiumRatio, 1e-6f)
        h.dispatch(Inkpalecadmium3Event.SetCadmium(1.2f))
        assertEquals(1f, h.state.spec.cadmiumRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `cadmium below twenty two marks powdery and counts`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(14))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(0.18f))
        assertTrue(h.state.powdery)
        assertEquals(1, h.stats.powderyCount)
        assertEquals(Inkpalecadmium3Stage.Degraded, h.stage)
        assertEquals(Inkpalecadmium3Mark.POWDERY, h.lastMark)
    }

    @Test
    fun `cadmium at twenty two stays not powdery`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(0.22f))
        assertFalse(h.state.powdery)
        assertEquals(0, h.stats.powderyCount)
    }

    @Test
    fun `NaN cadmium fails the host`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(Float.NaN))
        assertEquals(Inkpalecadmium3Stage.Failed, h.stage)
        assertEquals(Inkpalecadmium3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite cadmium fails the host`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(Float.POSITIVE_INFINITY))
        assertEquals(Inkpalecadmium3Stage.Failed, h.stage)
        assertEquals(Inkpalecadmium3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(Float.NaN))
        h.dispatch(Inkpalecadmium3Event.SetCharge(5))
        assertEquals(Inkpalecadmium3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkpalecadmium3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same charge is idempotent`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(0.5f))
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkpalecadmium3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(7, h.state.spec.charge)
    }

    @Test
    fun `repeated same cadmium is idempotent`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(0.5f))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.cadmiumRatio, 1e-6f)
    }

    @Test
    fun `cadmium before charge is rejected and stays empty`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCadmium(0.5f))
        assertEquals(Inkpalecadmium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkpalecadmium3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(-1))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(1.2f))
        h.dispatch(Inkpalecadmium3Event.Reset)
        assertEquals(Inkpalecadmium3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.charge)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkPalecadmium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names cadmium field`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(Float.NaN))
        assertTrue(h.reason!!.contains("镉比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkPalecadmium3Host()
        h.dispatch(Inkpalecadmium3Event.SetCharge(7))
        h.dispatch(Inkpalecadmium3Event.SetCadmium(Float.POSITIVE_INFINITY))
        h.dispatch(Inkpalecadmium3Event.Reset)
        assertEquals(Inkpalecadmium3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkpalecadmium3Mark.PLAIN, h.lastMark)
    }
}
