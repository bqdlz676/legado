package io.legado.app.core.host.timefmt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 时长文本格式化纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class TimefmtHostTest {

    private fun format(totalSeconds: Int): TimefmtHost {
        val h = TimefmtHost()
        h.dispatch(FmtEvent.Format(FmtRule(totalSeconds), 1000L))
        return h
    }

    @Test
    fun `under one minute labels below min`() {
        val h = format(30)
        assertEquals(FmtBand.BELOW_MIN, h.state.outcome.band)
        assertEquals("不足 1 分", h.state.outcome.label)
        assertEquals(TimefmtStage.Ready, h.stage)
    }

    @Test
    fun `zero second labels below min and stays ready`() {
        val h = format(0)
        assertEquals(FmtBand.BELOW_MIN, h.state.outcome.band)
        assertEquals("不足 1 分", h.state.outcome.label)
    }

    @Test
    fun `minute band splits minute and second`() {
        val h = format(95)
        val out = h.state.outcome
        assertEquals(FmtBand.MINUTES, out.band)
        assertEquals(1, out.minutes)
        assertEquals(35, out.seconds)
        assertEquals("1 分 35 秒", out.label)
    }

    @Test
    fun `minute band drops exact minute second tail`() {
        val h = format(120)
        val out = h.state.outcome
        assertEquals("2 分 0 秒", out.label)
        assertEquals(0, out.seconds)
    }

    @Test
    fun `hour band splits hour and minute and truncates second`() {
        val h = format(3661)
        val out = h.state.outcome
        assertEquals(FmtBand.HOURS, out.band)
        assertEquals(1, out.hours)
        assertEquals(1, out.minutes)
        assertEquals(0, out.seconds)
        assertEquals("1 小时 1 分", out.label)
    }

    @Test
    fun `one hour boundary lands hour band`() {
        val h = format(3600)
        assertEquals(FmtBand.HOURS, h.state.outcome.band)
        assertEquals("1 小时 0 分", h.state.outcome.label)
    }

    @Test
    fun `fifty nine seconds stays below min`() {
        val h = format(59)
        assertEquals(FmtBand.BELOW_MIN, h.state.outcome.band)
        assertEquals("不足 1 分", h.state.outcome.label)
    }

    @Test
    fun `negative second enters failed`() {
        val h = format(-1)
        assertEquals(TimefmtStage.Failed, h.stage)
        assertEquals(FmtMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `upper bound truncates to capped band`() {
        val h = format(UPPER_BOUND_SECONDS)
        val out = h.state.outcome
        assertEquals(FmtBand.CAPPED, out.band)
        assertEquals(MAX_HOURS, out.hours)
        assertEquals(0, out.minutes)
        assertEquals("99 小时以上", out.label)
        assertEquals(TimefmtStage.Degraded, h.stage)
        assertEquals(FmtMark.CAPPED, h.lastMark)
    }

    @Test
    fun `huge duration keeps capped snapshot raw seconds`() {
        val h = format(400000)
        val out = h.state.outcome
        assertEquals(400000, out.totalSeconds)
        assertEquals(MAX_HOURS, out.hours)
        assertEquals(FmtBand.CAPPED, out.band)
    }

    @Test
    fun `reset returns to empty`() {
        val h = format(95)
        h.dispatch(FmtEvent.Reset)
        assertEquals(TimefmtStage.Empty, h.stage)
        assertEquals(0, h.state.outcome.totalSeconds)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = TimefmtHost()
        assertEquals(TimefmtStage.Empty, h.stage)
        assertEquals("", h.state.outcome.label)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = format(95)
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["formattedCount"])
        assertEquals(0, snap["cappedCount"])
    }

    // 主路径：时刻 0L 等号为非负下限，合法直出 Ready，快照时刻落零。
    @Test
    fun `zero now ms accepted lower bound`() {
        val h = TimefmtHost()
        h.dispatch(FmtEvent.Format(FmtRule(95), 0L))
        assertEquals(TimefmtStage.Ready, h.stage)
        assertEquals(0L, h.state.nowMs)
    }

    // 边界：恰 60 秒等号越过不足 1 分档，归分秒档，记 1 分 0 秒。
    @Test
    fun `sixty seconds equal boundary lands minutes`() {
        val h = format(SECONDS_PER_MINUTE)
        assertEquals(FmtBand.MINUTES, h.state.outcome.band)
        assertEquals("1 分 0 秒", h.state.outcome.label)
    }
}
