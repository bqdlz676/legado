package io.legado.app.core.host.inkwell

import io.legado.app.core.host.inkwell.InkwellEvent
import io.legado.app.core.host.inkwell.InkwellHost
import io.legado.app.core.host.inkwell.InkwellMark
import io.legado.app.core.host.inkwell.InkwellStage
import io.legado.app.core.host.inkwell.InkwellStats
import io.legado.app.core.host.inkwell.WellSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨池状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkwellHostTest {

    private fun hostWithWell(level: Float, capacity: Float): InkwellHost {
        val h = InkwellHost()
        h.dispatch(InkwellEvent.DataReady(WellSpec(level = level, capacityMl = capacity)))
        return h
    }

    @Test
    fun `fresh host starts empty with zero level and no dry warn`() {
        val h = InkwellHost()
        assertEquals(InkwellStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.level, 1e-4f)
        assertFalse(h.state.dryWarn)
    }

    @Test
    fun `clean well lands ready and keeps level and capacity`() {
        val h = hostWithWell(6f, 10f)
        assertEquals(InkwellStage.Ready, h.stage)
        assertEquals(6f, h.state.spec.level, 1e-4f)
        assertEquals(10f, h.state.spec.capacityMl, 1e-4f)
        assertEquals(InkwellMark.PLAIN, h.lastMark)
    }

    @Test
    fun `capacity below half clamps and above fifty clamps`() {
        val low = hostWithWell(0.2f, 0.2f)
        assertEquals(0.5f, low.state.spec.capacityMl, 1e-4f)
        val high = hostWithWell(1f, 80f)
        assertEquals(50f, high.state.spec.capacityMl, 1e-4f)
        assertEquals(2, low.stats.clampedCount + high.stats.clampedCount)
        assertEquals(InkwellStage.Degraded, high.stage)
    }

    @Test
    fun `level above capacity clamps down to capacity`() {
        val h = hostWithWell(12f, 10f)
        assertEquals(10f, h.state.spec.level, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `positive consume reduces level`() {
        val h = hostWithWell(5f, 10f)
        h.dispatch(InkwellEvent.Consume(3f))
        assertEquals(2f, h.state.spec.level, 1e-4f)
        assertFalse(h.state.dryWarn)
    }

    @Test
    fun `consume zero or negative is rejected`() {
        val h = hostWithWell(5f, 10f)
        h.dispatch(InkwellEvent.Consume(0f))
        h.dispatch(InkwellEvent.Consume(-2f))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkwellMark.REJECTED, h.lastMark)
        assertEquals(5f, h.state.spec.level, 1e-4f)
    }

    @Test
    fun `consume beyond level starves and leaves zero`() {
        val h = hostWithWell(2f, 10f)
        h.dispatch(InkwellEvent.Consume(5f))
        assertEquals(0f, h.state.spec.level, 1e-4f)
        assertEquals(1, h.stats.starvedCount)
        assertEquals(InkwellMark.STARVED, h.lastMark)
        assertTrue(h.state.dryWarn)
    }

    @Test
    fun `consume before capacity set is rejected`() {
        val h = InkwellHost()
        h.dispatch(InkwellEvent.Consume(3f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwellStage.Empty, h.stage)
    }

    @Test
    fun `dry warn turns on below fifteen percent capacity and counts warned`() {
        val h = hostWithWell(1f, 10f)
        assertTrue(h.state.dryWarn)
        assertEquals(1, h.stats.warnedCount)
        val comfortable = hostWithWell(2f, 10f)
        assertFalse(comfortable.state.dryWarn)
    }

    @Test
    fun `refill within capacity adds level`() {
        val h = hostWithWell(2f, 10f)
        h.dispatch(InkwellEvent.Refill(3f))
        assertEquals(5f, h.state.spec.level, 1e-4f)
        assertFalse(h.state.dryWarn)
    }

    @Test
    fun `refill over capacity drops overflow and fills to cap`() {
        val h = hostWithWell(2f, 10f)
        h.dispatch(InkwellEvent.Refill(9f))
        assertEquals(10f, h.state.spec.level, 1e-4f)
        assertEquals(1, h.stats.overflowCount)
        assertEquals(InkwellMark.OVERFLOW, h.lastMark)
        assertEquals(InkwellStage.Degraded, h.stage)
    }

    @Test
    fun `refill before capacity and non positive refill are rejected`() {
        val h = InkwellHost()
        h.dispatch(InkwellEvent.Refill(4f))
        assertEquals(1, h.stats.rejectedCount)
        val ready = hostWithWell(2f, 10f)
        ready.dispatch(InkwellEvent.Refill(0f))
        ready.dispatch(InkwellEvent.Refill(-1f))
        assertEquals(2, ready.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithWell(2f, 10f)
        h.dispatch(InkwellEvent.Consume(5f))
        h.dispatch(InkwellEvent.Reset)
        assertEquals(InkwellStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.level, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite spec enters failed and later events are rejected`() {
        val h = InkwellHost()
        h.dispatch(InkwellEvent.DataReady(WellSpec(Float.NaN, 10f)))
        assertEquals(InkwellStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkwellEvent.Refill(2f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwellMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithWell(1f, 10f)
        h.dispatch(InkwellEvent.Consume(5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertTrue((snap["starvedCount"] ?: 0) >= 1)
        val emptySnap = InkwellStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names spec field`() {
        val h = InkwellHost()
        h.dispatch(InkwellEvent.DataReady(WellSpec(Float.NaN, 10f)))
        assertTrue(h.reason!!.contains("墨量规格"))
    }

    @Test
    fun `failed reason names consume field`() {
        val h = hostWithWell(5f, 10f)
        h.dispatch(InkwellEvent.Consume(Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("消耗墨量"))
    }

    @Test
    fun `failed reason names refill field`() {
        val h = hostWithWell(2f, 10f)
        h.dispatch(InkwellEvent.Refill(Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("补水量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkwellHost()
        h.dispatch(InkwellEvent.DataReady(WellSpec(Float.NaN, 10f)))
        h.dispatch(InkwellEvent.Reset)
        assertEquals(InkwellStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkwellMark.PLAIN, h.lastMark)
    }
}
