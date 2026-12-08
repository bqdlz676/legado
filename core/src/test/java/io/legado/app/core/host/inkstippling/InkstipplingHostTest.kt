package io.legado.app.core.host.inkstippling

import io.legado.app.core.host.inkstippling.InkstipplingEvent
import io.legado.app.core.host.inkstippling.InkstipplingHost
import io.legado.app.core.host.inkstippling.InkstipplingMark
import io.legado.app.core.host.inkstippling.InkstipplingStage
import io.legado.app.core.host.inkstippling.InkstipplingStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨点皴状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkstipplingHostTest {

    @Test
    fun `fresh host starts empty with zero coverage not over dense`() {
        val h = InkstipplingHost()
        assertEquals(InkstipplingStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertFalse(h.state.overDense)
    }

    @Test
    fun `data ready seeds condition and lands ready`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1500))
        assertEquals(InkstipplingStage.Ready, h.stage)
        assertEquals(1500, h.state.spec.dotCount)
    }

    @Test
    fun `half dots mid density computes point thirty five coverage`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1500))
        h.dispatch(InkstipplingEvent.SetDensity(0.5f))
        // 1500/3000 × (0.4 + 0.5×0.6) = 0.5 × 0.7 = 0.35。
        assertEquals(0.35f, h.state.coverage, 1e-4f)
        assertFalse(h.state.overDense)
        assertEquals(InkstipplingStage.Ready, h.stage)
    }

    @Test
    fun `three thousand dots full density covers fully and counts over dense`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(3000))
        h.dispatch(InkstipplingEvent.SetDensity(1f))
        assertEquals(1f, h.state.coverage, 1e-4f)
        assertTrue(h.state.overDense)
        assertEquals(1, h.stats.overDenseCount)
        assertEquals(InkstipplingMark.OVER_DENSE, h.lastMark)
        assertEquals(InkstipplingStage.Degraded, h.stage)
    }

    @Test
    fun `coverage exactly point nine is not over dense`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(2700))
        h.dispatch(InkstipplingEvent.SetDensity(1f))
        assertEquals(0.9f, h.state.coverage, 1e-4f)
        assertFalse(h.state.overDense)
    }

    @Test
    fun `just above point nine coverage is over dense`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(2701))
        h.dispatch(InkstipplingEvent.SetDensity(1f))
        assertTrue(h.state.overDense)
    }

    @Test
    fun `dots below zero clamp to zero`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(-5))
        assertEquals(0, h.state.spec.dotCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dots above five thousand clamp to five thousand`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(6000))
        assertEquals(5000, h.state.spec.dotCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkstipplingMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `density below zero clamps to zero`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1000))
        h.dispatch(InkstipplingEvent.SetDensity(-0.2f))
        assertEquals(0f, h.state.spec.density, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `density above one clamps to one`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1000))
        h.dispatch(InkstipplingEvent.SetDensity(1.5f))
        assertEquals(1f, h.state.spec.density, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same dots and density is idempotent`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1500))
        h.dispatch(InkstipplingEvent.SetDensity(0.5f))
        h.dispatch(InkstipplingEvent.DataReady(1500))
        h.dispatch(InkstipplingEvent.SetDensity(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkstipplingMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.35f, h.state.coverage, 1e-4f)
    }

    @Test
    fun `density before dots is rejected and stays empty`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.SetDensity(0.5f))
        assertEquals(InkstipplingStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkstipplingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite density enters failed and later events are rejected`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1000))
        h.dispatch(InkstipplingEvent.SetDensity(Float.NaN))
        assertEquals(InkstipplingStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkstipplingEvent.SetDensity(0.4f))
        // 主件 fail()（NaN 落 Failed）与 reject()（Failed 后再入）各计一次 rejectedCount（InkstipplingHost.kt L224-234），故为 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkstipplingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1500))
        h.dispatch(InkstipplingEvent.SetDensity(0.5f))
        h.dispatch(InkstipplingEvent.Reset)
        assertEquals(InkstipplingStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(6000))
        h.dispatch(InkstipplingEvent.DataReady(6000))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkstipplingStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names density field`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1000))
        h.dispatch(InkstipplingEvent.SetDensity(Float.NaN))
        assertTrue(h.reason!!.contains("疏密"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkstipplingHost()
        h.dispatch(InkstipplingEvent.DataReady(1000))
        h.dispatch(InkstipplingEvent.SetDensity(Float.POSITIVE_INFINITY))
        h.dispatch(InkstipplingEvent.Reset)
        assertEquals(InkstipplingStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkstipplingMark.PLAIN, h.lastMark)
    }
}
