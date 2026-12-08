package io.legado.app.core.host.inkbole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 红土墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkboleHostTest {

    @Test
    fun `fresh host starts empty with zero fineness and no sand`() {
        val h = InkboleHost()
        assertEquals(InkboleStage.Empty, h.stage)
        assertEquals(0f, h.state.fineness, 1e-4f)
        assertFalse(h.state.sandy)
    }

    @Test
    fun `set bole seeds condition and lands ready`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        assertEquals(InkboleStage.Ready, h.stage)
        assertEquals(60f, h.state.spec.boleG, 1e-4f)
    }

    @Test
    fun `standard bole and wash compute half fineness without sand`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetWash(3))
        // 60/120×0.4 + 3/6×0.6 = 0.2 + 0.3 = 0.5，淘洗 3 次不判夹砂。
        assertEquals(0.5f, h.state.fineness, 1e-4f)
        assertFalse(h.state.sandy)
        assertEquals(InkboleStage.Ready, h.stage)
    }

    @Test
    fun `bole below zero clamps to zero and counts clamped`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(-10f))
        assertEquals(0f, h.state.spec.boleG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkboleMark.CLAMPED, h.lastMark)
        assertEquals(InkboleStage.Degraded, h.stage)
    }

    @Test
    fun `bole above one twenty clamps to one twenty`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(200f))
        assertEquals(120f, h.state.spec.boleG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative wash clamps to zero and high wash clamps to six`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetWash(-2))
        assertEquals(0, h.state.spec.washingTimes)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkboleEvent.SetWash(9))
        assertEquals(6, h.state.spec.washingTimes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wash one marks sandy and degrades`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetWash(1))
        assertTrue(h.state.sandy)
        assertEquals(1, h.stats.sandyCount)
        assertEquals(InkboleMark.SANDY, h.lastMark)
        assertEquals(InkboleStage.Degraded, h.stage)
    }

    @Test
    fun `wash zero also marks sandy`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetWash(0))
        assertTrue(h.state.sandy)
        assertEquals(1, h.stats.sandyCount)
    }

    @Test
    fun `wash two does not sandy`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetWash(2))
        assertFalse(h.state.sandy)
        assertEquals(InkboleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max bole and wash yield full fineness`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(120f))
        h.dispatch(InkboleEvent.SetWash(6))
        assertEquals(1f, h.state.fineness, 1e-4f)
        assertFalse(h.state.sandy)
    }

    @Test
    fun `repeating same bole and wash is idempotent`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetWash(3))
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetWash(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkboleMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.fineness, 1e-4f)
    }

    @Test
    fun `set wash before bole is rejected and stays empty`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetWash(3))
        assertEquals(InkboleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkboleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite bole enters failed and later events are rejected`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(Float.NaN))
        assertEquals(InkboleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkboleEvent.SetWash(3))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkboleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetWash(3))
        h.dispatch(InkboleEvent.Reset)
        assertEquals(InkboleStage.Empty, h.stage)
        assertEquals(0f, h.state.fineness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `set bole alone does not count sandy and lands ready`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(120f))
        assertEquals(0, h.stats.sandyCount)
        assertEquals(InkboleStage.Ready, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(-10f))
        h.dispatch(InkboleEvent.SetBole(-10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkboleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names bole field`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(Float.NaN))
        assertTrue(h.reason!!.contains("红土"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkboleHost()
        h.dispatch(InkboleEvent.SetBole(60f))
        h.dispatch(InkboleEvent.SetBole(Float.POSITIVE_INFINITY))
        h.dispatch(InkboleEvent.Reset)
        assertEquals(InkboleStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkboleMark.PLAIN, h.lastMark)
    }
}
