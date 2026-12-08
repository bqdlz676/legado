package io.legado.app.core.host.batstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蝠列间距排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BatstepHostTest {

    private fun host() = BatstepHost()

    private fun adjust(h: BatstepHost, bats: Int, pitch: Int, frame: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Adjust(batCount = bats, pitch = pitch, frameWidth = frame, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero layout`() {
        val h = host()
        assertEquals(0, h.state.occupiedWidth)
        assertEquals(0, h.state.remainder)
        assertFalse(h.state.needSymmetric)
        assertFalse(h.state.overflow)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `fits frame with leftover needs symmetric margin`() {
        val h = host()
        adjust(h, 3, 20, 100)
        assertEquals(60, h.state.occupiedWidth)
        assertEquals(40, h.state.remainder)
        assertEquals(20, h.state.sideMargin)
        assertTrue(h.state.needSymmetric)
        assertFalse(h.state.overflow)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `exact fit leaves no symmetric leftover`() {
        val h = host()
        adjust(h, 3, 20, 60)
        assertEquals(60, h.state.occupiedWidth)
        assertEquals(0, h.state.remainder)
        assertEquals(0, h.state.sideMargin)
        assertFalse(h.state.needSymmetric)
        assertFalse(h.state.overflow)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `occupied over frame degrades as overflow`() {
        val h = host()
        adjust(h, 5, 20, 60)
        assertEquals(100, h.state.occupiedWidth)
        assertEquals(0, h.state.remainder)
        assertEquals(0, h.state.sideMargin)
        assertFalse(h.state.needSymmetric)
        assertTrue(h.state.overflow)
        assertEquals(StepMark.OVERFLOW, h.lastMark)
        assertEquals("batstep-overflow", h.lastHint)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `odd leftover halves down to integer margin`() {
        val h = host()
        adjust(h, 5, 11, 100)
        assertEquals(55, h.state.occupiedWidth)
        assertEquals(45, h.state.remainder)
        assertEquals(22, h.state.sideMargin)
        assertTrue(h.state.needSymmetric)
    }

    @Test
    fun `zero bats lands empty with bat mark`() {
        val h = host()
        adjust(h, 0, 20, 100)
        assertEquals(StepMark.BAT_ZERO, h.lastMark)
        assertEquals("batstep-bat-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero pitch lands empty with pitch mark`() {
        val h = host()
        adjust(h, 3, 0, 100)
        assertEquals(StepMark.PITCH_ZERO, h.lastMark)
        assertEquals("batstep-pitch-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero frame lands empty with frame mark`() {
        val h = host()
        adjust(h, 3, 20, 0)
        assertEquals(StepMark.FRAME_ZERO, h.lastMark)
        assertEquals("batstep-frame-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative bat count fails`() {
        val h = host()
        adjust(h, -1, 20, 100)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("batstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative pitch fails`() {
        val h = host()
        adjust(h, 3, -1, 100)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative frame width fails`() {
        val h = host()
        adjust(h, 3, 20, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `occupied equal frame boundary stays ready`() {
        val h = host()
        adjust(h, 4, 15, 60)
        assertEquals(60, h.state.occupiedWidth)
        assertFalse(h.state.overflow)
        assertEquals(0, h.state.remainder)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `overflow counters accumulate across adjusts`() {
        val h = host()
        adjust(h, 5, 20, 60)
        adjust(h, 3, 20, 100)
        assertEquals(1, h.stats.overflowCount)
        assertEquals(8, h.stats.batTotal)
        assertEquals(160, h.stats.widthTotal)
    }

    @Test
    fun `reset clears layout and restores empty`() {
        val h = host()
        adjust(h, 3, 20, 100)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.state.occupiedWidth)
        assertEquals(0, h.state.sideMargin)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        adjust(h, 3, 20, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(3, snap["batTotal"])
        assertEquals(60, snap["widthTotal"])
        assertEquals(0, snap["overflowCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed adjust keeps previous valid layout`() {
        val h = host()
        adjust(h, 3, 20, 100)
        adjust(h, -3, 1, 1)
        assertEquals(60, h.state.occupiedWidth)
        assertEquals(3, h.state.batCount)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        adjust(h, 3, 20, 100)
        adjust(h, 4, 15, 60)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `ready event leaves empty hint and zero reason`() {
        val h = host()
        adjust(h, 3, 20, 100)
        assertEquals("", h.lastHint)
        assertEquals(0, h.reasonCode)
    }

    @Test
    fun `reset keeps accumulated counters`() {
        val h = host()
        adjust(h, 3, 20, 100)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.batTotal)
        assertEquals(60, h.stats.widthTotal)
        assertEquals(2, h.stats.eventTotal)
    }
}
