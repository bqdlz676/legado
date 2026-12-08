package io.legado.app.core.host.inkindigo3

import io.legado.app.core.host.inkindigo3.InkIndigo3Host
import io.legado.app.core.host.inkindigo3.InkIndigo3Mark
import io.legado.app.core.host.inkindigo3.InkIndigo3Stage
import io.legado.app.core.host.inkindigo3.InkIndigo3Stats
import io.legado.app.core.host.inkindigo3.Inkindigo3Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 靛蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkIndigo3HostTest {

    @Test
    fun `fresh host starts empty with zero denim and not uneven`() {
        val h = InkIndigo3Host()
        assertEquals(InkIndigo3Stage.Empty, h.stage)
        assertEquals(0f, h.state.denim, 1e-6f)
        assertFalse(h.state.uneven)
    }

    @Test
    fun `set vat lands ready with configured vat`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        assertEquals(InkIndigo3Stage.Ready, h.stage)
        assertEquals(11, h.state.spec.vat)
    }

    @Test
    fun `full vat and full indigo compute full denim`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(22))
        h.dispatch(Inkindigo3Event.SetIndigo(1f))
        assertEquals(1f, h.state.denim, 1e-6f)
        assertEquals(InkIndigo3Stage.Ready, h.stage)
    }

    @Test
    fun `zero vat and zero indigo compute zero denim`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(0))
        h.dispatch(Inkindigo3Event.SetIndigo(0f))
        assertEquals(0f, h.state.denim, 1e-6f)
    }

    @Test
    fun `mid values compute half denim`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(0.5f))
        assertEquals(0.5f, h.state.denim, 1e-6f)
    }

    @Test
    fun `vat below zero and above twenty two both clamp`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(-1))
        assertEquals(0, h.state.spec.vat)
        h.dispatch(Inkindigo3Event.SetVat(25))
        assertEquals(22, h.state.spec.vat)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkIndigo3Stage.Degraded, h.stage)
    }

    @Test
    fun `indigo below zero and above one both clamp`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(-0.2f))
        assertEquals(0f, h.state.spec.indigoRatio, 1e-6f)
        h.dispatch(Inkindigo3Event.SetIndigo(1.2f))
        assertEquals(1f, h.state.spec.indigoRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low indigo marks uneven and counts`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(0.2f))
        assertTrue(h.state.uneven)
        assertEquals(1, h.stats.unevenCount)
        assertEquals(InkIndigo3Stage.Degraded, h.stage)
        assertEquals(InkIndigo3Mark.UNEVEN, h.lastMark)
    }

    @Test
    fun `indigo at twenty six stays not uneven`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(0.26f))
        assertFalse(h.state.uneven)
        assertEquals(0, h.stats.unevenCount)
    }

    @Test
    fun `vat alone does not mark uneven before indigo set`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(0))
        assertFalse(h.state.uneven)
        assertEquals(0, h.stats.unevenCount)
    }

    @Test
    fun `repeated same vat is idempotent and state unchanged`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        val before = h.state.denim
        h.dispatch(Inkindigo3Event.SetVat(11))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkIndigo3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.denim, 1e-6f)
        assertEquals(11, h.state.spec.vat)
    }

    @Test
    fun `repeated same indigo is idempotent`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(0.5f))
        h.dispatch(Inkindigo3Event.SetIndigo(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.indigoRatio, 1e-6f)
    }

    @Test
    fun `set indigo before vat is rejected`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetIndigo(0.5f))
        assertEquals(InkIndigo3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkIndigo3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `nan indigo fails the host`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(Float.NaN))
        assertEquals(InkIndigo3Stage.Failed, h.stage)
        assertEquals(InkIndigo3Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite indigo fails the host`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(Float.POSITIVE_INFINITY))
        assertEquals(InkIndigo3Stage.Failed, h.stage)
        assertEquals(InkIndigo3Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(Float.NaN))
        h.dispatch(Inkindigo3Event.SetVat(12))
        assertEquals(InkIndigo3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkIndigo3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(-1))
        h.dispatch(Inkindigo3Event.SetIndigo(1.2f))
        h.dispatch(Inkindigo3Event.Reset)
        assertEquals(InkIndigo3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.vat)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkIndigo3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names indigo field`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(Float.NaN))
        assertTrue(h.reason!!.contains("靛比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkIndigo3Host()
        h.dispatch(Inkindigo3Event.SetVat(11))
        h.dispatch(Inkindigo3Event.SetIndigo(Float.POSITIVE_INFINITY))
        h.dispatch(Inkindigo3Event.Reset)
        assertEquals(InkIndigo3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkIndigo3Mark.PLAIN, h.lastMark)
    }
}
