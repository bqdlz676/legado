package io.legado.app.core.host.remindsched

import io.legado.app.core.host.remindsched.RemindschedEvent
import io.legado.app.core.host.remindsched.RemindschedHost
import io.legado.app.core.host.remindsched.RemindschedStage
import io.legado.app.core.host.remindsched.SchedMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 调度推算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯整数毫秒推算，不读系统时钟、不触碰持久化。
 */
class RemindschedHostTest {

    private val dayMs: Long = 86_400_000L
    private val hourMs: Long = 3_600_000L
    private val noon: Long = 12 * hourMs

    @Test
    fun `fresh host starts empty`() {
        val h = RemindschedHost()
        assertEquals(RemindschedStage.Empty, h.stage)
        assertEquals(0L, h.state.nextMs)
        assertFalse(h.state.configured)
    }

    @Test
    fun `future target fires same day`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 15, 0, 0, 0, 0, 0))
        assertEquals(RemindschedStage.Ready, h.stage)
        assertEquals(15 * hourMs, h.state.nextMs)
        assertEquals(0, h.state.daysAhead)
        assertEquals(SchedMark.PLAIN, h.lastMark)
        assertFalse(h.state.inDnd)
    }

    @Test
    fun `past target rolls to next day`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 8, 0, 0, 0, 0, 0))
        assertEquals(dayMs + 8 * hourMs, h.state.nextMs)
        assertEquals(1, h.state.daysAhead)
        assertEquals(SchedMark.ROLLED_DAY, h.lastMark)
        assertEquals(1, h.stats.rolledCount)
    }

    @Test
    fun `target inside dnd pushes to window end`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 13, 0, 12, 30, 14, 0))
        assertEquals(14 * hourMs, h.state.nextMs)
        assertTrue(h.state.inDnd)
        assertEquals(SchedMark.PUSHED_DND, h.lastMark)
        assertEquals(1, h.stats.pushedDndCount)
    }

    @Test
    fun `overnight wrapped dnd recognizes night half`() {
        val h = RemindschedHost()
        val night = 23 * hourMs + 30 * 60_000L
        h.dispatch(RemindschedEvent.Schedule(night, 23, 10, 23, 0, 7, 0))
        assertTrue(h.state.inDnd)
        assertEquals(SchedMark.PUSHED_DND, h.lastMark)
        assertTrue(h.state.nextMs > night)
    }

    @Test
    fun `invalid hour falls back to nine and degrades`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 25, 0, 0, 0, 0, 0))
        assertEquals(9, h.state.targetHour)
        assertEquals(0, h.state.targetMinute)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RemindschedStage.Degraded, h.stage)
        assertEquals(SchedMark.INVALID, h.lastMark)
    }

    @Test
    fun `invalid minute falls back to zero`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 9, 70, 0, 0, 0, 0))
        assertEquals(0, h.state.targetMinute)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `invalid dnd config closes window without push`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 13, 0, 25, 0, 14, 0))
        assertFalse(h.state.inDnd)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(13 * hourMs, h.state.nextMs)
    }

    @Test
    fun `negative now base clamps to zero`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(-1L, 9, 0, 0, 0, 0, 0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(9 * hourMs, h.state.nextMs)
    }

    @Test
    fun `target exactly equal to now tod rolls next day`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 12, 0, 0, 0, 0, 0))
        assertEquals(1, h.state.daysAhead)
        assertEquals(dayMs + noon, h.state.nextMs)
    }

    @Test
    fun `closed window start equal end has no dnd`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 13, 0, 8, 0, 8, 0))
        assertFalse(h.state.inDnd)
        assertEquals(0, h.stats.pushedDndCount)
    }

    @Test
    fun `next result is always later than now`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 6, 30, 0, 0, 0, 0))
        assertTrue(h.state.nextMs > noon)
    }

    @Test
    fun `reset restores empty defaults`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 15, 0, 0, 0, 0, 0))
        h.dispatch(RemindschedEvent.Reset)
        assertEquals(RemindschedStage.Empty, h.stage)
        assertEquals(0L, h.state.nextMs)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded after invalid is not downgraded by later plain`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 25, 0, 0, 0, 0, 0))
        h.dispatch(RemindschedEvent.Schedule(noon, 15, 0, 0, 0, 0, 0))
        assertEquals(RemindschedStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 15, 0, 0, 0, 0, 0))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["pushedDndCount"])
    }

    @Test
    fun `zero hour and minute stay valid at lower bound`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 0, 0, 0, 0, 0, 0))
        assertEquals(0, h.state.targetHour)
        assertEquals(0, h.state.targetMinute)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `hour twenty three and minute fifty nine stay valid at upper bound`() {
        val h = RemindschedHost()
        h.dispatch(RemindschedEvent.Schedule(noon, 23, 59, 0, 0, 0, 0))
        assertEquals(23, h.state.targetHour)
        assertEquals(59, h.state.targetMinute)
        assertEquals(0, h.stats.invalidCount)
    }
}
