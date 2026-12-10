package io.legado.app.core.host.flingstop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 停止帧表单测：逐条对照派单判据，断言均为具体值。
 * 全程整数运算，帧间隔固定 16ms，nowMs 由入参携带。
 */
class FlingstopHostTest {

    @Test
    fun `fresh host starts empty with zero baseline`() {
        val h = FlingstopHost()
        assertTrue(h.state is StopHostState.Empty)
        assertEquals(StopSpec.STOP_FRAME_ZERO, h.state.snapshot().stopFrame)
    }

    @Test
    fun `fast decay stops inside table at exact frame four`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 100, nowMs = 21L))
        val s = h.state.snapshot()
        assertTrue(h.state is StopHostState.Ready)
        assertEquals(4, s.stopFrame)
        assertTrue(s.stopped)
        assertEquals(StopSpec.FRAME_COUNT, s.frames.size)
    }

    @Test
    fun `first frame delta matches sixteen millisecond integer step`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 800, nowMs = 22L))
        val first = h.state.snapshot().frames.first()
        assertEquals(1, first.frameIndex)
        assertEquals(1000, first.velocityPxS)
        assertEquals(16, first.deltaPx)
    }

    @Test
    fun `next frame velocity retains eighty percent per frame`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 800, nowMs = 23L))
        val second = h.state.snapshot().frames[1]
        assertEquals(800, second.velocityPxS)
        assertEquals(12, second.deltaPx)
    }

    @Test
    fun `slow decay runs out of table and marks none stop frame`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 800, nowMs = 24L))
        val s = h.state.snapshot()
        assertTrue(h.state is StopHostState.Degraded)
        assertEquals(StopSpec.STOP_FRAME_NONE, s.stopFrame)
        assertFalse(s.stopped)
        assertEquals(StopMark.OUT_OF_TABLE, h.mark)
    }

    @Test
    fun `zero velocity is stopped before first frame`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 0, friction = 800, nowMs = 25L))
        val s = h.state.snapshot()
        assertEquals(StopSpec.STOP_FRAME_ZERO, s.stopFrame)
        assertTrue(s.stopped)
        assertTrue(s.frames.all { it.deltaPx == 0 && it.velocityPxS == 0 })
    }

    @Test
    fun `zero retain stops after first frame`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 0, nowMs = 26L))
        val s = h.state.snapshot()
        assertEquals(1, s.stopFrame)
        assertTrue(s.stopped)
        assertEquals(0, s.frames[1].velocityPxS)
    }

    @Test
    fun `full retain never decays and leaves table`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 1000, nowMs = 27L))
        assertTrue(h.state is StopHostState.Degraded)
        assertEquals(StopSpec.STOP_FRAME_NONE, h.state.snapshot().stopFrame)
    }

    @Test
    fun `friction below lower bound clamps to zero retain`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = -10, nowMs = 28L))
        val s = h.state.snapshot()
        assertTrue(h.state is StopHostState.Degraded)
        assertEquals(0, s.friction)
        assertEquals(1, s.stopFrame)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `friction above upper bound clamps to full retain`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 1500, nowMs = 29L))
        val s = h.state.snapshot()
        assertTrue(h.state is StopHostState.Degraded)
        assertEquals(1000, s.friction)
        assertEquals(StopSpec.STOP_FRAME_NONE, s.stopFrame)
    }

    @Test
    fun `negative velocity keeps signed deltas`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = -1000, friction = 100, nowMs = 30L))
        val s = h.state.snapshot()
        assertEquals(-16, s.frames.first().deltaPx)
        assertEquals(4, s.stopFrame)
        assertTrue(s.frames.all { it.deltaPx <= 0 })
    }

    @Test
    fun `velocity beyond overflow guard enters failed`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = StopSpec.MAX_VELOCITY + 1, friction = 800, nowMs = 31L))
        assertTrue(h.state is StopHostState.Failed)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 100, nowMs = 32L))
        h.dispatch(StopEvent.Reset)
        assertTrue(h.state is StopHostState.Empty)
        assertEquals(StopSpec.STOP_FRAME_ZERO, h.state.snapshot().stopFrame)
    }

    @Test
    fun `stats snapshot carries five stable keys`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 100, nowMs = 33L))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["planCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `负速越界判失败速度恰上限合法容差一帧不停静止系数钳制降级`() {
        val overNeg = FlingstopHost()
        overNeg.dispatch(StopEvent.Plan(velocityPxS = -1_000_001, friction = 800, nowMs = 1L))
        assertTrue(overNeg.state is StopHostState.Failed)

        val atLimit = FlingstopHost()
        atLimit.dispatch(StopEvent.Plan(velocityPxS = StopSpec.MAX_VELOCITY, friction = 1000, nowMs = 1L))
        assertTrue(atLimit.state !is StopHostState.Failed)

        val epsilon = FlingstopHost()
        epsilon.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 1, nowMs = 1L))
        val es = epsilon.state.snapshot()
        assertEquals(1, es.frames[1].velocityPxS)
        assertEquals(2, es.stopFrame)
        assertTrue(es.stopped)

        val stillClamped = FlingstopHost()
        stillClamped.dispatch(StopEvent.Plan(velocityPxS = 0, friction = -10, nowMs = 1L))
        assertTrue(stillClamped.state is StopHostState.Degraded)
        assertEquals(1, stillClamped.stats.clampedCount)
    }

    @Test
    fun `综合批次各计数与复位保留统计`() {
        val h = FlingstopHost()
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 100, nowMs = 1L))
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = -10, nowMs = 2L))
        h.dispatch(StopEvent.Plan(velocityPxS = 1000, friction = 1000, nowMs = 3L))
        h.dispatch(StopEvent.Plan(velocityPxS = 0, friction = 800, nowMs = 4L))
        h.dispatch(StopEvent.Plan(velocityPxS = 1_000_001, friction = 800, nowMs = 5L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(2, s.degradedCount)
        assertEquals(4, s.planCount)

        h.dispatch(StopEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(2, h.stats.degradedCount)
        assertTrue(h.state is StopHostState.Empty)
    }

    private fun StopHostState.snapshot(): StopSnapshot = when (this) {
        is StopHostState.Ready -> snapshot
        is StopHostState.Degraded -> snapshot
        is StopHostState.Empty -> snapshot
        is StopHostState.Failed -> snapshot
    }
}
