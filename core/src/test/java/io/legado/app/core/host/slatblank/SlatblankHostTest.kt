package io.legado.app.core.host.slatblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态排查单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SlatblankHostTest {

    private fun hostInspected(count: Int, width: Int, cords: Int, nowMs: Long = 1000L): SlatblankHost {
        val h = SlatblankHost()
        h.dispatch(SlatblankEvent.Inspect(count, width, cords, nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with blank face`() {
        val h = SlatblankHost()
        assertEquals(SlatblankStage.Empty, h.stage)
        assertTrue(h.state.messageKey.isEmpty())
        assertFalse(h.state.actionable)
    }

    @Test
    fun `zero count lands count zero empty case`() {
        val h = hostInspected(count = 0, width = 10, cords = 2)
        assertEquals(SlatblankStage.Empty, h.stage)
        assertEquals(BlankCase.COUNT_ZERO, h.state.case)
        assertEquals("slatblank.count_zero", h.state.messageKey)
        assertEquals("slatblank.advice.add_count", h.state.adviceKey)
        assertTrue(h.state.actionable)
        assertEquals(1, h.stats.placeholderCount)
    }

    @Test
    fun `non positive width lands width invalid empty case`() {
        val h = hostInspected(count = 3, width = 0, cords = 2)
        assertEquals(SlatblankStage.Empty, h.stage)
        assertEquals(BlankCase.WIDTH_INVALID, h.state.case)
        assertEquals("slatblank.width_invalid", h.state.messageKey)
        assertEquals("slatblank.advice.check_width", h.state.adviceKey)
        assertFalse(h.state.actionable)
    }

    @Test
    fun `zero cords lands cord zero empty case`() {
        val h = hostInspected(count = 3, width = 10, cords = 0)
        assertEquals(SlatblankStage.Empty, h.stage)
        assertEquals(BlankCase.CORD_ZERO, h.state.case)
        assertEquals("slatblank.cord_zero", h.state.messageKey)
        assertEquals("slatblank.advice.add_cord", h.state.adviceKey)
        assertTrue(h.state.actionable)
    }

    @Test
    fun `negative count fails invalid`() {
        val h = hostInspected(count = -1, width = 10, cords = 2)
        assertEquals(SlatblankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails invalid`() {
        val h = hostInspected(count = 3, width = -2, cords = 2)
        assertEquals(SlatblankStage.Failed, h.stage)
        assertEquals("negative-value", h.lastHint)
    }

    @Test
    fun `negative cords fails invalid`() {
        val h = hostInspected(count = 3, width = 10, cords = -3)
        assertEquals(SlatblankStage.Failed, h.stage)
    }

    @Test
    fun `negative now ms fails invalid`() {
        val h = hostInspected(count = 3, width = 10, cords = 2, nowMs = -1L)
        assertEquals(SlatblankStage.Failed, h.stage)
        assertEquals("negative-time", h.lastHint)
    }

    @Test
    fun `valid bundle lands ready`() {
        val h = hostInspected(count = 5, width = 10, cords = 2)
        assertEquals(SlatblankStage.Ready, h.stage)
        assertEquals(BlankCase.NONE, h.state.case)
        assertEquals("slatblank.ready", h.state.messageKey)
        assertEquals("slatblank.advice.none", h.state.adviceKey)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `width above max lands degraded split advice`() {
        val h = hostInspected(count = 5, width = 9999, cords = 2)
        assertEquals(SlatblankStage.Degraded, h.stage)
        assertEquals("slatblank.width_too_wide", h.state.messageKey)
        assertEquals("slatblank.advice.split_bundle", h.state.adviceKey)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `count zero takes precedence over width and cord zero`() {
        val h = hostInspected(count = 0, width = 0, cords = 0)
        assertEquals(BlankCase.COUNT_ZERO, h.state.case)
    }

    @Test
    fun `width invalid takes precedence over cord zero`() {
        val h = hostInspected(count = 2, width = 0, cords = 0)
        assertEquals(BlankCase.WIDTH_INVALID, h.state.case)
    }

    @Test
    fun `reset returns to blank sentinel`() {
        val h = hostInspected(count = 0, width = 10, cords = 2)
        h.dispatch(SlatblankEvent.Reset)
        assertEquals(SlatblankStage.Empty, h.stage)
        assertTrue(h.state.messageKey.isEmpty())
    }

    @Test
    fun `failed face carries invalid copy key`() {
        val h = hostInspected(count = -1, width = 10, cords = 2)
        assertEquals("slatblank.invalid", h.state.messageKey)
        assertEquals("slatblank.advice.recheck", h.state.adviceKey)
        assertFalse(h.state.actionable)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostInspected(count = 5, width = 9999, cords = 2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["degradedCount"])
        val emptySnap = SlatblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `ready batch keeps plain hint empty`() {
        val h = hostInspected(count = 5, width = 10, cords = 2)
        assertEquals(SlatblankMark.READY, h.lastMark)
        assertTrue(h.lastHint.isEmpty())
    }
}
