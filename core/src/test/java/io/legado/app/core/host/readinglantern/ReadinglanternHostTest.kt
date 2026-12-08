package io.legado.app.core.host.readinglantern

import io.legado.app.core.host.readinglantern.ReadinglanternEvent
import io.legado.app.core.host.readinglantern.ReadinglanternHost
import io.legado.app.core.host.readinglantern.ReadinglanternMark
import io.legado.app.core.host.readinglantern.ReadinglanternStage
import io.legado.app.core.host.readinglantern.ReadinglanternStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读灯笼状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinglanternHostTest {

    @Test
    fun `fresh host starts empty with zero illuminance`() {
        val h = ReadinglanternHost()
        assertEquals(ReadinglanternStage.Empty, h.stage)
        assertEquals(0f, h.state.illuminance, 0.0001f)
        assertFalse(h.state.glaring)
    }

    @Test
    fun `moderate wick and shade land ready with computed illuminance`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        h.dispatch(ReadinglanternEvent.SetShade(0.5f))
        assertEquals(ReadinglanternStage.Ready, h.stage)
        assertEquals(0.25f, h.state.illuminance, 0.0001f)
        assertFalse(h.state.glaring)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `wick above five hundred clamps to max`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(800f))
        assertEquals(500f, h.state.spec.wickLumen, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wick below zero clamps to min`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(-40f))
        assertEquals(0f, h.state.spec.wickLumen, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shade above one clamps to max`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        h.dispatch(ReadinglanternEvent.SetShade(1.4f))
        assertEquals(1f, h.state.spec.shadeTransmittance, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shade below zero clamps to min`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        h.dispatch(ReadinglanternEvent.SetShade(-0.2f))
        assertEquals(0f, h.state.spec.shadeTransmittance, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bright strong lamp marks glaring and degrades`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(500f))
        h.dispatch(ReadinglanternEvent.SetShade(0.9f))
        assertEquals(0.9f, h.state.illuminance, 0.0001f)
        assertTrue(h.state.glaring)
        assertEquals(1, h.stats.glaringCount)
        assertEquals(ReadinglanternStage.Degraded, h.stage)
    }

    @Test
    fun `repeated wick event is idempotent`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        h.dispatch(ReadinglanternEvent.SetShade(0.5f))
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadinglanternMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated shade event is idempotent`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        h.dispatch(ReadinglanternEvent.SetShade(0.5f))
        val before = h.stats.successCount
        h.dispatch(ReadinglanternEvent.SetShade(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadinglanternMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        h.dispatch(ReadinglanternEvent.SetShade(0.5f))
        h.dispatch(ReadinglanternEvent.Reset)
        assertEquals(ReadinglanternStage.Empty, h.stage)
        assertEquals(0f, h.state.illuminance, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(800f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadinglanternStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `set shade before wick is rejected`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetShade(0.5f))
        assertEquals(ReadinglanternStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglanternMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite wick lands failed and rejected`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(Float.NaN))
        assertEquals(ReadinglanternStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        assertEquals(ReadinglanternStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `mild lamp is not glaring`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        h.dispatch(ReadinglanternEvent.SetShade(0.5f))
        assertEquals(0.25f, h.state.illuminance, 0.0001f)
        assertFalse(h.state.glaring)
        assertEquals(0, h.stats.glaringCount)
    }

    @Test
    fun `transmittance at point seven does not glare`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(500f))
        h.dispatch(ReadinglanternEvent.SetShade(0.7f))
        assertEquals(0.7f, h.state.illuminance, 0.0001f)
        assertFalse(h.state.glaring)
        assertEquals(0, h.stats.glaringCount)
    }

    @Test
    fun `illuminance exactly zero eight does not glare`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(400f))
        h.dispatch(ReadinglanternEvent.SetShade(1f))
        assertEquals(0.8f, h.state.illuminance, 0.0001f)
        assertFalse(h.state.glaring)
        assertEquals(0, h.stats.glaringCount)
    }

    // 主路径：设灯芯 + 设透光率两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(250f))
        h.dispatch(ReadinglanternEvent.SetShade(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设灯芯 500、透光率未设取 0，照度 = 500/500 × 0 = 0，不刺目。
    @Test
    fun `wick only blends zero shade part`() {
        val h = ReadinglanternHost()
        h.dispatch(ReadinglanternEvent.SetWick(500f))
        assertEquals(0f, h.state.illuminance, 0.0001f)
        assertFalse(h.state.glaring)
    }
}
