package io.legado.app.core.host.inkgrain

import io.legado.app.core.host.inkgrain.InkgrainEvent
import io.legado.app.core.host.inkgrain.InkgrainHost
import io.legado.app.core.host.inkgrain.InkgrainMark
import io.legado.app.core.host.inkgrain.InkgrainStage
import io.legado.app.core.host.inkgrain.InkgrainStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨纹粒状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkgrainHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InkgrainHost()
        assertEquals(InkgrainStage.Empty, h.stage)
        assertEquals(0f, h.state.grainSize, 1e-4f)
        assertFalse(h.state.blooming)
    }

    @Test
    fun `set ink yields ready and grain size two point three`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(0.4f))
        h.dispatch(InkgrainEvent.SetPaper(0.2f))
        assertEquals(InkgrainStage.Ready, h.stage)
        assertEquals(2.3f, h.state.grainSize, 1e-4f)
        assertFalse(h.state.blooming)
    }

    @Test
    fun `grain size caps at five and floors at one`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(1f))
        h.dispatch(InkgrainEvent.SetPaper(1f))
        assertEquals(5f, h.state.grainSize, 1e-4f)
        h.dispatch(InkgrainEvent.SetInk(0f))
        h.dispatch(InkgrainEvent.SetPaper(0f))
        assertEquals(1f, h.state.grainSize, 1e-4f)
    }

    @Test
    fun `ink below min and above max are clamped and degraded`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(-0.2f))
        assertEquals(0f, h.state.spec.inkLoad, 1e-4f)
        h.dispatch(InkgrainEvent.SetInk(1.3f))
        assertEquals(1f, h.state.spec.inkLoad, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkgrainStage.Degraded, h.stage)
    }

    @Test
    fun `paper below min and above max are clamped and degraded`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(0.4f))
        h.dispatch(InkgrainEvent.SetPaper(-0.1f))
        assertEquals(0f, h.state.spec.paperGrain, 1e-4f)
        h.dispatch(InkgrainEvent.SetPaper(1.2f))
        assertEquals(1f, h.state.spec.paperGrain, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkgrainStage.Degraded, h.stage)
    }

    @Test
    fun `heavy ink coarse paper triggers blooming and degrades`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(0.9f))
        h.dispatch(InkgrainEvent.SetPaper(0.7f))
        assertTrue(h.state.blooming)
        assertEquals(1, h.stats.bloomingCount)
        assertEquals(InkgrainMark.BLOOMING, h.lastMark)
        assertEquals(InkgrainStage.Degraded, h.stage)
    }

    @Test
    fun `blooming boundary excludes equal thresholds`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(0.85f))
        h.dispatch(InkgrainEvent.SetPaper(0.7f))
        assertFalse(h.state.blooming)
        h.dispatch(InkgrainEvent.SetInk(0.9f))
        h.dispatch(InkgrainEvent.SetPaper(0.6f))
        assertFalse(h.state.blooming)
    }

    @Test
    fun `repeated identical ink is idempotent`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(0.4f))
        h.dispatch(InkgrainEvent.SetPaper(0.2f))
        h.dispatch(InkgrainEvent.SetInk(0.4f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkgrainMark.IDEMPOTENT, h.lastMark)
        // SetInk、SetPaper 两条非幂等成功各 +1；幂等早退不计 success（Host.kt:127）→ 2
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical paper is idempotent`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(0.4f))
        h.dispatch(InkgrainEvent.SetPaper(0.2f))
        h.dispatch(InkgrainEvent.SetPaper(0.2f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkgrainMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting paper before ink stays empty`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetPaper(0.2f))
        assertEquals(InkgrainStage.Empty, h.stage)
        assertEquals(0.2f, h.state.spec.paperGrain, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(0.4f))
        h.dispatch(InkgrainEvent.SetPaper(0.2f))
        h.dispatch(InkgrainEvent.Reset)
        assertEquals(InkgrainStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite ink enters failed and later events are rejected`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(Float.POSITIVE_INFINITY))
        assertEquals(InkgrainStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkgrainEvent.SetInk(0.4f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkgrainMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite paper enters failed`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetPaper(Float.NaN))
        assertEquals(InkgrainStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(1.3f))
        h.dispatch(InkgrainEvent.SetPaper(0.7f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkgrainStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names ink field`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("墨量"))
    }

    @Test
    fun `failed reason names paper field`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetPaper(Float.NaN))
        assertTrue(h.reason!!.contains("纸纹"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkgrainHost()
        h.dispatch(InkgrainEvent.SetInk(Float.NaN))
        h.dispatch(InkgrainEvent.Reset)
        assertEquals(InkgrainStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkgrainMark.PLAIN, h.lastMark)
    }
}
