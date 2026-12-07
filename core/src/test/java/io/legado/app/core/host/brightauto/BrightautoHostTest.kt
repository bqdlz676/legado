package io.legado.app.core.host.brightauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 昼夜色温调度单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 时间一律 minuteOfDay 整数与 nowMs 入参，宿主不取系统时钟。
 */
class BrightautoHostTest {

    private fun host() = BrightautoHost()

    private fun readyHost(now: Int, ms: Long = 0L): BrightautoHost {
        val h = host()
        h.dispatch(BrightautoEvent.SetSchedule(360, 1140))
        h.dispatch(BrightautoEvent.SetNow(now, ms))
        return h
    }

    @Test
    fun `initial state is empty sentinel`() {
        val h = host()
        assertEquals(BrightautoStage.Empty, h.stage)
        assertFalse(h.state.night)
        assertEquals(0, h.state.warmth)
        assertEquals(0, h.state.progress)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `noon is day with zero warmth`() {
        val h = readyHost(720)
        assertFalse(h.state.night)
        assertEquals(0, h.state.warmth)
        assertEquals(0, h.state.progress)
        assertEquals(BrightautoMark.PLAIN, h.lastMark)
        assertEquals(BrightautoStage.Ready, h.stage)
    }

    @Test
    fun `late night is night with full warmth`() {
        val h = readyHost(1200)
        assertTrue(h.state.night)
        assertEquals(1000, h.state.warmth)
        assertEquals(0, h.state.progress)
        assertEquals(BrightautoMark.NIGHT, h.lastMark)
        assertEquals(1, h.stats.nightCount)
    }

    @Test
    fun `early dawn is still night`() {
        val h = readyHost(300)
        assertTrue(h.state.night)
        assertEquals(1000, h.state.warmth)
    }

    @Test
    fun `evening transition interpolates warmth by progress`() {
        val h = readyHost(1110)
        assertFalse(h.state.night)
        assertEquals(25, h.state.progress)
        assertEquals(250, h.state.warmth)
        assertEquals(BrightautoMark.TRANSITION, h.lastMark)
        assertEquals(1, h.stats.transitionCount)
    }

    @Test
    fun `morning transition interpolates warmth downward`() {
        val h = readyHost(390)
        assertFalse(h.state.night)
        assertEquals(75, h.state.progress)
        assertEquals(250, h.state.warmth)
        assertEquals(BrightautoMark.TRANSITION, h.lastMark)
    }

    @Test
    fun `sunset boundary enters night at full warmth`() {
        val h = readyHost(1140)
        assertTrue(h.state.night)
        assertEquals(1000, h.state.warmth)
        assertEquals(0, h.state.progress)
    }

    @Test
    fun `now minute above upper bound clamps to last minute`() {
        val h = host()
        h.dispatch(BrightautoEvent.SetSchedule(360, 1140))
        h.dispatch(BrightautoEvent.SetNow(1500, 0L))
        assertEquals(1439, h.state.nowMinute)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BrightautoStage.Degraded, h.stage)
    }

    @Test
    fun `reversed schedule fails with reason`() {
        val h = host()
        h.dispatch(BrightautoEvent.SetSchedule(1140, 360))
        assertEquals(BrightautoStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `sunrise out of range fails`() {
        val h = host()
        h.dispatch(BrightautoEvent.SetSchedule(1500, 1140))
        assertEquals(BrightautoStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed stage rejects later schedule events`() {
        val h = host()
        h.dispatch(BrightautoEvent.SetSchedule(1140, 360))
        h.dispatch(BrightautoEvent.SetNow(720, 0L))
        assertEquals(BrightautoStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `now ms baseline is retained in snapshot`() {
        val h = readyHost(720, 123456L)
        assertEquals(123456L, h.state.nowMs)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = readyHost(1200)
        h.dispatch(BrightautoEvent.Reset)
        assertEquals(BrightautoStage.Empty, h.stage)
        assertFalse(h.state.night)
        assertEquals(0, h.state.warmth)
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = readyHost(1110)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["transitionCount"])
        val emptySnap = BrightautoStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
