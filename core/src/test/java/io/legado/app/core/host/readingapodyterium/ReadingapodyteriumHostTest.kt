package io.legado.app.core.host.readingapodyterium

import io.legado.app.core.host.readingapodyterium.ApodyteriumEvent
import io.legado.app.core.host.readingapodyterium.ApodyteriumMark
import io.legado.app.core.host.readingapodyterium.ApodyteriumStage
import io.legado.app.core.host.readingapodyterium.ReadingapodyteriumHost
import io.legado.app.core.host.readingapodyterium.ReadingapodyteriumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更衣室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingapodyteriumHostTest {

    @Test
    fun `fresh host starts empty with zero order and not cluttered`() {
        val h = ReadingapodyteriumHost()
        assertEquals(ApodyteriumStage.Empty, h.stage)
        assertEquals(0f, h.state.order, 1e-6f)
        assertFalse(h.state.cluttered)
    }

    @Test
    fun `set lockers lands ready with configured lockers`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(6))
        assertEquals(ApodyteriumStage.Ready, h.stage)
        assertEquals(6, h.state.spec.lockers)
    }

    @Test
    fun `one locker and full bench computes full order`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(1))
        h.dispatch(ApodyteriumEvent.SetBench(2400))
        assertEquals(1f, h.state.order, 1e-6f)
        assertEquals(ApodyteriumStage.Ready, h.stage)
    }

    @Test
    fun `twelve lockers and short bench computes low order`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(12))
        h.dispatch(ApodyteriumEvent.SetBench(400))
        assertEquals(0.0833f, h.state.order, 1e-3f)
    }

    @Test
    fun `mid values compute locked order`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(6))
        h.dispatch(ApodyteriumEvent.SetBench(1400))
        assertEquals(0.5644f, h.state.order, 1e-3f)
    }

    @Test
    fun `lockers below one and above twelve both clamp`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(0))
        assertEquals(1, h.state.spec.lockers)
        h.dispatch(ApodyteriumEvent.SetLockers(15))
        assertEquals(12, h.state.spec.lockers)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ApodyteriumStage.Degraded, h.stage)
    }

    @Test
    fun `bench below four-hundred and above two-forty-hundred both clamp`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(6))
        h.dispatch(ApodyteriumEvent.SetBench(200))
        assertEquals(400, h.state.spec.benchMm)
        h.dispatch(ApodyteriumEvent.SetBench(3000))
        assertEquals(2400, h.state.spec.benchMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `ten lockers marks cluttered and counts`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(10))
        h.dispatch(ApodyteriumEvent.SetBench(1200))
        assertTrue(h.state.cluttered)
        assertEquals(1, h.stats.clutteredCount)
        assertEquals(ApodyteriumStage.Degraded, h.stage)
        assertEquals(ApodyteriumMark.CLUTTERED, h.lastMark)
    }

    @Test
    fun `nine lockers stays not cluttered`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(9))
        h.dispatch(ApodyteriumEvent.SetBench(1200))
        assertFalse(h.state.cluttered)
        assertEquals(0, h.stats.clutteredCount)
    }

    @Test
    fun `repeated same lockers is idempotent and state unchanged`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(6))
        val before = h.state.order
        h.dispatch(ApodyteriumEvent.SetLockers(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ApodyteriumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.order, 1e-6f)
        assertEquals(6, h.state.spec.lockers)
    }

    @Test
    fun `repeated same bench is idempotent`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(6))
        h.dispatch(ApodyteriumEvent.SetBench(1400))
        h.dispatch(ApodyteriumEvent.SetBench(1400))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1400, h.state.spec.benchMm)
    }

    @Test
    fun `set bench before lockers is rejected`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetBench(1400))
        assertEquals(ApodyteriumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ApodyteriumMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.benchMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(0))
        h.dispatch(ApodyteriumEvent.SetBench(3000))
        h.dispatch(ApodyteriumEvent.Reset)
        assertEquals(ApodyteriumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.lockers)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingapodyteriumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `cluttered clears when lockers reduced`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(10))
        h.dispatch(ApodyteriumEvent.SetBench(1200))
        assertTrue(h.state.cluttered)
        h.dispatch(ApodyteriumEvent.SetLockers(6))
        assertFalse(h.state.cluttered)
        assertEquals(1, h.stats.clutteredCount)
        assertEquals(0.5227f, h.state.order, 1e-3f)
        assertEquals(ApodyteriumStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(6))
        h.dispatch(ApodyteriumEvent.SetBench(1400))
        h.dispatch(ApodyteriumEvent.SetBench(1400))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `repeated bench keeps cluttered count without double count`() {
        val h = ReadingapodyteriumHost()
        h.dispatch(ApodyteriumEvent.SetLockers(10))
        h.dispatch(ApodyteriumEvent.SetBench(1200))
        h.dispatch(ApodyteriumEvent.SetBench(1300))
        assertTrue(h.state.cluttered)
        assertEquals(1, h.stats.clutteredCount)
    }
}
