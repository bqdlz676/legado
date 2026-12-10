package io.legado.app.core.host.pressblank

import io.legado.app.core.host.pressblank.PressblankHost
import io.legado.app.core.host.pressblank.PressblankMark
import io.legado.app.core.host.pressblank.PressblankStage
import io.legado.app.core.host.pressblank.PressblankZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 无命中装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 夹具可视区 1080 × 1920，页边带宽 24，上装饰带 80，下装饰带 60。
 */
class PressblankHostTest {

    private fun host() = PressblankHost()

    @Test
    fun `initial hint is empty`() {
        val h = host()
        assertEquals(PressblankZone.BLANK_BODY, h.state.zone)
        assertEquals("", h.state.copyKey)
        assertFalse(h.state.actionable)
        assertEquals(PressblankStage.Empty, h.stage)
    }

    @Test
    fun `body blank yields actionable hint`() {
        val h = host()
        h.probe(540, 960, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.BLANK_BODY, h.state.zone)
        assertEquals("pressblank.blank_body", h.state.copyKey)
        assertTrue(h.state.actionable)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(PressblankStage.Ready, h.stage)
    }

    @Test
    fun `left edge band hint`() {
        val h = host()
        h.probe(10, 960, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.EDGE_BAND, h.state.zone)
        assertEquals("pressblank.edge_band", h.state.copyKey)
        assertFalse(h.state.actionable)
    }

    @Test
    fun `right edge band hint`() {
        val h = host()
        h.probe(1070, 960, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.EDGE_BAND, h.state.zone)
    }

    @Test
    fun `top edge band hint`() {
        val h = host()
        h.probe(540, 10, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.EDGE_BAND, h.state.zone)
    }

    @Test
    fun `bottom edge band hint`() {
        val h = host()
        h.probe(540, 1910, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.EDGE_BAND, h.state.zone)
    }

    @Test
    fun `top decor band hint`() {
        val h = host()
        h.probe(540, 40, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.DECOR_BAND, h.state.zone)
        assertEquals("pressblank.decor_band", h.state.copyKey)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bottom decor band hint`() {
        val h = host()
        h.probe(540, 1880, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.DECOR_BAND, h.state.zone)
    }

    @Test
    fun `out of bounds left rejects`() {
        val h = host()
        h.probe(-1, 960, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.OUT_OF_BOUNDS, h.state.zone)
        assertEquals("pressblank.out_of_bounds", h.state.copyKey)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PressblankStage.Degraded, h.stage)
    }

    @Test
    fun `out of bounds bottom rejects`() {
        val h = host()
        h.probe(540, 1920, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.OUT_OF_BOUNDS, h.state.zone)
        assertEquals(PressblankMark.MISS, h.lastMark)
    }

    @Test
    fun `non positive size fails invalid`() {
        val h = host()
        h.probe(10, 10, 0, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PressblankStage.Failed, h.stage)
    }

    @Test
    fun `negative edge band fails invalid`() {
        val h = host()
        h.probe(10, 10, 1080, 1920, -1, 80, 60, 0L)
        assertEquals(PressblankMark.INVALID, h.lastMark)
        assertEquals(PressblankStage.Failed, h.stage)
    }

    @Test
    fun `negative probe time fails invalid`() {
        val h = host()
        h.probe(10, 10, 1080, 1920, 24, 80, 60, -1L)
        assertEquals(PressblankMark.INVALID, h.lastMark)
        assertEquals(PressblankStage.Failed, h.stage)
    }

    @Test
    fun `reset returns to empty hint`() {
        val h = host()
        h.probe(540, 960, 1080, 1920, 24, 80, 60, 0L)
        h.dispatch(io.legado.app.core.host.pressblank.PressblankEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals(PressblankStage.Empty, h.stage)
        // 主件 `onReset` 不清累计统计（PressblankHost.kt L123 finishedCount 仅随可执行探针 +1，复位保留）。
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `x at edge band boundary stays in body`() {
        val h = host()
        h.probe(24, 500, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.BLANK_BODY, h.state.zone)
        assertTrue(h.state.actionable)
    }

    @Test
    fun `y at decor top boundary stays in body`() {
        val h = host()
        h.probe(540, 80, 1080, 1920, 24, 80, 60, 0L)
        assertEquals(PressblankZone.BLANK_BODY, h.state.zone)
        assertTrue(h.state.actionable)
    }
}
