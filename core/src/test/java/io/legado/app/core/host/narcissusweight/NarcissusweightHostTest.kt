package io.legado.app.core.host.narcissusweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水仙纹压深配重纯 JVM 单测：正例（压深合规）/ 边界（临界深度、凸高取整、薄纸压穿）/
 * 非法（压深为负、纸厚为负、纸厚为零）三类齐，断言均为具体值。
 */
class NarcissusweightHostTest {

    private fun host() = NarcissusweightHost()

    private fun inspect(h: NarcissusweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = thickness, nowMs = nowMs))
    }

    @Test
    fun `ready six depth on ten thickness`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(4, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `pierced seven depth on ten thickness`() {
        val h = host()
        inspect(h, 7, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(4, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(WeightMark.PIERCED, h.lastMark)
        assertEquals("narcissusweight-pierced", h.lastHint)
        assertEquals(1, h.stats.pierceCount)
    }

    @Test
    fun `equal depth threshold stays ready`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `relief height integer division`() {
        val h = host()
        inspect(h, 5, 10)
        assertEquals(3, h.state.reliefHeight)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `empty when paper thickness is zero`() {
        val h = host()
        inspect(h, 4, 0)
        assertEquals(WeightMark.THICKNESS_ZERO, h.lastMark)
        assertEquals("narcissusweight-thickness-zero", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertFalse(h.state.resolved)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.thicknessZeroCount)
    }

    @Test
    fun `failed when press depth negative`() {
        val h = host()
        inspect(h, -2, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("narcissusweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when paper thickness negative`() {
        val h = host()
        inspect(h, 5, -3)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative both inputs still failed`() {
        val h = host()
        inspect(h, -1, -9)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
    }

    @Test
    fun `pierced thin paper suggests one pixel`() {
        val h = host()
        inspect(h, 1, 1)
        assertEquals(0, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(1, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `pierced deep nine on ten thickness`() {
        val h = host()
        inspect(h, 9, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(6, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `fifteen thickness threshold nine`() {
        val h = host()
        inspect(h, 9, 15)
        assertEquals(9, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `seven thickness pierced at five depth`() {
        val h = host()
        inspect(h, 5, 7)
        assertEquals(4, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `ready shallow depth keeps original`() {
        val h = host()
        inspect(h, 2, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertEquals(1, h.state.reliefHeight)
        assertEquals(2, h.state.suggestedDepth)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 6, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(0, h.state.thresholdDepth)
        assertEquals(0, h.state.reliefHeight)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `pierced relief nine on ten thickness`() {
        val h = host()
        inspect(h, 9, 10)
        assertEquals(6, h.state.reliefHeight)
        assertTrue(h.state.pierced)
        assertEquals(1, h.stats.degradedCount)
    }
}
