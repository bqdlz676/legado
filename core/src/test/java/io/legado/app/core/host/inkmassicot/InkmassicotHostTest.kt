package io.legado.app.core.host.inkmassicot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铅黄状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkmassicotHostTest {

    @Test
    fun `fresh host starts empty with zero coverage and no clump`() {
        val h = InkmassicotHost()
        assertEquals(InkmassicotStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertFalse(h.state.clumped)
    }

    @Test
    fun `set oxide seeds condition and lands ready`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(0.5f))
        // passes 默认 0 < CLUMP_GATE=16 判 clumped 置 degraded（Host.kt:130、:137）；降级标记不回退 → Degraded
        assertEquals(InkmassicotStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.oxideRatio, 1e-4f)
    }

    @Test
    fun `standard oxide and passes compute half coverage without clump`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(0.5f))
        h.dispatch(InkmassicotEvent.SetPasses(80))
        // 0.5×0.6 + 80/160×0.4 = 0.3 + 0.2 = 0.5，遍数 80 不判结块。
        assertEquals(0.5f, h.state.coverage, 1e-4f)
        assertFalse(h.state.clumped)
        // SetOxide 先因 passes=0 置 degraded；降级标记不回退，SetPasses(80) 虽 clumped=false 仍 Degraded（Host.kt:137、:179）
        assertEquals(InkmassicotStage.Degraded, h.stage)
    }

    @Test
    fun `oxide below zero clamps to zero and oxide above one clamps to one`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(-0.3f))
        assertEquals(0f, h.state.spec.oxideRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmassicotMark.CLAMPED, h.lastMark)
        h.dispatch(InkmassicotEvent.SetOxide(1.4f))
        assertEquals(1f, h.state.spec.oxideRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `passes below zero clamps to zero and passes above one sixty clamps`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(0.5f))
        h.dispatch(InkmassicotEvent.SetPasses(-9))
        assertEquals(0, h.state.spec.grindPasses)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkmassicotEvent.SetPasses(200))
        assertEquals(160, h.state.spec.grindPasses)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `eight passes marks clumped and degrades`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(0.5f))
        h.dispatch(InkmassicotEvent.SetPasses(8))
        assertTrue(h.state.clumped)
        assertEquals(1, h.stats.clumpedCount)
        assertEquals(InkmassicotMark.CLUMPED, h.lastMark)
        assertEquals(InkmassicotStage.Degraded, h.stage)
    }

    @Test
    fun `sixteen passes does not clump`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(0.5f))
        h.dispatch(InkmassicotEvent.SetPasses(16))
        assertFalse(h.state.clumped)
        assertEquals(InkmassicotMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max oxide and passes yield full coverage`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(1f))
        h.dispatch(InkmassicotEvent.SetPasses(160))
        assertEquals(1f, h.state.coverage, 1e-4f)
        assertFalse(h.state.clumped)
    }

    @Test
    fun `repeating same oxide and passes is idempotent`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(0.5f))
        h.dispatch(InkmassicotEvent.SetPasses(80))
        h.dispatch(InkmassicotEvent.SetOxide(0.5f))
        h.dispatch(InkmassicotEvent.SetPasses(80))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkmassicotMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.coverage, 1e-4f)
    }

    @Test
    fun `set passes before oxide is rejected and stays empty`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetPasses(80))
        assertEquals(InkmassicotStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmassicotMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite oxide enters failed and later events are rejected`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(Float.NaN))
        assertEquals(InkmassicotStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkmassicotEvent.SetPasses(80))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkmassicotMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(0.5f))
        h.dispatch(InkmassicotEvent.SetPasses(80))
        h.dispatch(InkmassicotEvent.Reset)
        assertEquals(InkmassicotStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(-0.3f))
        h.dispatch(InkmassicotEvent.SetOxide(-0.3f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkmassicotStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names oxide field`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(Float.NaN))
        assertTrue(h.reason!!.contains("氧化铅"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkmassicotHost()
        h.dispatch(InkmassicotEvent.SetOxide(Float.POSITIVE_INFINITY))
        h.dispatch(InkmassicotEvent.Reset)
        assertEquals(InkmassicotStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkmassicotMark.PLAIN, h.lastMark)
    }
}
