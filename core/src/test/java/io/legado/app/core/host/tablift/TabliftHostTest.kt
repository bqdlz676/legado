package io.legado.app.core.host.tablift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 按压抬起状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 全程整数口径：抬起上限 240、阴影上限 120、切换阈 500，数值直接钉死在断言里。
 */
class TabliftHostTest {

    private fun host() = TabliftHost()

    @Test
    fun `initial state is empty with neutral lift and full shadow`() {
        val h = host()
        assertEquals(TabliftStage.Empty, h.stage)
        assertEquals(0, h.state.progress)
        assertEquals(0, h.state.lift)
        assertEquals(120, h.state.shadowLen)
        assertFalse(h.state.toggled)
    }

    @Test
    fun `quarter press keeps plain and lifts sixty`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(250, 1L))
        assertEquals(TabliftStage.Ready, h.stage)
        assertEquals(60, h.state.lift)
        assertEquals(90, h.state.shadowLen)
        assertFalse(h.state.toggled)
        assertEquals(TabliftMark.PLAIN, h.lastMark)
    }

    @Test
    fun `half press crosses threshold and toggles`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(500, 1L))
        assertEquals(120, h.state.lift)
        assertEquals(60, h.state.shadowLen)
        assertTrue(h.state.toggled)
        assertEquals(TabliftMark.TOGGLED, h.lastMark)
        assertEquals(1, h.stats.toggleCount)
    }

    @Test
    fun `three quarter press lifts one eighty and shadow thirty`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(750, 1L))
        assertEquals(180, h.state.lift)
        assertEquals(30, h.state.shadowLen)
        assertTrue(h.state.toggled)
    }

    @Test
    fun `full press saturates lift and collapses shadow`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(1000, 1L))
        assertEquals(240, h.state.lift)
        assertEquals(0, h.state.shadowLen)
        assertTrue(h.state.toggled)
        assertEquals(TabliftMark.SATURATED, h.lastMark)
        assertEquals(TabliftStage.Degraded, h.stage)
        assertEquals(1, h.stats.saturatedCount)
    }

    @Test
    fun `zero press restores neutral geometry`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(400, 1L))
        h.dispatch(TabliftEvent.Press(0, 1L))
        assertEquals(0, h.state.lift)
        assertEquals(120, h.state.shadowLen)
        assertFalse(h.state.toggled)
    }

    @Test
    fun `negative progress fails with reason`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(-1, 1L))
        assertEquals(TabliftStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `progress above thousand fails`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(1001, 1L))
        assertEquals(TabliftStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed stage rejects later press events`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(-1, 1L))
        h.dispatch(TabliftEvent.Press(300, 1L))
        assertEquals(TabliftStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `release latches toggle after committed press`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(600, 1L))
        h.dispatch(TabliftEvent.Release(1L))
        assertEquals(0, h.state.lift)
        assertEquals(120, h.state.shadowLen)
        assertTrue(h.state.toggled)
        assertEquals(1, h.stats.releaseCount)
    }

    @Test
    fun `release keeps toggle false after plain press`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(300, 1L))
        h.dispatch(TabliftEvent.Release(1L))
        assertFalse(h.state.toggled)
        assertEquals(0, h.state.lift)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(800, 1L))
        h.dispatch(TabliftEvent.Reset)
        assertEquals(TabliftStage.Empty, h.stage)
        assertEquals(0, h.state.progress)
        assertFalse(h.state.toggled)
    }

    @Test
    fun `toggle count only grows past threshold`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(100, 1L))
        h.dispatch(TabliftEvent.Press(500, 1L))
        h.dispatch(TabliftEvent.Press(900, 1L))
        assertEquals(2, h.stats.toggleCount)
    }

    @Test
    fun `press count increments on accepted press only`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(200, 1L))
        h.dispatch(TabliftEvent.Press(200, 1L))
        h.dispatch(TabliftEvent.Press(1001, 1L))
        assertEquals(2, h.stats.pressCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(TabliftEvent.Press(500, 1L))
        h.dispatch(TabliftEvent.Release(1L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["toggleCount"])
        val emptySnap = TabliftStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
