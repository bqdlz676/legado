package io.legado.app.core.host.shelfcyma

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架反曲线檐状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcymaHostTest {

    @Test
    fun `fresh host starts empty with zero tension and no fracture`() {
        val h = ShelfcymaHost()
        assertEquals(ShelfcymaStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertFalse(h.state.fractured)
    }

    @Test
    fun `set waves seeds condition and lands ready`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        assertEquals(ShelfcymaStage.Ready, h.stage)
        assertEquals(8, h.state.spec.waveCount)
    }

    @Test
    fun `standard waves and amplitude compute half tension without fracture`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(20f))
        // 8/16×0.5 + 20/40×0.5 = 0.25 + 0.25 = 0.5，不判断裂。
        assertEquals(0.5f, h.state.tension, 1e-4f)
        assertFalse(h.state.fractured)
        assertEquals(ShelfcymaStage.Ready, h.stage)
    }

    @Test
    fun `waves below one clamp to one and counts clamped`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(0))
        assertEquals(1, h.state.spec.waveCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcymaMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcymaStage.Degraded, h.stage)
    }

    @Test
    fun `waves above sixteen clamp to sixteen`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(24))
        assertEquals(16, h.state.spec.waveCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `low amplitude clamps to two and high amplitude clamps to forty`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(-5f))
        assertEquals(2f, h.state.spec.amplitudeMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfcymaEvent.SetAmplitude(60f))
        assertEquals(40f, h.state.spec.amplitudeMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `amplitude above thirty two marks fractured and degrades`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(36f))
        assertTrue(h.state.fractured)
        assertEquals(1, h.stats.fracturedCount)
        assertEquals(ShelfcymaMark.FRACTURED, h.lastMark)
        assertEquals(ShelfcymaStage.Degraded, h.stage)
    }

    @Test
    fun `amplitude exactly thirty two does not fracture`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(32f))
        assertFalse(h.state.fractured)
        assertEquals(ShelfcymaMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max waves and amplitude yield full tension`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(16))
        h.dispatch(ShelfcymaEvent.SetAmplitude(40f))
        assertEquals(1f, h.state.tension, 1e-4f)
        // 判据④：波幅严格大于 32 即断裂，40>32 主件 fractured=true（主件 ShelfcymaHost.kt:170）。
        assertTrue(h.state.fractured)
    }

    @Test
    fun `min waves and amplitude yield low tension`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(1))
        h.dispatch(ShelfcymaEvent.SetAmplitude(2f))
        // 1/16×0.5 + 2/40×0.5 = 0.03125 + 0.025 = 0.05625。
        assertEquals(0.05625f, h.state.tension, 1e-4f)
    }

    @Test
    fun `repeating same waves and amplitude is idempotent`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(20f))
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(20f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfcymaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.tension, 1e-4f)
    }

    @Test
    fun `set amplitude before waves is rejected and stays empty`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetAmplitude(20f))
        assertEquals(ShelfcymaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcymaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite amplitude enters failed and later events are rejected`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(Float.POSITIVE_INFINITY))
        assertEquals(ShelfcymaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcymaEvent.SetAmplitude(20f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcymaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(20f))
        h.dispatch(ShelfcymaEvent.Reset)
        assertEquals(ShelfcymaStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(0))
        h.dispatch(ShelfcymaEvent.SetWaves(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfcymaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：波峰数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `waves equal lower bound clamps neither`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(1))
        assertEquals(1, h.state.spec.waveCount)
        assertEquals(ShelfcymaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：波幅等于上限 40mm 不钳制，不计 clamped。
    @Test
    fun `amplitude equal upper bound clamps neither`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(40f))
        assertEquals(40f, h.state.spec.amplitudeMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `second waves dispatch does not double count fractured`() {
        val h = ShelfcymaHost()
        h.dispatch(ShelfcymaEvent.SetWaves(8))
        h.dispatch(ShelfcymaEvent.SetAmplitude(36f))
        assertEquals(1, h.stats.fracturedCount)
        h.dispatch(ShelfcymaEvent.SetWaves(6))
        assertEquals(1, h.stats.fracturedCount)
    }
}
