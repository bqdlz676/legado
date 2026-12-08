package io.legado.app.core.host.inkblueblack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蓝黑纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkblueblackHostTest {

    private fun host() = InkblueblackHost()

    private fun gall(h: InkblueblackHost, v: Float) {
        h.dispatch(InkblueblackEvent.SetGall(v))
    }

    private fun indigo(h: InkblueblackHost, v: Float) {
        h.dispatch(InkblueblackEvent.SetIndigo(v))
    }

    @Test
    fun `initial state empty with zero coolness`() {
        val h = host()
        assertFalse(h.state.rusty)
        assertEquals(0f, h.state.coolness, 1e-6f)
        assertEquals(0f, h.state.spec.gallRatio, 1e-6f)
        assertEquals(0f, h.state.spec.indigoMix, 1e-6f)
        assertEquals(InkblueblackStage.Empty, h.stage)
    }

    @Test
    fun `set gall ready with plain mark`() {
        val h = host()
        gall(h, 0.5f)
        assertEquals(0.5f, h.state.spec.gallRatio, 1e-6f)
        assertEquals(InkblueblackMark.PLAIN, h.lastMark)
        assertEquals(InkblueblackStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.225f, h.state.coolness, 1e-6f)
    }

    @Test
    fun `set indigo after gall ready`() {
        val h = host()
        gall(h, 0.5f)
        indigo(h, 0.5f)
        assertEquals(0.5f, h.state.spec.indigoMix, 1e-6f)
        assertEquals(InkblueblackMark.PLAIN, h.lastMark)
        assertEquals(InkblueblackStage.Ready, h.stage)
        assertEquals(0.5f, h.state.coolness, 1e-6f)
    }

    @Test
    fun `gall below min clamped to zero`() {
        val h = host()
        gall(h, -0.3f)
        assertEquals(0f, h.state.spec.gallRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkblueblackMark.CLAMPED, h.lastMark)
        assertEquals(InkblueblackStage.Degraded, h.stage)
    }

    @Test
    fun `gall above max clamped to one`() {
        val h = host()
        gall(h, 1.6f)
        assertEquals(1f, h.state.spec.gallRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkblueblackStage.Degraded, h.stage)
    }

    @Test
    fun `indigo below min clamped to zero`() {
        val h = host()
        gall(h, 0.5f)
        indigo(h, -0.4f)
        assertEquals(0f, h.state.spec.indigoMix, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkblueblackMark.CLAMPED, h.lastMark)
        assertEquals(InkblueblackStage.Degraded, h.stage)
    }

    @Test
    fun `indigo above max clamped to one`() {
        val h = host()
        gall(h, 0.5f)
        indigo(h, 1.8f)
        assertEquals(1f, h.state.spec.indigoMix, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkblueblackStage.Degraded, h.stage)
    }

    @Test
    fun `gall above gate rusts and degrades`() {
        val h = host()
        gall(h, 0.9f)
        assertTrue(h.state.rusty)
        assertEquals(1, h.stats.rustyCount)
        assertEquals(InkblueblackMark.RUSTY, h.lastMark)
        assertEquals(InkblueblackStage.Degraded, h.stage)
    }

    @Test
    fun `gall equal gate stays unrusted`() {
        val h = host()
        gall(h, 0.8f)
        assertFalse(h.state.rusty)
        assertEquals(0, h.stats.rustyCount)
        assertEquals(InkblueblackStage.Ready, h.stage)
    }

    @Test
    fun `repeat same values idempotent`() {
        val h = host()
        gall(h, 0.5f)
        indigo(h, 0.5f)
        gall(h, 0.5f)
        assertEquals(1, h.stats.idempotentCount)
        // gall、indigo 各一次非幂等成功（Host.kt:147）→ successCount=2
        assertEquals(2, h.stats.successCount)
        assertEquals(InkblueblackMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `indigo before gall rejected stays empty`() {
        val h = host()
        indigo(h, 0.5f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkblueblackMark.REJECTED, h.lastMark)
        assertEquals(InkblueblackStage.Empty, h.stage)
    }

    @Test
    fun `nan gall fails invalid`() {
        val h = host()
        gall(h, Float.NaN)
        assertEquals(InkblueblackMark.INVALID, h.lastMark)
        assertEquals(InkblueblackStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite indigo fails invalid`() {
        val h = host()
        gall(h, 0.5f)
        indigo(h, Float.POSITIVE_INFINITY)
        assertEquals(InkblueblackStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        gall(h, 0.9f)
        indigo(h, 0.5f)
        h.dispatch(InkblueblackEvent.Reset)
        assertFalse(h.state.rusty)
        assertEquals(0f, h.state.coolness, 1e-6f)
        assertEquals(InkblueblackStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `max coolness reaches one`() {
        val h = host()
        gall(h, 0f)
        indigo(h, 1f)
        assertEquals(1f, h.state.coolness, 1e-6f)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        gall(h, 0.5f)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["rustyCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    @Test
    fun `failed reason names gall field`() {
        val h = host()
        gall(h, Float.NaN)
        assertTrue(h.reason!!.contains("五倍子"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        gall(h, 0.5f)
        indigo(h, Float.POSITIVE_INFINITY)
        h.dispatch(InkblueblackEvent.Reset)
        assertEquals(InkblueblackStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkblueblackMark.PLAIN, h.lastMark)
    }
}
