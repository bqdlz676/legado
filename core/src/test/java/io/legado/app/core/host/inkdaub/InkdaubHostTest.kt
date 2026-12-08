package io.legado.app.core.host.inkdaub

import io.legado.app.core.host.inkdaub.InkdaubEvent
import io.legado.app.core.host.inkdaub.InkdaubHost
import io.legado.app.core.host.inkdaub.InkdaubMark
import io.legado.app.core.host.inkdaub.InkdaubStage
import io.legado.app.core.host.inkdaub.InkdaubStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨皴状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkdaubHostTest {

    @Test
    fun `fresh host starts empty with zero texture and not rigid`() {
        val h = InkdaubHost()
        assertEquals(InkdaubStage.Empty, h.stage)
        assertEquals(0f, h.state.texture, 1e-4f)
        assertFalse(h.state.rigid)
    }

    @Test
    fun `set layers seeds condition and leaves host non empty`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(10))
        assertTrue(h.stage != InkdaubStage.Empty)
        assertEquals(10, h.state.spec.strokeLayers)
    }

    @Test
    fun `full layers and full buildup reach full texture without rigid`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(12))
        h.dispatch(InkdaubEvent.SetBuildup(1f))
        // 1×0.6 + 1×0.4 = 1.0，不判板滞。
        assertEquals(1f, h.state.texture, 1e-4f)
        assertFalse(h.state.rigid)
        assertEquals(InkdaubStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `weak layers and no buildup grows rigid and degrades`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(1))
        h.dispatch(InkdaubEvent.SetBuildup(0f))
        // 1/12×0.6 + 0 = 0.05 < 0.25，判板滞。
        assertTrue(h.state.rigid)
        // SetLayers、SetBuildup 两次收口均按 rigid=true 各 +1（Host.kt:143、:188）→ 2
        assertEquals(2, h.stats.rigidCount)
        assertEquals(InkdaubMark.RIGID, h.lastMark)
        assertEquals(InkdaubStage.Degraded, h.stage)
        assertEquals(0.05f, h.state.texture, 1e-3f)
    }

    @Test
    fun `full layers with no buildup stays above rigid gate`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(12))
        h.dispatch(InkdaubEvent.SetBuildup(0f))
        // 1×0.6 + 0 = 0.6 ≥ 0.25，不判板滞。
        assertFalse(h.state.rigid)
        assertEquals(0.6f, h.state.texture, 1e-3f)
    }

    @Test
    fun `texture exactly at gate does not grow rigid`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(5))
        h.dispatch(InkdaubEvent.SetBuildup(0f))
        // 5/12×0.6 = 0.25，严格小于才板滞，闸门等号不成立。
        assertFalse(h.state.rigid)
        assertEquals(0.25f, h.state.texture, 1e-4f)
    }

    @Test
    fun `texture just below gate grows rigid`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(4))
        h.dispatch(InkdaubEvent.SetBuildup(0f))
        // 4/12×0.6 = 0.2 < 0.25，判板滞。
        assertTrue(h.state.rigid)
        // SetLayers、SetBuildup 两次收口均按 rigid=true 各 +1（Host.kt:143、:188）→ 2
        assertEquals(2, h.stats.rigidCount)
        assertEquals(0.2f, h.state.texture, 1e-3f)
    }

    @Test
    fun `layers below one clamps to one`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(0))
        assertEquals(1, h.state.spec.strokeLayers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkdaubMark.CLAMPED, h.lastMark)
        assertEquals(InkdaubStage.Degraded, h.stage)
    }

    @Test
    fun `layers above twelve clamps to twelve`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(13))
        assertEquals(12, h.state.spec.strokeLayers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `buildup below zero clamps to zero`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(12))
        h.dispatch(InkdaubEvent.SetBuildup(-0.1f))
        assertEquals(0f, h.state.spec.inkBuildup, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `buildup above one clamps to one`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(12))
        h.dispatch(InkdaubEvent.SetBuildup(1.2f))
        assertEquals(1f, h.state.spec.inkBuildup, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same layers and buildup is idempotent`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(10))
        h.dispatch(InkdaubEvent.SetBuildup(0.8f))
        h.dispatch(InkdaubEvent.SetLayers(10))
        h.dispatch(InkdaubEvent.SetBuildup(0.8f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkdaubMark.IDEMPOTENT, h.lastMark)
        // 10/12×0.6 + 0.8×0.4 = 0.5 + 0.32 = 0.82。
        assertEquals(0.82f, h.state.texture, 1e-3f)
    }

    @Test
    fun `buildup before layers is rejected and stays empty`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetBuildup(0.5f))
        assertEquals(InkdaubStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkdaubMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite buildup enters failed and later events are rejected`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(12))
        h.dispatch(InkdaubEvent.SetBuildup(Float.POSITIVE_INFINITY))
        assertEquals(InkdaubStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkdaubEvent.SetLayers(9))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkdaubMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(12))
        h.dispatch(InkdaubEvent.SetBuildup(1f))
        h.dispatch(InkdaubEvent.Reset)
        assertEquals(InkdaubStage.Empty, h.stage)
        assertEquals(0f, h.state.texture, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(0))
        h.dispatch(InkdaubEvent.SetLayers(12))
        assertEquals(InkdaubStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(13))
        h.dispatch(InkdaubEvent.SetBuildup(1f))
        h.dispatch(InkdaubEvent.SetBuildup(1f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkdaubStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names buildup field`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(12))
        h.dispatch(InkdaubEvent.SetBuildup(Float.NaN))
        assertTrue(h.reason!!.contains("墨积"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkdaubHost()
        h.dispatch(InkdaubEvent.SetLayers(12))
        h.dispatch(InkdaubEvent.SetBuildup(Float.POSITIVE_INFINITY))
        h.dispatch(InkdaubEvent.Reset)
        assertEquals(InkdaubStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkdaubMark.PLAIN, h.lastMark)
    }
}
