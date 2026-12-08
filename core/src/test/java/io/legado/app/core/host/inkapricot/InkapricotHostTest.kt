package io.legado.app.core.host.inkapricot

import io.legado.app.core.host.inkapricot.InkapricotEvent
import io.legado.app.core.host.inkapricot.InkapricotHost
import io.legado.app.core.host.inkapricot.InkapricotMark
import io.legado.app.core.host.inkapricot.InkapricotStage
import io.legado.app.core.host.inkapricot.InkapricotStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨杏状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkapricotHostTest {

    @Test
    fun `fresh host starts empty with zero balance and not piled`() {
        val h = InkapricotHost()
        assertEquals(InkapricotStage.Empty, h.stage)
        assertEquals(0f, h.state.balance, 1e-4f)
        assertFalse(h.state.piled)
    }

    @Test
    fun `set fruits seeds condition and leaves host non empty`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        assertTrue(h.stage != InkapricotStage.Empty)
        assertEquals(5, h.state.spec.fruitCount)
    }

    @Test
    fun `ideal fruits and half dot compute point eight balance without pile`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(0.5f))
        // (1−0)×0.6 + (1−0.5)×0.4 = 0.6 + 0.2 = 0.8，不判堆叠。
        assertEquals(0.8f, h.state.balance, 1e-4f)
        assertFalse(h.state.piled)
        assertEquals(InkapricotStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `heavy dot piles apricots and degrades`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(0.9f))
        // 0.9 > 0.85 判堆叠。
        assertTrue(h.state.piled)
        assertEquals(1, h.stats.piledCount)
        assertEquals(InkapricotMark.PILED, h.lastMark)
        assertEquals(InkapricotStage.Degraded, h.stage)
        assertEquals(0.64f, h.state.balance, 1e-3f)
    }

    @Test
    fun `dot eighty five does not pile`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(0.85f))
        // 严格大于才堆叠，闸门等号不成立。
        assertFalse(h.state.piled)
        assertEquals(InkapricotStage.Ready, h.stage)
    }

    @Test
    fun `dot eighty six piles`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(0.86f))
        assertTrue(h.state.piled)
        assertEquals(1, h.stats.piledCount)
    }

    @Test
    fun `fruits below one clamps to one`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(0))
        assertEquals(1, h.state.spec.fruitCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkapricotMark.CLAMPED, h.lastMark)
        assertEquals(InkapricotStage.Degraded, h.stage)
    }

    @Test
    fun `fruits above twelve clamps to twelve`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(15))
        assertEquals(12, h.state.spec.fruitCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dot below zero clamps to zero`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(-0.2f))
        assertEquals(0f, h.state.spec.dotDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1f, h.state.balance, 1e-4f)
    }

    @Test
    fun `dot above one clamps to one`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(1.3f))
        assertEquals(1f, h.state.spec.dotDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same fruits and dot is idempotent`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(0.5f))
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkapricotMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.8f, h.state.balance, 1e-4f)
    }

    @Test
    fun `dot before fruits is rejected and stays empty`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetDot(0.5f))
        assertEquals(InkapricotStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkapricotMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite dot enters failed and later events are rejected`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(Float.POSITIVE_INFINITY))
        assertEquals(InkapricotStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkapricotEvent.SetFruits(6))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkapricotMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(0.5f))
        h.dispatch(InkapricotEvent.Reset)
        assertEquals(InkapricotStage.Empty, h.stage)
        assertEquals(0f, h.state.balance, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(15))
        h.dispatch(InkapricotEvent.SetFruits(15))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkapricotStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `nan dot enters failed and names field`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(Float.NaN))
        assertEquals(InkapricotStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("墨密"))
        assertEquals(InkapricotMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset after failed clears reason and returns empty`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(Float.POSITIVE_INFINITY))
        h.dispatch(InkapricotEvent.Reset)
        assertEquals(InkapricotStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkapricotMark.PLAIN, h.lastMark)
    }

    @Test
    fun `ideal fruits and zero dot saturates balance at one`() {
        val h = InkapricotHost()
        h.dispatch(InkapricotEvent.SetFruits(5))
        h.dispatch(InkapricotEvent.SetDot(0f))
        assertEquals(1f, h.state.balance, 1e-4f)
        assertFalse(h.state.piled)
    }
}
