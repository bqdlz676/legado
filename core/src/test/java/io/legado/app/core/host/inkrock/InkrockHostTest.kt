package io.legado.app.core.host.inkrock

import io.legado.app.core.host.inkrock.InkrockEvent
import io.legado.app.core.host.inkrock.InkrockHost
import io.legado.app.core.host.inkrock.InkrockMark
import io.legado.app.core.host.inkrock.InkrockStage
import io.legado.app.core.host.inkrock.InkrockStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨石状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkrockHostTest {

    @Test
    fun `fresh host starts empty with zero bone and no blob`() {
        val h = InkrockHost()
        assertEquals(InkrockStage.Empty, h.stage)
        assertEquals(0f, h.state.bone, 1e-4f)
        assertFalse(h.state.blob)
        assertEquals(3, h.state.spec.edgeCount)
        assertEquals(0f, h.state.spec.inkAccumulation, 1e-4f)
    }

    @Test
    fun `set edges seeds condition and lands ready`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(9))
        assertEquals(InkrockStage.Ready, h.stage)
        assertEquals(9, h.state.spec.edgeCount)
        assertEquals(0.76f, h.state.bone, 1e-4f)
    }

    @Test
    fun `edges out of range clamps to bounds`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(0))
        assertEquals(3, h.state.spec.edgeCount)
        h.dispatch(InkrockEvent.SetEdges(20))
        assertEquals(15, h.state.spec.edgeCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkrockMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `accumulation out of range clamps to bounds`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(9))
        h.dispatch(InkrockEvent.SetAccumulation(-0.5f))
        assertEquals(0f, h.state.spec.inkAccumulation, 1e-4f)
        h.dispatch(InkrockEvent.SetAccumulation(1.5f))
        assertEquals(1f, h.state.spec.inkAccumulation, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `few edges with thick ink flags blob and counts it`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(3))
        h.dispatch(InkrockEvent.SetAccumulation(1f))
        assertEquals(0.12f, h.state.bone, 1e-4f)
        assertTrue(h.state.blob)
        assertEquals(1, h.stats.blobCount)
        assertEquals(InkrockMark.BLOB, h.lastMark)
        assertEquals(InkrockStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing either setter while blob does not double count`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(3))
        h.dispatch(InkrockEvent.SetAccumulation(1f))
        assertEquals(1, h.stats.blobCount)
        // 同态再发棱数与墨积：成块仍成立，边沿不再累计，计数不再增加。
        h.dispatch(InkrockEvent.SetEdges(4))
        h.dispatch(InkrockEvent.SetAccumulation(0.9f))
        assertTrue(h.state.blob)
        assertEquals(1, h.stats.blobCount)
    }

    @Test
    fun `set accumulation before edges set is rejected and stays empty`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetAccumulation(0.5f))
        assertEquals(InkrockStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkrockMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.inkAccumulation, 1e-4f)
    }

    @Test
    fun `repeating same edges and accumulation is idempotent and keeps state`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(9))
        h.dispatch(InkrockEvent.SetAccumulation(0.5f))
        h.dispatch(InkrockEvent.SetEdges(9))
        h.dispatch(InkrockEvent.SetAccumulation(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkrockMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.spec.inkAccumulation, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(0))
        h.dispatch(InkrockEvent.SetEdges(0))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `bone at exactly thirty percent does not blob`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(3))
        h.dispatch(InkrockEvent.SetAccumulation(0.55f))
        assertEquals(0.3f, h.state.bone, 1e-4f)
        assertFalse(h.state.blob)
        assertEquals(0, h.stats.blobCount)
    }

    @Test
    fun `bone blends edges and ink terms`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(9))
        h.dispatch(InkrockEvent.SetAccumulation(0.5f))
        assertEquals(0.56f, h.state.bone, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(3))
        h.dispatch(InkrockEvent.SetAccumulation(1f))
        h.dispatch(InkrockEvent.Reset)
        assertEquals(InkrockStage.Empty, h.stage)
        assertFalse(h.state.blob)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite accumulation enters failed and later events are rejected`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(9))
        h.dispatch(InkrockEvent.SetAccumulation(Float.NaN))
        assertEquals(InkrockStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkrockEvent.SetEdges(10))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkrockMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(0))
        h.dispatch(InkrockEvent.SetEdges(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkrockStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names accumulation field`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(9))
        h.dispatch(InkrockEvent.SetAccumulation(Float.NaN))
        assertTrue(h.reason!!.contains("墨积"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkrockHost()
        h.dispatch(InkrockEvent.SetEdges(9))
        h.dispatch(InkrockEvent.SetAccumulation(Float.POSITIVE_INFINITY))
        h.dispatch(InkrockEvent.Reset)
        assertEquals(InkrockStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkrockMark.PLAIN, h.lastMark)
    }
}
