package io.legado.app.core.host.bleedstop

import io.legado.app.core.host.bleedstop.BleedstopHost
import io.legado.app.core.host.bleedstop.StopEvent
import io.legado.app.core.host.bleedstop.StopMark
import io.legado.app.core.host.bleedstop.StopStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 定型状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BleedstopHostTest {

    @Test
    fun `fresh host starts empty with zero radius and zero remaining`() {
        val h = BleedstopHost()
        assertEquals(StopStage.Empty, h.stage)
        assertEquals(0, h.state.radius)
        assertFalse(h.state.settled)
        assertEquals(0L, h.state.remainingMs)
    }

    @Test
    fun `two hundred millisecond progress gives radius four and eight hundred remaining`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 1000L, 20))
        h.dispatch(StopEvent.Observe(200L))
        assertEquals(200L, h.state.elapsedMs)
        assertEquals(4, h.state.radius)
        assertFalse(h.state.settled)
        assertEquals(800L, h.state.remainingMs)
    }

    @Test
    fun `five hundred millisecond progress gives radius ten and five hundred remaining`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 1000L, 20))
        h.dispatch(StopEvent.Observe(500L))
        assertEquals(10, h.state.radius)
        assertFalse(h.state.settled)
        assertEquals(500L, h.state.remainingMs)
    }

    @Test
    fun `eight hundred millisecond mark settles and leaves zero remaining`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 1000L, 20))
        h.dispatch(StopEvent.Observe(800L))
        assertEquals(16, h.state.radius)
        assertTrue(h.state.settled)
        assertEquals(0L, h.state.remainingMs)
        assertEquals(1, h.stats.settledCount)
        assertEquals(StopMark.SETTLED, h.lastMark)
    }

    @Test
    fun `one thousand millisecond reaches full radius and settled`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 1000L, 20))
        h.dispatch(StopEvent.Observe(1000L))
        assertEquals(20, h.state.radius)
        assertTrue(h.state.settled)
        assertEquals(0L, h.state.remainingMs)
    }

    @Test
    fun `short total settles at its own end before eight hundred threshold`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 500L, 20))
        h.dispatch(StopEvent.Observe(500L))
        assertTrue(h.state.settled)
        assertEquals(20, h.state.radius)
        assertEquals(0L, h.state.remainingMs)
    }

    @Test
    fun `observation beyond total clamps progress to full radius`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 500L, 20))
        h.dispatch(StopEvent.Observe(1500L))
        assertEquals(20, h.state.radius)
        assertTrue(h.state.settled)
        assertEquals(0L, h.state.remainingMs)
    }

    @Test
    fun `observation earlier than start is clock backward and keeps radius zero`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(1000L, 1000L, 20))
        h.dispatch(StopEvent.Observe(500L))
        assertEquals(1, h.stats.backwardCount)
        assertEquals(StopMark.CLOCK_BACKWARD, h.lastMark)
        assertEquals(StopStage.Degraded, h.stage)
        assertEquals(0, h.state.radius)
    }

    @Test
    fun `begin with zero total duration moves host to failed`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 0L, 20))
        assertEquals(StopStage.Failed, h.stage)
        assertEquals(StopMark.INVALID, h.lastMark)
    }

    @Test
    fun `invalidate moves host to failed with reason`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Invalidate("定型输入无法收口"))
        assertEquals(StopStage.Failed, h.stage)
        assertEquals(StopMark.INVALID, h.lastMark)
        assertEquals("定型输入无法收口", h.reason)
    }

    @Test
    fun `observation after failed is rejected and state unchanged`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Invalidate("坏数据"))
        h.dispatch(StopEvent.Observe(300L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(StopStage.Failed, h.stage)
        assertEquals(0, h.state.radius)
    }

    @Test
    fun `repeated same timestamp is idempotent`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 1000L, 20))
        h.dispatch(StopEvent.Observe(200L))
        h.dispatch(StopEvent.Observe(200L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(4, h.state.radius)
    }

    @Test
    fun `reset returns to empty while event totals persist`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 1000L, 20))
        h.dispatch(StopEvent.Observe(500L))
        h.dispatch(StopEvent.Reset)
        assertEquals(StopStage.Empty, h.stage)
        assertEquals(0, h.state.radius)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `seven hundred ninety nine is just under threshold with one two zero one remaining`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 2000L, 100))
        h.dispatch(StopEvent.Observe(799L))
        assertEquals(39, h.state.radius)
        assertFalse(h.state.settled)
        assertEquals(1201L, h.state.remainingMs)
    }

    @Test
    fun `eight hundred timestamp crosses settle threshold`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 2000L, 100))
        h.dispatch(StopEvent.Observe(800L))
        assertTrue(h.state.settled)
        assertEquals(0L, h.state.remainingMs)
    }

    @Test
    fun `zero max radius keeps radius zero at full progress`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Begin(0L, 1000L, 0))
        h.dispatch(StopEvent.Observe(500L))
        assertEquals(0, h.state.radius)
        assertFalse(h.state.settled)
    }

    @Test
    fun `observation before begin is rejected and stays empty`() {
        val h = BleedstopHost()
        h.dispatch(StopEvent.Observe(100L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(StopMark.REJECTED, h.lastMark)
        assertEquals(StopStage.Empty, h.stage)
    }
}
