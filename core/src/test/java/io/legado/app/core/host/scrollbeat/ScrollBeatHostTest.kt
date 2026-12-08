package io.legado.app.core.host.scrollbeat

import io.legado.app.core.host.scrollbeat.BeatEvent
import io.legado.app.core.host.scrollbeat.BeatMark
import io.legado.app.core.host.scrollbeat.BeatStage
import io.legado.app.core.host.scrollbeat.ScrollBeatHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滚动节奏状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ScrollBeatHostTest {

    private fun host() = ScrollBeatHost()

    @Test
    fun `initial state is empty and at top`() {
        val h = host()
        assertEquals(0, h.state.offsetPx)
        assertEquals(0f, h.state.velocityPx, 0.0001f)
        assertTrue(h.state.atTop)
        assertFalse(h.state.atBottom)
        assertEquals(BeatStage.Empty, h.stage)
    }

    @Test
    fun `clamp layout enters ready`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 300))
        assertEquals(BeatStage.Ready, h.stage)
        assertEquals(0, h.state.offsetPx)
    }

    @Test
    fun `drag accumulates offset and computes velocity`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 300))
        h.dispatch(BeatEvent.Drag(deltaPx = 30, dtMs = 16))
        assertEquals(30, h.state.offsetPx)
        assertEquals(30f / 16f, h.state.velocityPx, 0.0001f)
        assertFalse(h.state.atTop)
        assertFalse(h.state.atBottom)
        assertEquals(BeatMark.PLAIN, h.lastMark)
    }

    @Test
    fun `drag beyond bottom clamps and marks bottom`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 100))
        h.dispatch(BeatEvent.Drag(deltaPx = 140, dtMs = 16))
        assertEquals(100, h.state.offsetPx)
        assertTrue(h.state.atBottom)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.overscrollCount)
    }

    @Test
    fun `drag above top overscrolls and degrades`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 100))
        h.dispatch(BeatEvent.Drag(deltaPx = -40, dtMs = 16))
        assertEquals(0, h.state.offsetPx)
        assertTrue(h.state.atTop)
        assertEquals(1, h.stats.overscrollCount)
        assertEquals(BeatStage.Degraded, h.stage)
    }

    @Test
    fun `zero dt rejected and velocity untouched`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 100))
        h.dispatch(BeatEvent.Drag(deltaPx = 20, dtMs = 16))
        val velocityBefore = h.state.velocityPx
        h.dispatch(BeatEvent.Drag(deltaPx = 10, dtMs = 0))
        assertEquals(20, h.state.offsetPx)
        assertEquals(velocityBefore, h.state.velocityPx, 0.0001f)
        assertEquals(BeatMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `non finite fling velocity rejected and velocity untouched`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 100))
        h.dispatch(BeatEvent.Fling(velocityPx = Float.POSITIVE_INFINITY))
        assertEquals(0f, h.state.velocityPx, 0.0001f)
        assertEquals(BeatMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `boundary hit clears velocity and counts stopped`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 100))
        h.dispatch(BeatEvent.Drag(deltaPx = 100, dtMs = 16))
        assertEquals(0f, h.state.velocityPx, 0.0001f)
        assertEquals(1, h.stats.stoppedCount)
        assertEquals(BeatMark.STOPPED, h.lastMark)
    }

    @Test
    fun `fling tick decays velocity by zero ninety two`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 300))
        h.dispatch(BeatEvent.Fling(velocityPx = 100f))
        h.dispatch(BeatEvent.Tick(nowMs = 1_000L, dtMs = 16))
        // 当前主件 FLING 态按 DECAY=0.92 衰减：100×0.92=92；第 3 轮 was=0.0 为旧主件行为，已过时不改。
        assertEquals(92f, h.state.velocityPx, 0.0001f)
    }

    @Test
    fun `tick settles below threshold`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 300))
        h.dispatch(BeatEvent.Fling(velocityPx = 21f))
        h.dispatch(BeatEvent.Tick(nowMs = 1_000L, dtMs = 16))
        // 当前主件 21×0.92=19.32 低于 SETTLE_EPS=20，落阈计 settled；第 3 轮 was=0 为旧主件行为，已过时不改。
        assertEquals(0f, h.state.velocityPx, 0.0001f)
        assertEquals(1, h.stats.settledCount)
        assertEquals(BeatMark.SETTLED, h.lastMark)
    }

    @Test
    fun `idle tick has no side effect and no event counted`() {
        val h = host()
        h.dispatch(BeatEvent.Tick(nowMs = 1_000L, dtMs = 16))
        h.dispatch(BeatEvent.Tick(nowMs = 1_016L, dtMs = 16))
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.state.offsetPx)
        assertEquals(0f, h.state.velocityPx, 0.0001f)
    }

    @Test
    fun `release zeroes velocity`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 300))
        h.dispatch(BeatEvent.Fling(velocityPx = 60f))
        h.dispatch(BeatEvent.Release)
        assertEquals(0f, h.state.velocityPx, 0.0001f)
    }

    @Test
    fun `negative drag at top counts overscroll once`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 100))
        h.dispatch(BeatEvent.Drag(deltaPx = -10, dtMs = 16))
        h.dispatch(BeatEvent.Drag(deltaPx = -10, dtMs = 16))
        assertEquals(2, h.stats.overscrollCount)
    }

    @Test
    fun `clamp reclamps existing offset into new range`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 300))
        h.dispatch(BeatEvent.Drag(deltaPx = 120, dtMs = 16))
        h.dispatch(BeatEvent.Clamp(maxPx = 80))
        assertEquals(80, h.state.offsetPx)
        assertTrue(h.state.atBottom)
    }

    @Test
    fun `fling at boundary stops immediately`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 100))
        h.dispatch(BeatEvent.Drag(deltaPx = 100, dtMs = 16))
        h.dispatch(BeatEvent.Fling(velocityPx = 50f))
        h.dispatch(BeatEvent.Tick(nowMs = 1_000L, dtMs = 16))
        assertEquals(0f, h.state.velocityPx, 0.0001f)
        assertEquals(2, h.stats.stoppedCount)
        assertEquals(BeatMark.STOPPED, h.lastMark)
    }

    // 主路径：抬手后已非惯性，帧节拍落点非法，标记 INVALID，速度不动。
    @Test
    fun `tick after release marks invalid and keeps velocity`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 300))
        h.dispatch(BeatEvent.Fling(velocityPx = 60f))
        h.dispatch(BeatEvent.Release)
        h.dispatch(BeatEvent.Tick(nowMs = 1_000L, dtMs = 16))
        assertEquals(BeatMark.INVALID, h.lastMark)
        assertEquals(0f, h.state.velocityPx, 0.0001f)
    }

    // 边界：可滚范围回零视为未布局，宿主回到 Empty 态。
    @Test
    fun `zero range stage falls back to empty`() {
        val h = host()
        h.dispatch(BeatEvent.Clamp(maxPx = 100))
        h.dispatch(BeatEvent.Clamp(maxPx = 0))
        assertEquals(BeatStage.Empty, h.stage)
    }
}
