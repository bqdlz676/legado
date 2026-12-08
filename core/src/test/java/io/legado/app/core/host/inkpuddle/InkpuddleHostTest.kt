package io.legado.app.core.host.inkpuddle

import io.legado.app.core.host.inkpuddle.InkpuddleEvent
import io.legado.app.core.host.inkpuddle.InkpuddleHost
import io.legado.app.core.host.inkpuddle.InkpuddleMark
import io.legado.app.core.host.inkpuddle.InkpuddleStage
import io.legado.app.core.host.inkpuddle.InkpuddleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨洼状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpuddleHostTest {

    @Test
    fun `fresh host starts empty with zero radius`() {
        val h = InkpuddleHost()
        assertEquals(InkpuddleStage.Empty, h.stage)
        assertEquals(0f, h.state.poolRadius, 0.0001f)
        assertFalse(h.state.gleam)
    }

    @Test
    fun `moderate depth lands ready with computed radius`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.2f))
        assertEquals(InkpuddleStage.Ready, h.stage)
        assertEquals(1.8f, h.state.poolRadius, 0.0001f)
        assertFalse(h.state.gleam)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `depth above zero eight clamps to max radius`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(1.4f))
        assertEquals(0.8f, h.state.spec.depthMm, 0.0001f)
        assertEquals(3.6f, h.state.poolRadius, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkpuddleStage.Degraded, h.stage)
    }

    @Test
    fun `negative depth clamps to zero and counts flat`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(-0.5f))
        assertEquals(0f, h.state.spec.depthMm, 0.0001f)
        assertEquals(0f, h.state.poolRadius, 0.0001f)
        assertEquals(1, h.stats.flatCount)
    }

    @Test
    fun `explicit zero depth is flat with zero radius`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0f))
        assertEquals(0f, h.state.poolRadius, 0.0001f)
        assertEquals(1, h.stats.flatCount)
        assertEquals(InkpuddleMark.FLAT, h.lastMark)
        assertEquals(InkpuddleStage.Degraded, h.stage)
    }

    @Test
    fun `near level tilt over deep puddle gleams`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.5f))
        h.dispatch(InkpuddleEvent.SetTilt(3f))
        assertTrue(h.state.gleam)
        assertTrue(h.stats.gleamedCount >= 1)
        assertEquals(InkpuddleStage.Degraded, h.stage)
    }

    @Test
    fun `steep tilt suppresses gleam`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.5f))
        h.dispatch(InkpuddleEvent.SetTilt(6f))
        assertFalse(h.state.gleam)
    }

    @Test
    fun `tilt above ninety clamps to ninety`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.2f))
        h.dispatch(InkpuddleEvent.SetTilt(140f))
        assertEquals(90f, h.state.spec.tiltDeg, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative tilt clamps to zero`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.2f))
        h.dispatch(InkpuddleEvent.SetTilt(-12f))
        assertEquals(0f, h.state.spec.tiltDeg, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeated same depth event is idempotent`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.2f))
        val before = h.stats.successCount
        h.dispatch(InkpuddleEvent.SetDepth(0.2f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkpuddleMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `repeated same tilt event is idempotent`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.2f))
        h.dispatch(InkpuddleEvent.SetTilt(3f))
        h.dispatch(InkpuddleEvent.SetTilt(3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkpuddleMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.2f))
        h.dispatch(InkpuddleEvent.Reset)
        assertEquals(InkpuddleStage.Empty, h.stage)
        assertEquals(0f, h.state.poolRadius, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.8f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        // 0.8 恰等于 DEPTH_MAX 上限，未越界 → clampedCount=0
        assertEquals(0, snap["clampedCount"])
        val emptySnap = InkpuddleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `non finite depth lands failed and rejected`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(Float.NaN))
        assertEquals(InkpuddleStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(InkpuddleEvent.SetDepth(0.2f))
        assertEquals(InkpuddleStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `failed reason names depth field`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(Float.NaN))
        assertTrue(h.reason!!.contains("depthMm"))
    }

    @Test
    fun `failed reason names tilt field`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(0.5f))
        h.dispatch(InkpuddleEvent.SetTilt(Float.NaN))
        assertTrue(h.reason!!.contains("tiltDeg"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpuddleHost()
        h.dispatch(InkpuddleEvent.SetDepth(Float.POSITIVE_INFINITY))
        h.dispatch(InkpuddleEvent.Reset)
        assertEquals(InkpuddleStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpuddleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `gleam boundary excludes equal thresholds`() {
        val depthEdge = InkpuddleHost()
        depthEdge.dispatch(InkpuddleEvent.SetDepth(0.3f))
        depthEdge.dispatch(InkpuddleEvent.SetTilt(3f))
        assertFalse(depthEdge.state.gleam)
        val tiltEdge = InkpuddleHost()
        tiltEdge.dispatch(InkpuddleEvent.SetDepth(0.5f))
        tiltEdge.dispatch(InkpuddleEvent.SetTilt(5f))
        assertFalse(tiltEdge.state.gleam)
    }
}
