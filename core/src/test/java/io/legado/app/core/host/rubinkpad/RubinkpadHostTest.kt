package io.legado.app.core.host.rubinkpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** rubinkpad 拓包排布纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class RubinkpadHostTest {

    @Test
    fun `equal step and diameter lands ready`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 30, 300, 5, 1000L))
        assertEquals(RubinkpadStage.Ready, h.stage)
        assertEquals(PadKind.Even, h.state.kind)
        assertEquals(10, h.state.tapsPerRow)
        assertEquals(50, h.state.totalTaps)
        assertEquals(false, h.state.isOverlap)
        assertEquals(false, h.state.isGap)
    }

    @Test
    fun `short step overlaps and degrades`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 20, 300, 5, 1000L))
        assertEquals(RubinkpadStage.Degraded, h.stage)
        assertEquals(true, h.state.isOverlap)
        assertEquals(false, h.state.isGap)
        assertEquals(15, h.state.tapsPerRow)
        assertEquals(75, h.state.totalTaps)
        assertEquals(PadMark.OVERLAP, h.lastMark)
    }

    @Test
    fun `long step gaps and degrades`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 40, 300, 5, 1000L))
        assertEquals(RubinkpadStage.Degraded, h.stage)
        assertEquals(false, h.state.isOverlap)
        assertEquals(true, h.state.isGap)
        assertEquals(8, h.state.tapsPerRow)
        assertEquals(40, h.state.totalTaps)
        assertEquals(PadMark.GAP, h.lastMark)
    }

    @Test
    fun `step zero fails division guard`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 0, 300, 5, 1000L))
        assertEquals(RubinkpadStage.Failed, h.stage)
        assertEquals(PadMark.FAILED, h.lastMark)
    }

    @Test
    fun `negative diameter fails`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(-30, 30, 300, 5, 1000L))
        assertEquals(RubinkpadStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative row width fails`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 30, -1, 5, 1000L))
        assertEquals(RubinkpadStage.Failed, h.stage)
    }

    @Test
    fun `negative line count fails`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 30, 300, -2, 1000L))
        assertEquals(RubinkpadStage.Failed, h.stage)
    }

    @Test
    fun `zero row width yields empty`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 30, 0, 5, 1000L))
        assertEquals(RubinkpadStage.Empty, h.stage)
        assertEquals(PadKind.LineEmpty, h.state.kind)
        assertEquals("inkpad.empty.no_line", h.state.messageKey)
        assertEquals(0, h.state.totalTaps)
    }

    @Test
    fun `zero line count yields empty`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 30, 300, 0, 1000L))
        assertEquals(RubinkpadStage.Empty, h.stage)
        assertEquals(PadMark.LINE_EMPTY, h.lastMark)
        assertEquals(0, h.state.tapsPerRow)
    }

    @Test
    fun `ceil taps per row under exact multiple`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 30, 300, 3, 1000L))
        assertEquals(10, h.state.tapsPerRow)
        assertEquals(30, h.state.totalTaps)
    }

    @Test
    fun `ceil taps per row rounds leftover up`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 30, 299, 3, 1000L))
        assertEquals(10, h.state.tapsPerRow)
        assertEquals(30, h.state.totalTaps)
    }

    @Test
    fun `single line total equals taps per row`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 30, 300, 1, 1000L))
        assertEquals(10, h.state.tapsPerRow)
        assertEquals(10, h.state.totalTaps)
    }

    @Test
    fun `overlap suggestion concrete`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 20, 300, 5, 1000L))
        assertTrue(h.state.suggestion.startsWith("步长小于直径"))
    }

    @Test
    fun `gap suggestion concrete`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 40, 300, 5, 1000L))
        assertTrue(h.state.suggestion.startsWith("步长大于直径"))
    }

    @Test
    fun `reset returns to ready zeros`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 20, 300, 5, 1000L))
        h.dispatch(RubinkpadEvent.Reset)
        assertEquals(RubinkpadStage.Ready, h.stage)
        assertEquals(PadKind.Even, h.state.kind)
        assertEquals(0L, h.state.nowMs)
        assertEquals(0, h.state.totalTaps)
    }

    @Test
    fun `degraded stat increments and snapshot baseline zeros`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(30, 20, 300, 5, 1000L))
        assertEquals(1, h.stats.degradedCount)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertTrue(RubinkpadStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `failed host rejects following dispatch`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(-30, 30, 300, 5, 1000L))
        h.dispatch(RubinkpadEvent.Assess(30, 30, 300, 5, 2000L))
        assertEquals(RubinkpadStage.Failed, h.stage)
        assertEquals(PadMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `diameter zero fails as illegal`() {
        val h = RubinkpadHost()
        h.dispatch(RubinkpadEvent.Assess(0, 30, 300, 5, 1000L))
        assertEquals(RubinkpadStage.Failed, h.stage)
        assertEquals(PadMark.FAILED, h.lastMark)
    }
}
