package io.legado.app.core.host.shelfanthemia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花叶饰纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfanthemiaHostTest {

    private fun host() = ShelfanthemiaHost()

    private fun petals(h: ShelfanthemiaHost, n: Int) {
        h.dispatch(AnthemiaEvent.SetPetals(n))
    }

    private fun pitch(h: ShelfanthemiaHost, v: Float) {
        h.dispatch(AnthemiaEvent.SetPitch(v))
    }

    @Test
    fun `initial state empty with zero density`() {
        val h = host()
        assertFalse(h.state.tangled)
        assertEquals(0f, h.state.density, 1e-6f)
        assertEquals(3, h.state.spec.petals)
        assertEquals(2f, h.state.spec.tendrilPitchMm, 1e-6f)
        assertEquals(AnthemiaStage.Empty, h.stage)
    }

    @Test
    fun `set petals ready with plain mark`() {
        val h = host()
        petals(h, 12)
        assertEquals(12, h.state.spec.petals)
        assertEquals(AnthemiaMark.PLAIN, h.lastMark)
        assertEquals(AnthemiaStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.65625f, h.state.density, 1e-6f)
    }

    @Test
    fun `set pitch after petals ready`() {
        val h = host()
        petals(h, 12)
        pitch(h, 10f)
        assertEquals(10f, h.state.spec.tendrilPitchMm, 1e-6f)
        assertEquals(AnthemiaMark.PLAIN, h.lastMark)
        assertEquals(AnthemiaStage.Ready, h.stage)
        assertEquals(0.594181f, h.state.density, 1e-6f)
    }

    @Test
    fun `petals below min clamped to three`() {
        val h = host()
        petals(h, 0)
        assertEquals(3, h.state.spec.petals)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(AnthemiaMark.CLAMPED, h.lastMark)
        assertEquals(AnthemiaStage.Degraded, h.stage)
    }

    @Test
    fun `petals above max clamped to thirty two`() {
        val h = host()
        petals(h, 40)
        assertEquals(32, h.state.spec.petals)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(AnthemiaStage.Degraded, h.stage)
    }

    @Test
    fun `pitch below min clamped to two`() {
        val h = host()
        petals(h, 12)
        pitch(h, 0f)
        assertEquals(2f, h.state.spec.tendrilPitchMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(AnthemiaMark.CLAMPED, h.lastMark)
        assertEquals(AnthemiaStage.Degraded, h.stage)
    }

    @Test
    fun `pitch above max clamped to sixty`() {
        val h = host()
        petals(h, 12)
        pitch(h, 90f)
        assertEquals(60f, h.state.spec.tendrilPitchMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(AnthemiaStage.Degraded, h.stage)
    }

    @Test
    fun `pitch below gate tangles and degrades`() {
        val h = host()
        petals(h, 12)
        pitch(h, 5f)
        assertTrue(h.state.tangled)
        assertEquals(1, h.stats.tangledCount)
        assertEquals(AnthemiaMark.TANGLED, h.lastMark)
        assertEquals(AnthemiaStage.Degraded, h.stage)
    }

    @Test
    fun `pitch equal gate stays untangled`() {
        val h = host()
        petals(h, 12)
        pitch(h, 8f)
        assertFalse(h.state.tangled)
        assertEquals(0, h.stats.tangledCount)
        assertEquals(AnthemiaStage.Ready, h.stage)
    }

    @Test
    fun `repeat same values idempotent`() {
        val h = host()
        petals(h, 12)
        pitch(h, 10f)
        petals(h, 12)
        assertEquals(1, h.stats.idempotentCount)
        // 两条合规事件各计一次 success：幂等早退在 when 之前（主件 ShelfanthemiaHost.kt:123-127），不再增 successCount。
        assertEquals(2, h.stats.successCount)
        assertEquals(AnthemiaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `pitch before petals rejected stays empty`() {
        val h = host()
        pitch(h, 10f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(AnthemiaMark.REJECTED, h.lastMark)
        assertEquals(AnthemiaStage.Empty, h.stage)
    }

    @Test
    fun `nan pitch fails invalid`() {
        val h = host()
        petals(h, 12)
        pitch(h, Float.NaN)
        assertEquals(AnthemiaMark.INVALID, h.lastMark)
        assertEquals(AnthemiaStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite pitch fails invalid`() {
        val h = host()
        petals(h, 12)
        pitch(h, Float.POSITIVE_INFINITY)
        assertEquals(AnthemiaStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        petals(h, 12)
        pitch(h, 5f)
        h.dispatch(AnthemiaEvent.Reset)
        assertFalse(h.state.tangled)
        assertEquals(0f, h.state.density, 1e-6f)
        assertEquals(AnthemiaStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `max density reaches one`() {
        val h = host()
        petals(h, 32)
        pitch(h, 2f)
        assertEquals(1f, h.state.density, 1e-6f)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        petals(h, 12)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["tangledCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    // 主路径：花瓣数等于下限 3 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `petals equal lower bound clamps neither`() {
        val h = host()
        petals(h, 3)
        assertEquals(3, h.state.spec.petals)
        assertEquals(AnthemiaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：卷须节距等于上限 60mm 不钳制，不计 clamped。
    @Test
    fun `pitch equal upper bound clamps neither`() {
        val h = host()
        petals(h, 12)
        pitch(h, 60f)
        assertEquals(60f, h.state.spec.tendrilPitchMm, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
