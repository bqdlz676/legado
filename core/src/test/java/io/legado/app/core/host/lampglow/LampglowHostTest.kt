package io.legado.app.core.host.lampglow

import io.legado.app.core.host.lampglow.LampglowEvent
import io.legado.app.core.host.lampglow.LampglowHost
import io.legado.app.core.host.lampglow.LampglowMark
import io.legado.app.core.host.lampglow.LampglowStage
import io.legado.app.core.host.lampglow.LampglowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烛光晕状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LampglowHostTest {

    @Test
    fun `fresh host starts empty with daylight fallback`() {
        val h = LampglowHost()
        assertEquals(LampglowStage.Empty, h.stage)
        assertFalse(h.state.nightMode)
        assertEquals(1.0f, h.state.spec.breath, 1e-4f)
        assertEquals(6500, h.state.spec.tempK)
    }

    @Test
    fun `non night ambient falls back to daylight temp and full breath`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetAmbient(0.4f))
        assertEquals(LampglowStage.Ready, h.stage)
        assertEquals(6500, h.state.spec.tempK)
        assertEquals(1.0f, h.state.spec.breath, 1e-4f)
        assertEquals(1, h.stats.resetCount)
        assertEquals(LampglowMark.RESET, h.lastMark)
    }

    @Test
    fun `dark night maps to warmest candle`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetNight(true))
        h.dispatch(LampglowEvent.SetAmbient(0f))
        assertEquals(1.0f, h.state.spec.warmth, 1e-4f)
        assertEquals(4200, h.state.spec.tempK)
        assertEquals(0.85f, h.state.spec.breath, 1e-4f)
    }

    @Test
    fun `bright night maps to coolest candle`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetNight(true))
        h.dispatch(LampglowEvent.SetAmbient(1f))
        assertEquals(0f, h.state.spec.warmth, 1e-4f)
        assertEquals(2200, h.state.spec.tempK)
        assertEquals(1.0f, h.state.spec.breath, 1e-4f)
    }

    @Test
    fun `ambient level out of range is clamped both sides`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetAmbient(1.7f))
        assertEquals(0f, h.state.spec.warmth, 1e-4f)
        h.dispatch(LampglowEvent.SetAmbient(-0.3f))
        assertEquals(1f, h.state.spec.warmth, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(LampglowMark.CLAMPED, h.lastMark)
        assertEquals(LampglowStage.Degraded, h.stage)
    }

    @Test
    fun `night temp is quantized down to hundred step`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetNight(true))
        h.dispatch(LampglowEvent.SetAmbient(0.667f))
        assertEquals(2800, h.state.spec.tempK)
        assertEquals(1, h.stats.quantizedCount)
        assertEquals(LampglowMark.QUANTIZED, h.lastMark)
        assertEquals(LampglowStage.Degraded, h.stage)
    }

    @Test
    fun `identical consecutive ambient is idempotent`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetAmbient(0.5f))
        h.dispatch(LampglowEvent.SetAmbient(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(LampglowMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `switching to day resets temp and breath`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetNight(true))
        h.dispatch(LampglowEvent.SetAmbient(0.2f))
        h.dispatch(LampglowEvent.SetNight(false))
        assertEquals(6500, h.state.spec.tempK)
        assertEquals(1.0f, h.state.spec.breath, 1e-4f)
        assertEquals(LampglowMark.RESET, h.lastMark)
    }

    @Test
    fun `non finite ambient enters failed with reason`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetAmbient(Float.POSITIVE_INFINITY))
        assertEquals(LampglowStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetNight(true))
        h.dispatch(LampglowEvent.SetAmbient(0.3f))
        h.dispatch(LampglowEvent.Reset)
        assertEquals(LampglowStage.Empty, h.stage)
        assertFalse(h.state.nightMode)
        assertEquals(6500, h.state.spec.tempK)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetAmbient(0.5f))
        h.dispatch(LampglowEvent.SetAmbient(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = LampglowStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `night toggle before ambient stays empty`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetNight(true))
        assertEquals(LampglowStage.Empty, h.stage)
        assertTrue(h.state.nightMode)
    }

    @Test
    fun `mid night level maps breath between band`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetNight(true))
        h.dispatch(LampglowEvent.SetAmbient(0.5f))
        assertEquals(3200, h.state.spec.tempK)
        assertEquals(0.925f, h.state.spec.breath, 1e-4f)
    }

    @Test
    fun `event after failed is rejected`() {
        val h = LampglowHost()
        h.dispatch(LampglowEvent.SetAmbient(Float.NaN))
        h.dispatch(LampglowEvent.SetNight(true))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(LampglowMark.REJECTED, h.lastMark)
    }
}
