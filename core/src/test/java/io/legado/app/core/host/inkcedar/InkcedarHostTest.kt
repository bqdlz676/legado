package io.legado.app.core.host.inkcedar

import io.legado.app.core.host.inkcedar.InkcedarEvent
import io.legado.app.core.host.inkcedar.InkcedarHost
import io.legado.app.core.host.inkcedar.InkcedarMark
import io.legado.app.core.host.inkcedar.InkcedarStage
import io.legado.app.core.host.inkcedar.InkcedarStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨柏状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcedarHostTest {

    @Test
    fun `fresh host starts empty with zero antiquity and not rigid`() {
        val h = InkcedarHost()
        assertEquals(InkcedarStage.Empty, h.stage)
        assertEquals(0f, h.state.antiquity, 1e-4f)
        assertFalse(h.state.rigid)
    }

    @Test
    fun `set twist seeds condition and leaves host non empty`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        assertTrue(h.stage != InkcedarStage.Empty)
        assertEquals(10, h.state.spec.trunkTwist)
    }

    @Test
    fun `full twist and full ink compute point one antiquity without rigid`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(1f))
        // 1×0.5 + 1×0.5 = 1.0，不判僵硬。
        assertEquals(1f, h.state.antiquity, 1e-4f)
        assertFalse(h.state.rigid)
        assertEquals(InkcedarStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `weak twist and no ink grows rigid and degrades`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(1))
        h.dispatch(InkcedarEvent.SetAccumulation(0f))
        // 1/10×0.5 + 0 = 0.05 < 0.25，判僵硬。
        assertTrue(h.state.rigid)
        assertEquals(1, h.stats.rigidCount)
        assertEquals(InkcedarMark.RIGID, h.lastMark)
        assertEquals(InkcedarStage.Degraded, h.stage)
        assertEquals(0.05f, h.state.antiquity, 1e-3f)
    }

    @Test
    fun `full twist with no ink stays above rigid gate`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(0f))
        // 1×0.5 + 0 = 0.5 ≥ 0.25，不判僵硬。
        assertFalse(h.state.rigid)
        assertEquals(0.5f, h.state.antiquity, 1e-3f)
    }

    @Test
    fun `antiquity exactly at gate does not grow rigid`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(5))
        h.dispatch(InkcedarEvent.SetAccumulation(0f))
        // 5/10×0.5 = 0.25，严格小于才僵硬，闸门等号不成立。
        assertFalse(h.state.rigid)
        assertEquals(0.25f, h.state.antiquity, 1e-4f)
    }

    @Test
    fun `antiquity just below gate grows rigid`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(4))
        h.dispatch(InkcedarEvent.SetAccumulation(0f))
        assertTrue(h.state.rigid)
        assertEquals(1, h.stats.rigidCount)
    }

    @Test
    fun `twist below one clamps to one`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(0))
        assertEquals(1, h.state.spec.trunkTwist)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcedarMark.CLAMPED, h.lastMark)
        assertEquals(InkcedarStage.Degraded, h.stage)
    }

    @Test
    fun `twist above ten clamps to ten`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(11))
        assertEquals(10, h.state.spec.trunkTwist)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `accumulation below zero clamps to zero`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(-0.1f))
        assertEquals(0f, h.state.spec.inkAccumulation, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `accumulation above one clamps to one`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(1.2f))
        assertEquals(1f, h.state.spec.inkAccumulation, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same twist and accumulation is idempotent`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(1f))
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(1f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkcedarMark.IDEMPOTENT, h.lastMark)
        assertEquals(1f, h.state.antiquity, 1e-4f)
    }

    @Test
    fun `accumulation before twist is rejected and stays empty`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetAccumulation(0.5f))
        assertEquals(InkcedarStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcedarMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite accumulation enters failed and later events are rejected`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(Float.POSITIVE_INFINITY))
        assertEquals(InkcedarStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkcedarEvent.SetTwist(9))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcedarMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(1f))
        h.dispatch(InkcedarEvent.Reset)
        assertEquals(InkcedarStage.Empty, h.stage)
        assertEquals(0f, h.state.antiquity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(0))
        h.dispatch(InkcedarEvent.SetTwist(10))
        assertEquals(InkcedarStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(11))
        h.dispatch(InkcedarEvent.SetAccumulation(1f))
        h.dispatch(InkcedarEvent.SetAccumulation(1f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkcedarStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names accumulation field`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(Float.NaN))
        assertTrue(h.reason!!.contains("墨积"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcedarHost()
        h.dispatch(InkcedarEvent.SetTwist(10))
        h.dispatch(InkcedarEvent.SetAccumulation(Float.POSITIVE_INFINITY))
        h.dispatch(InkcedarEvent.Reset)
        assertEquals(InkcedarStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcedarMark.PLAIN, h.lastMark)
    }
}
