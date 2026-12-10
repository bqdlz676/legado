package io.legado.app.core.host.moonphase

import io.legado.app.core.host.moonphase.MoonphaseEvent
import io.legado.app.core.host.moonphase.MoonphaseHost
import io.legado.app.core.host.moonphase.MoonphaseRole
import io.legado.app.core.host.moonphase.MoonphaseStage
import io.legado.app.core.host.moonphase.MoonphaseStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月相状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MoonphaseHostTest {

    private fun host(): MoonphaseHost = MoonphaseHost()

    @Test
    fun `negative day index rejected`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(-1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(MoonphaseRole.REJECTED, h.lastMark)
        assertEquals(MoonphaseStage.Empty, h.stage)
    }

    @Test
    fun `waxing before fifteen`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(7L))
        assertEquals(7, h.state.ageDays)
        assertTrue(h.state.waxing)
        assertTrue(h.state.visible)
    }

    @Test
    fun `waning after fifteen`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(20L))
        assertEquals(20, h.state.ageDays)
        assertFalse(h.state.waxing)
        assertTrue(h.state.visible)
    }

    @Test
    fun `new moon at age zero invisible`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(0L))
        assertEquals(0, h.state.ageDays)
        assertFalse(h.state.visible)
        assertEquals(1, h.stats.newMoonCount)
        assertEquals(MoonphaseRole.NEW_MOON, h.lastMark)
        assertEquals(MoonphaseStage.Degraded, h.stage)
    }

    @Test
    fun `new moon at age twenty nine invisible`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(29L))
        assertEquals(29, h.state.ageDays)
        assertFalse(h.state.visible)
        assertEquals(1, h.stats.newMoonCount)
    }

    @Test
    fun `full moon at fourteen visible`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(14L))
        assertEquals(14, h.state.ageDays)
        assertTrue(h.state.visible)
        assertEquals(1, h.stats.fullMoonCount)
        assertEquals(MoonphaseRole.FULL_MOON, h.lastMark)
    }

    @Test
    fun `full moon at fifteen visible`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(15L))
        assertEquals(15, h.state.ageDays)
        assertTrue(h.state.visible)
        assertEquals(1, h.stats.fullMoonCount)
    }

    @Test
    fun `same day index idempotent`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(10L))
        val before = h.state.ageDays
        h.dispatch(MoonphaseEvent.SetDay(10L))
        assertEquals(before, h.state.ageDays)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(MoonphaseRole.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns empty`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(10L))
        h.dispatch(MoonphaseEvent.Reset)
        assertEquals(MoonphaseStage.Empty, h.stage)
        assertEquals(0L, h.state.spec.dayIndex)
        assertEquals(0, h.state.ageDays)
    }

    @Test
    fun `degraded stage after full moon`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(14L))
        assertEquals(MoonphaseStage.Degraded, h.stage)
    }

    @Test
    fun `age days stay within zero to twenty nine`() {
        val h = host()
        val samples = listOf(0L, 1L, 7L, 14L, 15L, 20L, 29L, 30L, 100L, 365L)
        for (idx in samples) {
            h.dispatch(MoonphaseEvent.SetDay(idx))
            assertTrue(h.state.ageDays in 0..29)
        }
    }

    @Test
    fun `set day replaces previous`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(3L))
        h.dispatch(MoonphaseEvent.SetDay(18L))
        assertEquals(18, h.state.ageDays)
        assertFalse(h.state.waxing)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(14L))
        h.dispatch(MoonphaseEvent.SetDay(14L))
        h.dispatch(MoonphaseEvent.SetDay(-1L))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["fullMoonCount"])
        assertEquals(1, snap["idempotentCount"])
        assertEquals(1, snap["rejectedCount"])
        val empty = MoonphaseStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `single accepted event counts success and total`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(7L))
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
        assertEquals(6, h.stats.snapshot().size)
    }

    @Test
    fun `large index mod normalizes into range`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(30L))
        assertTrue(h.state.ageDays in 0..29)
    }

    @Test
    fun `reset clears degraded and next set day returns ready`() {
        val h = host()
        h.dispatch(MoonphaseEvent.SetDay(14L))
        h.dispatch(MoonphaseEvent.Reset)
        h.dispatch(MoonphaseEvent.SetDay(7L))
        assertEquals(MoonphaseStage.Ready, h.stage)
        assertTrue(h.state.waxing)
    }
}
