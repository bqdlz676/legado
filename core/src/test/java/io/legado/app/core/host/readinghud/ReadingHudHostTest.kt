package io.legado.app.core.host.readinghud

import io.legado.app.core.host.readinghud.HudEvent
import io.legado.app.core.host.readinghud.HudMark
import io.legado.app.core.host.readinghud.HudStage
import io.legado.app.core.host.readinghud.ReadingHudHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读 HUD 状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class ReadingHudHostTest {

    private fun host() = ReadingHudHost()

    @Test
    fun `update valid page lands ready`() {
        val h = host()
        h.dispatch(HudEvent.Update(2, 10))
        assertEquals(HudStage.Ready, h.stage)
        assertEquals(2, h.state.info.page)
        assertEquals(10, h.state.info.totalPages)
    }

    @Test
    fun `update page below one clamped to one`() {
        val h = host()
        h.dispatch(HudEvent.Update(0, 10))
        assertEquals(1, h.state.info.page)
        assertEquals(HudMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `update page above total clamped to total`() {
        val h = host()
        h.dispatch(HudEvent.Update(99, 10))
        assertEquals(10, h.state.info.page)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `update total pages non positive lands empty`() {
        val h = host()
        h.dispatch(HudEvent.Update(1, 0))
        assertEquals(HudStage.Empty, h.stage)
        assertEquals(HudMark.EMPTY, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `percent truncated to two decimals`() {
        val h = host()
        h.dispatch(HudEvent.Update(1, 3))
        assertEquals(0.33f, h.state.info.percent, 0.0001f)
        h.dispatch(HudEvent.Update(2, 3))
        assertEquals(0.66f, h.state.info.percent, 0.0001f)
    }

    @Test
    fun `battery in range accepted`() {
        val h = host()
        h.dispatch(HudEvent.Battery(80))
        assertEquals(80, h.state.info.battery)
        assertEquals(HudMark.PLAIN, h.lastMark)
    }

    @Test
    fun `battery above hundred clamped`() {
        val h = host()
        h.dispatch(HudEvent.Battery(120))
        assertEquals(100, h.state.info.battery)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `battery low switches style to auto low battery`() {
        val h = host()
        // 前置：先上报页码使 totalPages>0；否则 `recomputeStage` 以 Empty 优先于 Degraded 遮罩低电降级（ReadingHudHost.kt recomputeStage）。
        h.dispatch(HudEvent.Update(1, 1))
        h.dispatch(HudEvent.Battery(12))
        assertEquals("LOW_BATTERY", h.state.style)
        assertEquals(1, h.stats.autoLowCount)
        assertEquals(HudStage.Degraded, h.stage)
    }

    @Test
    fun `set style full accepted`() {
        val h = host()
        h.dispatch(HudEvent.SetStyle("FULL"))
        assertEquals("FULL", h.state.style)
        assertEquals(HudMark.PLAIN, h.lastMark)
    }

    @Test
    fun `set style invalid falls back to minimal and counts invalid`() {
        val h = host()
        h.dispatch(HudEvent.SetStyle("BOLD"))
        assertEquals("MINIMAL", h.state.style)
        assertEquals(HudMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `toggle flips visibility`() {
        val h = host()
        assertTrue(h.state.visible)
        h.dispatch(HudEvent.Toggle)
        assertFalse(h.state.visible)
    }

    @Test
    fun `toggle ignored while in low battery style`() {
        val h = host()
        h.dispatch(HudEvent.Battery(10))
        h.dispatch(HudEvent.Toggle)
        assertTrue(h.state.visible)
        assertEquals(HudMark.IGNORED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `clock text injected and preserved`() {
        val h = host()
        h.dispatch(HudEvent.Clock("22:30"))
        assertEquals("22:30", h.state.info.clockText)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = host()
        h.dispatch(HudEvent.Update(3, 12))
        h.dispatch(HudEvent.Reset)
        assertEquals(HudStage.Empty, h.stage)
        assertEquals(0, h.state.info.totalPages)
        assertEquals("MINIMAL", h.state.style)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(HudEvent.Battery(120))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(0, snap["autoLowCount"])
        assertEquals(0, snap["invalidCount"])
    }

    // 主路径：更新页码 + 设样式两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        h.dispatch(HudEvent.Update(2, 10))
        h.dispatch(HudEvent.SetStyle("FULL"))
        assertEquals(2, h.stats.successCount)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = host()
        h.dispatch(HudEvent.Update(2, 10))
        h.dispatch(HudEvent.Battery(80))
        h.dispatch(HudEvent.Clock("22:30"))
        assertEquals(3, h.stats.eventTotal)
    }
}
