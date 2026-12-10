package io.legado.app.core.host.readingcortile

import io.legado.app.core.host.readingcortile.ReadingcortileEvent
import io.legado.app.core.host.readingcortile.ReadingcortileHost
import io.legado.app.core.host.readingcortile.ReadingcortileMark
import io.legado.app.core.host.readingcortile.ReadingcortileStage
import io.legado.app.core.host.readingcortile.ReadingcortileStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读内院状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcortileHostTest {

    @Test
    fun `fresh host is empty with zero suitability`() {
        val h = ReadingcortileHost()
        assertEquals(ReadingcortileStage.Empty, h.stage)
        assertEquals(0f, h.state.suitability, 1e-6f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `set sky in range lands ready`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.6f))
        assertEquals(ReadingcortileStage.Ready, h.stage)
        assertEquals(0.6f, h.state.spec.openSkyRatio, 1e-6f)
    }

    @Test
    fun `suitability high at full sky and shallow arcade`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(1f))
        h.dispatch(ReadingcortileEvent.SetArcade(200f))
        assertEquals(0.9333333f, h.state.suitability, 1e-6f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `suitability blends half sky and half arcade`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.5f))
        h.dispatch(ReadingcortileEvent.SetArcade(600f))
        assertEquals(0.5f, h.state.suitability, 1e-6f)
    }

    @Test
    fun `suitability floors at no sky and deep arcade`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0f))
        h.dispatch(ReadingcortileEvent.SetArcade(1200f))
        assertEquals(0f, h.state.suitability, 1e-6f)
    }

    @Test
    fun `sky below min clamp to zero`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(-0.1f))
        assertEquals(0f, h.state.spec.openSkyRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcortileMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcortileStage.Degraded, h.stage)
    }

    @Test
    fun `sky above max clamp to one`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(1.2f))
        assertEquals(1f, h.state.spec.openSkyRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `arcade below min clamp to two hundred`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.6f))
        h.dispatch(ReadingcortileEvent.SetArcade(100f))
        assertEquals(200f, h.state.spec.arcadeDepthDp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcortileStage.Degraded, h.stage)
    }

    @Test
    fun `arcade above max clamp to twelve hundred`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.6f))
        h.dispatch(ReadingcortileEvent.SetArcade(1500f))
        assertEquals(1200f, h.state.spec.arcadeDepthDp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sky below fifteen hundredths marks damp`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.14f))
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingcortileMark.DAMP, h.lastMark)
        assertEquals(ReadingcortileStage.Degraded, h.stage)
    }

    @Test
    fun `sky exactly fifteen hundredths is not damp`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.15f))
        assertFalse(h.state.damp)
        assertEquals(0, h.stats.dampCount)
        assertEquals(ReadingcortileStage.Ready, h.stage)
    }

    @Test
    fun `arcade before sky is rejected`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetArcade(500f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcortileMark.REJECTED, h.lastMark)
        assertEquals(ReadingcortileStage.Empty, h.stage)
    }

    @Test
    fun `repeat same sky and arcade is idempotent`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.5f))
        h.dispatch(ReadingcortileEvent.SetArcade(600f))
        h.dispatch(ReadingcortileEvent.SetSky(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        h.dispatch(ReadingcortileEvent.SetArcade(600f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite sky lands failed and later events rejected`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(Float.NaN))
        assertEquals(ReadingcortileStage.Failed, h.stage)
        assertEquals(ReadingcortileMark.INVALID, h.lastMark)
        h.dispatch(ReadingcortileEvent.SetSky(0.5f))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.5f))
        h.dispatch(ReadingcortileEvent.Reset)
        assertEquals(ReadingcortileStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.openSkyRatio, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ReadingcortileStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(0.6f))
        h.dispatch(ReadingcortileEvent.SetArcade(600f))
        assertEquals(2, h.stats.eventTotal)
    }

    // 边界：只设露天比、回廊深未设取下限 200，适宜度 = 1×0.6 + (1−200/1200)×0.4 ≈ 0.9333，不阴湿。
    @Test
    fun `sky only blends arcade lower bound part`() {
        val h = ReadingcortileHost()
        h.dispatch(ReadingcortileEvent.SetSky(1f))
        assertEquals(0.9333f, h.state.suitability, 1e-3f)
        assertFalse(h.state.damp)
    }
}
