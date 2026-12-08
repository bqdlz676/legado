package io.legado.app.core.host.inkbice

import io.legado.app.core.host.inkbice.InkbiceEvent
import io.legado.app.core.host.inkbice.InkbiceHost
import io.legado.app.core.host.inkbice.InkbiceMark
import io.legado.app.core.host.inkbice.InkbiceStage
import io.legado.app.core.host.inkbice.InkbiceStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石青状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkbiceHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no flaking`() {
        val h = InkbiceHost()
        assertEquals(InkbiceStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.flaked)
    }

    @Test
    fun `set mineral seeds condition and leaves host non empty`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        assertTrue(h.stage != InkbiceStage.Empty)
        assertEquals(0.5f, h.state.spec.mineralRatio, 1e-4f)
    }

    @Test
    fun `full mineral and binder land ready without flaking`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(1f))
        h.dispatch(InkbiceEvent.SetBinder(1f))
        // 1×0.7 + 1×0.3 = 1.0；胶量 1 不小于 0.15，不剥落。
        assertEquals(1.0f, h.state.depth, 1e-4f)
        assertFalse(h.state.flaked)
        assertEquals(InkbiceStage.Ready, h.stage)
    }

    @Test
    fun `depth blends mineral and binder parts`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        h.dispatch(InkbiceEvent.SetBinder(0.5f))
        // 0.5×0.7 + 0.5×0.3 = 0.35 + 0.15 = 0.5。
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `mineral below zero clamps to zero and counts clamped`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(-0.2f))
        assertEquals(0f, h.state.spec.mineralRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbiceMark.CLAMPED, h.lastMark)
        assertEquals(InkbiceStage.Degraded, h.stage)
    }

    @Test
    fun `mineral above one clamps to one`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(1.5f))
        assertEquals(1f, h.state.spec.mineralRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `binder below zero clamps to zero`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        h.dispatch(InkbiceEvent.SetBinder(-0.1f))
        assertEquals(0f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbiceMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `binder above one clamps to one`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        h.dispatch(InkbiceEvent.SetBinder(1.5f))
        assertEquals(1f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thin binder is flagged flaked`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        h.dispatch(InkbiceEvent.SetBinder(0.10f))
        // 胶量 0.10 < 0.15，判剥落。
        assertTrue(h.state.flaked)
        assertEquals(1, h.stats.flakedCount)
        assertEquals(InkbiceMark.FLAKED, h.lastMark)
        assertEquals(InkbiceStage.Degraded, h.stage)
    }

    @Test
    fun `binder exactly fifteen hundredths does not flake`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        h.dispatch(InkbiceEvent.SetBinder(0.15f))
        // 胶量 0.15 不满足严格小于 0.15，不判剥落。
        assertFalse(h.state.flaked)
        assertEquals(0, h.stats.flakedCount)
    }

    @Test
    fun `repeating same mineral and binder is idempotent`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        h.dispatch(InkbiceEvent.SetBinder(0.5f))
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        h.dispatch(InkbiceEvent.SetBinder(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkbiceMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `binder before mineral is rejected and stays empty`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetBinder(0.5f))
        assertEquals(InkbiceStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbiceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite mineral enters failed and later events are rejected`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(Float.NaN))
        assertEquals(InkbiceStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbiceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite mineral enters failed`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(Float.POSITIVE_INFINITY))
        assertEquals(InkbiceStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        h.dispatch(InkbiceEvent.SetBinder(0.5f))
        h.dispatch(InkbiceEvent.Reset)
        assertEquals(InkbiceStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(1.5f))
        h.dispatch(InkbiceEvent.SetMineral(0.5f))
        assertEquals(InkbiceStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(1.5f))
        h.dispatch(InkbiceEvent.SetBinder(0.10f))
        h.dispatch(InkbiceEvent.SetBinder(0.10f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["flakedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkbiceStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names mineral field`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(Float.NaN))
        assertTrue(h.reason!!.contains("矿粉"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkbiceHost()
        h.dispatch(InkbiceEvent.SetMineral(Float.POSITIVE_INFINITY))
        h.dispatch(InkbiceEvent.Reset)
        assertEquals(InkbiceStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkbiceMark.PLAIN, h.lastMark)
    }
}
