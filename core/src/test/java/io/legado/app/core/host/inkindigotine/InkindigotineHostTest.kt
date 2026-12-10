package io.legado.app.core.host.inkindigotine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 靛蓝纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkindigotineHostTest {

    private fun host() = InkindigotineHost()

    private fun pigment(h: InkindigotineHost, v: Float) {
        h.dispatch(InkindigotineEvent.SetPigment(v))
    }

    private fun vat(h: InkindigotineHost, v: Float) {
        h.dispatch(InkindigotineEvent.SetVat(v))
    }

    @Test
    fun `initial state empty with zero depth`() {
        val h = host()
        assertFalse(h.state.greyed)
        assertEquals(0f, h.state.depth, 1e-6f)
        assertEquals(0f, h.state.spec.pigmentRatio, 1e-6f)
        assertEquals(0f, h.state.spec.vatAlkalinity, 1e-6f)
        assertEquals(InkindigotineStage.Empty, h.stage)
    }

    @Test
    fun `set pigment ready with plain mark`() {
        val h = host()
        pigment(h, 0.5f)
        assertEquals(0.5f, h.state.spec.pigmentRatio, 1e-6f)
        assertEquals(InkindigotineMark.PLAIN, h.lastMark)
        assertEquals(InkindigotineStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.35f, h.state.depth, 1e-6f)
    }

    @Test
    fun `set vat after pigment ready`() {
        val h = host()
        pigment(h, 0.5f)
        vat(h, 0.5f)
        assertEquals(0.5f, h.state.spec.vatAlkalinity, 1e-6f)
        assertEquals(InkindigotineMark.PLAIN, h.lastMark)
        assertEquals(InkindigotineStage.Ready, h.stage)
        assertEquals(0.5f, h.state.depth, 1e-6f)
    }

    @Test
    fun `pigment below min clamped to zero`() {
        val h = host()
        pigment(h, -0.3f)
        assertEquals(0f, h.state.spec.pigmentRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkindigotineMark.CLAMPED, h.lastMark)
        assertEquals(InkindigotineStage.Degraded, h.stage)
    }

    @Test
    fun `pigment above max clamped to one`() {
        val h = host()
        pigment(h, 1.6f)
        assertEquals(1f, h.state.spec.pigmentRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkindigotineStage.Degraded, h.stage)
    }

    @Test
    fun `vat below min clamped to zero`() {
        val h = host()
        pigment(h, 0.5f)
        vat(h, -0.4f)
        assertEquals(0f, h.state.spec.vatAlkalinity, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkindigotineMark.CLAMPED, h.lastMark)
        assertEquals(InkindigotineStage.Degraded, h.stage)
    }

    @Test
    fun `vat above max clamped to one`() {
        val h = host()
        pigment(h, 0.5f)
        vat(h, 1.8f)
        assertEquals(1f, h.state.spec.vatAlkalinity, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkindigotineStage.Degraded, h.stage)
    }

    @Test
    fun `vat below gate greys and degrades`() {
        val h = host()
        pigment(h, 0.5f)
        vat(h, 0.2f)
        assertTrue(h.state.greyed)
        assertEquals(1, h.stats.greyedCount)
        assertEquals(InkindigotineMark.GREYED, h.lastMark)
        assertEquals(InkindigotineStage.Degraded, h.stage)
    }

    @Test
    fun `vat equal gate stays ungreysed`() {
        val h = host()
        pigment(h, 0.5f)
        vat(h, 0.25f)
        assertFalse(h.state.greyed)
        assertEquals(0, h.stats.greyedCount)
        assertEquals(InkindigotineStage.Ready, h.stage)
    }

    @Test
    fun `repeat same values idempotent`() {
        val h = host()
        pigment(h, 0.5f)
        vat(h, 0.5f)
        pigment(h, 0.5f)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(InkindigotineMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `vat before pigment rejected stays empty`() {
        val h = host()
        vat(h, 0.5f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkindigotineMark.REJECTED, h.lastMark)
        assertEquals(InkindigotineStage.Empty, h.stage)
    }

    @Test
    fun `nan pigment fails invalid`() {
        val h = host()
        pigment(h, Float.NaN)
        assertEquals(InkindigotineMark.INVALID, h.lastMark)
        assertEquals(InkindigotineStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite vat fails invalid then reset clears`() {
        val h = host()
        pigment(h, 0.5f)
        vat(h, Float.POSITIVE_INFINITY)
        assertEquals(InkindigotineStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkindigotineEvent.Reset)
        assertEquals(InkindigotineStage.Empty, h.stage)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        pigment(h, 0.9f)
        vat(h, 0.2f)
        h.dispatch(InkindigotineEvent.Reset)
        assertFalse(h.state.greyed)
        assertEquals(0f, h.state.depth, 1e-6f)
        assertEquals(InkindigotineStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `max depth reaches one`() {
        val h = host()
        pigment(h, 1f)
        vat(h, 1f)
        assertEquals(1f, h.state.depth, 1e-6f)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        pigment(h, 0.5f)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["greyedCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    @Test
    fun `failed reason names pigment field`() {
        val h = host()
        pigment(h, Float.NaN)
        assertTrue(h.reason!!.contains("素含量"))
    }

    @Test
    fun `failed reason names vat field`() {
        val h = host()
        pigment(h, 0.5f)
        vat(h, Float.POSITIVE_INFINITY)
        assertTrue(h.reason!!.contains("酸碱度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        pigment(h, Float.NaN)
        h.dispatch(InkindigotineEvent.Reset)
        assertEquals(InkindigotineStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkindigotineMark.PLAIN, h.lastMark)
    }
}
