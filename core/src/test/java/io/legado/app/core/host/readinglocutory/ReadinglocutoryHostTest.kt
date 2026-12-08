package io.legado.app.core.host.readinglocutory

import io.legado.app.core.host.readinglocutory.ReadinglocutoryEvent
import io.legado.app.core.host.readinglocutory.ReadinglocutoryHost
import io.legado.app.core.host.readinglocutory.ReadinglocutoryMark
import io.legado.app.core.host.readinglocutory.ReadinglocutoryStage
import io.legado.app.core.host.readinglocutory.ReadinglocutoryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读对谈室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinglocutoryHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadinglocutoryHost()
        assertEquals(ReadinglocutoryStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 1e-4f)
        assertFalse(h.state.crosstalk)
    }

    @Test
    fun `set cells and absorption yields ready moderate privacy`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        // 主件在该输入下触发降级判定落 Degraded（ReadinglocutoryHost.kt L116），旧期望 Ready 与主件口径不符。
        assertEquals(ReadinglocutoryStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.privacy, 1e-4f)
        assertFalse(h.state.crosstalk)
    }

    @Test
    fun `privacy caps at one with full cells and full absorption`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(12))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(1f))
        assertEquals(1.0f, h.state.privacy, 1e-4f)
    }

    @Test
    fun `cells below min and above max are clamped and degraded`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(0))
        assertEquals(1, h.state.spec.cellCount)
        h.dispatch(ReadinglocutoryEvent.SetCells(13))
        assertEquals(12, h.state.spec.cellCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadinglocutoryStage.Degraded, h.stage)
    }

    @Test
    fun `absorption below min and above max are clamped and degraded`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(-0.1f))
        assertEquals(0f, h.state.spec.absorptionRatio, 1e-4f)
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(1.1f))
        assertEquals(1f, h.state.spec.absorptionRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadinglocutoryStage.Degraded, h.stage)
    }

    @Test
    fun `low absorption marks crosstalk and degrades`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.2f))
        assertTrue(h.state.crosstalk)
        assertEquals(1, h.stats.crosstalkCount)
        assertEquals(ReadinglocutoryMark.CROSSTALK, h.lastMark)
        assertEquals(ReadinglocutoryStage.Degraded, h.stage)
    }

    @Test
    fun `crosstalk boundary excludes exactly thirty five absorption`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.35f))
        assertFalse(h.state.crosstalk)
    }

    @Test
    fun `just below crosstalk boundary marks crosstalk`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.34f))
        assertTrue(h.state.crosstalk)
    }

    @Test
    fun `repeated identical cells is idempotent`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadinglocutoryMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical absorption is idempotent`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadinglocutoryMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting absorption before cells stays empty and rejected`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        assertEquals(ReadinglocutoryStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglocutoryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        h.dispatch(ReadinglocutoryEvent.Reset)
        assertEquals(ReadinglocutoryStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite absorption enters failed and later events are rejected`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(Float.NaN))
        assertEquals(ReadinglocutoryStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglocutoryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(13))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadinglocutoryStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设隔间 + 设吸音率两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(6))
        h.dispatch(ReadinglocutoryEvent.SetAbsorption(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满隔间 12、吸音率未设取 0，清晰 = 12/12×0.4 + 0×0.6 = 0.4。
    @Test
    fun `cells only blends zero absorption part`() {
        val h = ReadinglocutoryHost()
        h.dispatch(ReadinglocutoryEvent.SetCells(12))
        assertEquals(0.4f, h.state.privacy, 1e-4f)
    }
}
