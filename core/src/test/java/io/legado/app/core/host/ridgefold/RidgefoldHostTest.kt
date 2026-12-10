package io.legado.app.core.host.ridgefold

import io.legado.app.core.host.ridgefold.RidgeMark
import io.legado.app.core.host.ridgefold.RidgePoint
import io.legado.app.core.host.ridgefold.RidgeStage
import io.legado.app.core.host.ridgefold.RidgefoldEvent
import io.legado.app.core.host.ridgefold.RidgefoldHost
import io.legado.app.core.host.ridgefold.RidgefoldStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 山脊折线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RidgefoldHostTest {

    private fun hostWithPoints(vararg points: RidgePoint): RidgefoldHost {
        val h = RidgefoldHost()
        h.dispatch(RidgefoldEvent.DataReady(points.toList()))
        return h
    }

    @Test
    fun `fresh host starts empty with zero tilt and empty projection`() {
        val h = RidgefoldHost()
        assertEquals(RidgeStage.Empty, h.stage)
        assertEquals(0f, h.state.viewTilt, 1e-4f)
        assertTrue(h.state.projected.isEmpty())
    }

    @Test
    fun `two clean points land ready and are kept in order`() {
        val h = hostWithPoints(RidgePoint(0.2f, 0.4f), RidgePoint(0.8f, 0.9f))
        assertEquals(RidgeStage.Ready, h.stage)
        assertEquals(2, h.state.points.size)
        assertEquals(0.2f, h.state.points[0].x, 1e-4f)
        assertEquals(0.9f, h.state.points[1].height, 1e-4f)
    }

    @Test
    fun `x clamps to zero one range and counts clamped`() {
        val h = hostWithPoints(RidgePoint(-0.4f, 0.5f), RidgePoint(1.6f, 0.7f))
        assertEquals(0f, h.state.points[0].x, 1e-4f)
        assertEquals(1f, h.state.points[1].x, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RidgeStage.Degraded, h.stage)
    }

    @Test
    fun `negative height falls back to zero and counts invalid`() {
        val h = hostWithPoints(RidgePoint(0.2f, -0.5f), RidgePoint(0.7f, 0.6f))
        assertEquals(0f, h.state.points[0].height, 1e-4f)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RidgeMark.INVALID, h.lastMark)
    }

    @Test
    fun `duplicate x keeps taller point and counts deduped`() {
        val h = hostWithPoints(RidgePoint(0.2f, 0.3f), RidgePoint(0.2f, 0.8f))
        assertEquals(1, h.state.points.size)
        assertEquals(0.8f, h.state.points[0].height, 1e-4f)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(RidgeMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `tilt clamps to zero one range both sides`() {
        val h = hostWithPoints(RidgePoint(0.2f, 0.5f), RidgePoint(0.8f, 0.7f))
        h.dispatch(RidgefoldEvent.SetTilt(1.6f))
        assertEquals(1f, h.state.viewTilt, 1e-4f)
        h.dispatch(RidgefoldEvent.SetTilt(-0.3f))
        assertEquals(0f, h.state.viewTilt, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `project at frontal view keeps raw heights`() {
        val h = hostWithPoints(RidgePoint(0.2f, 0.4f), RidgePoint(0.8f, 0.9f))
        h.dispatch(RidgefoldEvent.Project)
        assertEquals(2, h.state.projected.size)
        assertEquals(0.4f, h.state.projected[0], 1e-4f)
        assertEquals(0.9f, h.state.projected[1], 1e-4f)
    }

    @Test
    fun `project at side view applies tilt falloff`() {
        val h = hostWithPoints(RidgePoint(0.2f, 1f), RidgePoint(0.8f, 0.5f))
        h.dispatch(RidgefoldEvent.SetTilt(1f))
        h.dispatch(RidgefoldEvent.Project)
        assertEquals(0.4f, h.state.projected[0], 1e-4f)
        assertEquals(0.2f, h.state.projected[1], 1e-4f)
    }

    @Test
    fun `project with one point yields empty projection and counts too few`() {
        val h = hostWithPoints(RidgePoint(0.2f, 0.5f))
        h.dispatch(RidgefoldEvent.Project)
        assertTrue(h.state.projected.isEmpty())
        assertEquals(1, h.stats.tooFewCount)
        assertEquals(RidgeMark.TOO_FEW, h.lastMark)
    }

    @Test
    fun `projected height above one is clamped and counts clamped`() {
        val h = hostWithPoints(RidgePoint(0.2f, 1.5f), RidgePoint(0.8f, 0.6f))
        h.dispatch(RidgefoldEvent.Project)
        assertEquals(1f, h.state.projected[0], 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithPoints(RidgePoint(0.2f, 0.5f), RidgePoint(0.8f, 0.7f))
        h.dispatch(RidgefoldEvent.Reset)
        assertEquals(RidgeStage.Empty, h.stage)
        assertTrue(h.state.points.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite point enters failed and later events are rejected`() {
        val h = RidgefoldHost()
        h.dispatch(RidgefoldEvent.DataReady(listOf(RidgePoint(Float.NaN, 0.5f))))
        assertEquals(RidgeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(RidgefoldEvent.SetTilt(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RidgeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `tilt chosen before data ready survives data load`() {
        val h = RidgefoldHost()
        h.dispatch(RidgefoldEvent.SetTilt(0.8f))
        h.dispatch(RidgefoldEvent.DataReady(listOf(RidgePoint(0.2f, 1f), RidgePoint(0.8f, 0.4f))))
        assertEquals(0.8f, h.state.viewTilt, 1e-4f)
    }

    @Test
    fun `data ready clears stale projection from previous load`() {
        val first = hostWithPoints(RidgePoint(0.2f, 0.5f), RidgePoint(0.8f, 0.7f))
        first.dispatch(RidgefoldEvent.Project)
        assertEquals(2, first.state.projected.size)
        first.dispatch(RidgefoldEvent.DataReady(listOf(RidgePoint(0.3f, 0.6f), RidgePoint(0.9f, 0.2f))))
        assertTrue(first.state.projected.isEmpty())
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithPoints(RidgePoint(-0.4f, -0.5f), RidgePoint(0.2f, 0.8f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = RidgefoldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `x endpoints zero and one stay unclamped`() {
        val h = hostWithPoints(RidgePoint(0f, 0.4f), RidgePoint(1f, 0.9f))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(RidgeMark.PLAIN, h.lastMark)
        assertEquals(RidgeStage.Ready, h.stage)
        assertEquals(2, h.state.points.size)
    }

    @Test
    fun `projected height one sits on upper bound without clamp`() {
        val h = hostWithPoints(RidgePoint(0.2f, 1f), RidgePoint(0.8f, 0.5f))
        h.dispatch(RidgefoldEvent.Project)
        assertEquals(1f, h.state.projected[0], 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
