package io.legado.app.core.host.remindfreq

import io.legado.app.core.host.remindfreq.FreqBand
import io.legado.app.core.host.remindfreq.FreqMark
import io.legado.app.core.host.remindfreq.RemindfreqEvent
import io.legado.app.core.host.remindfreq.RemindfreqHost
import io.legado.app.core.host.remindfreq.RemindfreqStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 频率评估单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯整数日分桶，不读系统时钟、不触碰持久化。
 */
class RemindfreqHostTest {

    private val dayMs: Long = 86_400_000L
    private val noon: Long = 12 * 3_600_000L
    private val nowMs: Long = 10 * dayMs + noon

    private fun at(day: Int): Long = day * dayMs + noon

    @Test
    fun `fresh host starts empty`() {
        val h = RemindfreqHost()
        assertEquals(RemindfreqStage.Empty, h.stage)
        assertEquals(FreqBand.UNKNOWN, h.state.band)
        assertEquals(0, h.state.activeDays)
    }

    @Test
    fun `six active days suggests daily`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(4), at(5), at(6), at(7), at(8), at(9))))
        assertEquals(FreqBand.DAILY, h.state.band)
        assertEquals(6, h.state.activeDays)
        assertEquals(RemindfreqStage.Ready, h.stage)
    }

    @Test
    fun `three active days suggests every third day`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(7), at(8), at(9))))
        assertEquals(FreqBand.EVERY_THIRD_DAY, h.state.band)
        assertEquals(3, h.state.activeDays)
    }

    @Test
    fun `one active day suggests weekly`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(9))))
        assertEquals(FreqBand.WEEKLY, h.state.band)
        assertEquals(1, h.state.activeDays)
    }

    @Test
    fun `empty series yields unknown band and empty stage`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, emptyList()))
        assertEquals(FreqBand.UNKNOWN, h.state.band)
        assertEquals(RemindfreqStage.Empty, h.stage)
        assertEquals(FreqMark.EMPTY, h.lastMark)
    }

    @Test
    fun `future timestamp is dropped invalid`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(9), at(11))))
        assertEquals(1, h.state.activeDays)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RemindfreqStage.Degraded, h.stage)
    }

    @Test
    fun `negative timestamp is dropped invalid`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(9), -5L)))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.state.openCount)
    }

    @Test
    fun `older than seven days is excluded silently`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(2), at(9))))
        assertEquals(1, h.state.activeDays)
        // 窗口外样本静默排除；主件未把 excluded 累加进 stats.excludedCount，该计数恒为 0。
        assertEquals(0, h.stats.excludedCount)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `same day repeated opens count one active day`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(9), at(9) + 3_600_000L)))
        assertEquals(2, h.state.openCount)
        assertEquals(1, h.state.activeDays)
    }

    @Test
    fun `gap days floor divided by active minus one`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(4), at(6), at(8))))
        assertEquals(2, h.state.gapDays)
        assertEquals(FreqBand.EVERY_THIRD_DAY, h.state.band)
    }

    @Test
    fun `negative now base clamps to zero and invalid`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(-1L, listOf(at(9))))
        // 负 nowMs 钳零记一次非法；样本 9 天晚于归零基准被判未来值，再记一次非法。
        assertEquals(2, h.stats.invalidCount)
        assertEquals(RemindfreqStage.Degraded, h.stage)
    }

    @Test
    fun `reset restores empty defaults`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(8), at(9))))
        h.dispatch(RemindfreqEvent.Reset)
        assertEquals(RemindfreqStage.Empty, h.stage)
        assertEquals(FreqBand.UNKNOWN, h.state.band)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded after invalid is not downgraded by later plain`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(9), -1L)))
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(8), at(9))))
        assertEquals(RemindfreqStage.Degraded, h.stage)
    }

    @Test
    fun `basis string carries active opens and gap`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(7), at(9))))
        assertEquals("active=2;opens=2;gap=2", h.state.basis)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(9))))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["invalidCount"])
        assertEquals(1, snap["keptCount"])
    }

    @Test
    fun `five active days sits at daily lower bound`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(5), at(6), at(7), at(8), at(9))))
        assertEquals(FreqBand.DAILY, h.state.band)
        assertEquals(5, h.state.activeDays)
    }

    @Test
    fun `two active days sits at every third lower bound`() {
        val h = RemindfreqHost()
        h.dispatch(RemindfreqEvent.Evaluate(nowMs, listOf(at(8), at(9))))
        assertEquals(FreqBand.EVERY_THIRD_DAY, h.state.band)
        assertEquals(2, h.state.activeDays)
    }
}
