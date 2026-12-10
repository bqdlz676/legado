package io.legado.app.core.host.mapzoom

import io.legado.app.core.host.mapzoom.MapZoomHost
import io.legado.app.core.host.mapzoom.MapZoomStats
import io.legado.app.core.host.mapzoom.ZoomEvent
import io.legado.app.core.host.mapzoom.ZoomMark
import io.legado.app.core.host.mapzoom.ZoomStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图缩放状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 浮点断言统一带 1e-4f 容差，禁裸 == 比 Float。
 */
class MapZoomHostTest {

    private val eps = 1e-4f

    private fun expectLevel(host: MapZoomHost, expected: Float) {
        assertEquals(expected, host.state.level, eps)
    }

    private fun hostAt(level: Float): MapZoomHost {
        val h = MapZoomHost()
        h.dispatch(ZoomEvent.ZoomTo(level))
        return h
    }

    @Test
    fun `initial state is empty sentinel`() {
        val h = MapZoomHost()
        assertEquals(ZoomStage.Empty, h.stage)
        expectLevel(h, 0f)
        assertFalse(h.state.dragging)
        assertFalse(h.state.labelVisible)
    }

    @Test
    fun `pinch scales level and lands ready`() {
        val h = MapZoomHost()
        h.dispatch(ZoomEvent.Pinch(2f))
        assertEquals(ZoomStage.Ready, h.stage)
        expectLevel(h, 2f)
        assertFalse(h.state.labelVisible)
    }

    @Test
    fun `pinch clamps above max and counts clamped`() {
        val h = hostAt(13f)
        h.dispatch(ZoomEvent.Pinch(2f))
        expectLevel(h, 20f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pinch clamps below min and counts clamped`() {
        val h = hostAt(2f)
        h.dispatch(ZoomEvent.Pinch(0.2f))
        expectLevel(h, 1f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `drag clamps focal into viewport and flags degraded`() {
        val h = hostAt(2f)
        h.dispatch(ZoomEvent.Drag(2f, -3f))
        assertEquals(1f, h.state.focalX, eps)
        assertEquals(0f, h.state.focalY, eps)
        assertEquals(ZoomStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.dragging)
    }

    @Test
    fun `label visible only at or above level five`() {
        val low = hostAt(3f)
        assertFalse(low.state.labelVisible)
        val boundary = hostAt(5f)
        assertTrue(boundary.state.labelVisible)
    }

    @Test
    fun `end snaps to nearest tier`() {
        val h = hostAt(6f)
        h.dispatch(ZoomEvent.End(0f))
        expectLevel(h, 5f)
        assertEquals(ZoomMark.SNAPPED, h.lastMark)
        assertEquals(1, h.stats.snappedCount)
    }

    @Test
    fun `end snap tie equidistant picks lower tier`() {
        // 1.5 与 1 / 2 等距，按判据①取小档 1。
        val h = hostAt(1.5f)
        h.dispatch(ZoomEvent.End(0f))
        expectLevel(h, 1f)
    }

    @Test
    fun `end under inertia threshold does not cross tier`() {
        val h = hostAt(3f)
        h.dispatch(ZoomEvent.End(0.1f))
        expectLevel(h, 3f)
    }

    @Test
    fun `inertia crosses at most two tiers`() {
        val h = hostAt(1f)
        h.dispatch(ZoomEvent.End(2f))
        // 档位 1 -> 2 -> 3，跨两档即止；不会一次甩到 5。
        expectLevel(h, 3f)
    }

    @Test
    fun `double tap advances one tier and sets focal`() {
        val h = hostAt(2f)
        h.dispatch(ZoomEvent.DoubleTap(0.3f, 0.7f))
        expectLevel(h, 3f)
        assertEquals(0.3f, h.state.focalX, eps)
        assertEquals(0.7f, h.state.focalY, eps)
    }

    @Test
    fun `non finite zoom to fails with reason`() {
        val h = MapZoomHost()
        h.dispatch(ZoomEvent.ZoomTo(Float.NaN))
        assertEquals(ZoomStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostAt(8f)
        h.dispatch(ZoomEvent.Drag(0.2f, 0.1f))
        h.dispatch(ZoomEvent.Reset)
        assertEquals(ZoomStage.Empty, h.stage)
        expectLevel(h, 0f)
        assertFalse(h.state.dragging)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostAt(2f)
        h.dispatch(ZoomEvent.Pinch(3f))
        h.dispatch(ZoomEvent.Drag(9f, 0f))
        h.dispatch(ZoomEvent.End(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["snappedCount"])
        val emptySnap = MapZoomStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `drag rejected under empty stage`() {
        val h = MapZoomHost()
        h.dispatch(ZoomEvent.Drag(0.2f, 0.1f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ZoomMark.INVALID, h.lastMark)
    }

    @Test
    fun `non positive pinch rejected and level kept`() {
        val h = hostAt(3f)
        h.dispatch(ZoomEvent.Pinch(0f))
        assertEquals(1, h.stats.rejectedCount)
        expectLevel(h, 3f)
    }

    @Test
    fun `reset keeps accumulated success tally`() {
        val h = hostAt(8f)
        h.dispatch(ZoomEvent.Reset)
        assertTrue(h.stats.successCount >= 1)
    }

    @Test
    fun `snapshot exposes stable six keys`() {
        val snap = MapZoomHost().stats.snapshot()
        assertEquals(6, snap.size)
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("snappedCount"))
    }

    @Test
    fun `positiveInf pinch fails and keeps finite level`() {
        val h = MapZoomHost()
        h.dispatch(ZoomEvent.Pinch(Float.POSITIVE_INFINITY))
        assertEquals(ZoomStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.level.isFinite())
        assertFalse(h.state.level.isNaN())
    }

    @Test
    fun `negativeInf drag rejected keeps focal finite`() {
        val h = hostAt(2f)
        h.dispatch(ZoomEvent.Drag(Float.NEGATIVE_INFINITY, 0f))
        assertEquals(ZoomStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertTrue(h.state.focalX.isFinite())
        assertTrue(h.state.focalY.isFinite())
    }

    @Test
    fun `non finite pinch fails with reason`() {
        val h = MapZoomHost()
        h.dispatch(ZoomEvent.Pinch(Float.NaN))
        assertEquals(ZoomStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `double tap at top tier stays at top`() {
        val h = hostAt(20f)
        h.dispatch(ZoomEvent.DoubleTap(0.5f, 0.5f))
        expectLevel(h, 20f)
    }
}
