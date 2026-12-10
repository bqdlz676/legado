package io.legado.app.core.host.goalweek

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** goalweek 七日汇总纯 JVM 单测；整数口径，断言均为具体值。 */
class GoalweekHostTest {

    private fun entry(day: Int, amount: Int) = WeekEntry(dayIndex = day, amount = amount)

    private fun hostWith(entries: List<WeekEntry>, goal: Int): GoalweekHost {
        val host = GoalweekHost()
        host.accept(WeekEvent.DataReady(entries, goal))
        return host
    }

    @Test
    fun `seven days half goal gives five hundred per mille and total`() {
        val entries = (0..6).map { entry(it, 500) }
        val state = hostWith(entries, 7000).accept(WeekEvent.Compile(nowMs = 0L)).state
        assertEquals(3500, state.totalAmount)
        assertEquals(500, state.ratePerMille)
        assertEquals(7, state.dayCount)
    }

    @Test
    fun `best day picks largest amount`() {
        val entries = listOf(entry(0, 300), entry(1, 900), entry(2, 500))
        val state = hostWith(entries, 7000).accept(WeekEvent.Compile(nowMs = 0L)).state
        assertEquals(1, state.bestDayIndex)
        assertEquals(900, state.bestAmount)
    }

    @Test
    fun `best day tie picks smaller day index`() {
        val entries = listOf(entry(0, 800), entry(2, 800), entry(1, 600))
        val state = hostWith(entries, 7000).accept(WeekEvent.Compile(nowMs = 0L)).state
        assertEquals(0, state.bestDayIndex)
        assertEquals(800, state.bestAmount)
    }

    @Test
    fun `gap days list holds entries below daily quota`() {
        val entries = listOf(entry(0, 1000), entry(1, 900), entry(2, 1000))
        val state = hostWith(entries, 7000).accept(WeekEvent.Compile(nowMs = 0L)).state
        assertEquals(listOf(1), state.gapDays)
    }

    @Test
    fun `over goal clamps rate to two thousand and degrade`() {
        val entries = (0..6).map { entry(it, 3000) }
        val host = hostWith(entries, 7000)
        val result = host.accept(WeekEvent.Compile(nowMs = 0L))
        assertEquals(WeekMark.Degraded, result.mark)
        assertEquals(WeekStage.Degraded, host.stage())
        assertEquals(2000, result.state.ratePerMille)
    }

    @Test
    fun `empty entries enters empty source`() {
        val host = hostWith(emptyList(), 7000)
        val result = host.accept(WeekEvent.Compile(nowMs = 0L))
        assertEquals(WeekMark.EmptySource, result.mark)
        assertEquals(WeekStage.Empty, host.stage())
        assertEquals(-1, result.state.bestDayIndex)
        assertEquals(0, result.state.bestAmount)
    }

    @Test
    fun `zero weekly goal enters empty source`() {
        val entries = listOf(entry(0, 100), entry(1, 200))
        val host = hostWith(entries, 0)
        val result = host.accept(WeekEvent.Compile(nowMs = 0L))
        assertEquals(WeekMark.EmptySource, result.mark)
        assertEquals(WeekStage.Empty, host.stage())
    }

    @Test
    fun `negative amount fails invalid`() {
        val entries = listOf(entry(0, -10), entry(1, 200))
        val host = hostWith(entries, 7000)
        val result = host.accept(WeekEvent.Compile(nowMs = 0L))
        assertEquals(WeekMark.Invalid, result.mark)
        assertEquals(WeekStage.Failed, host.stage())
        assertEquals(0, result.state.totalAmount)
    }

    @Test
    fun `negative weekly goal fails invalid`() {
        val entries = listOf(entry(0, 100))
        val host = hostWith(entries, -7000)
        val result = host.accept(WeekEvent.Compile(nowMs = 0L))
        assertEquals(WeekMark.Invalid, result.mark)
        assertEquals(WeekStage.Failed, host.stage())
    }

    @Test
    fun `duplicate day index skipped and degrade`() {
        val entries = listOf(entry(0, 400), entry(0, 700), entry(1, 500))
        val result = hostWith(entries, 7000).accept(WeekEvent.Compile(nowMs = 0L))
        assertEquals(WeekMark.Degraded, result.mark)
        assertEquals(2, result.state.dayCount)
        // 去重保留首条 day0=400，day1=500；total=400+500=900（Host.kt:82）
        assertEquals(900, result.state.totalAmount)
    }

    @Test
    fun `reset clears snapshot`() {
        val entries = listOf(entry(0, 1000), entry(1, 900))
        val host = hostWith(entries, 7000)
        host.accept(WeekEvent.Compile(nowMs = 0L))
        host.accept(WeekEvent.Reset)
        assertEquals(WeekStage.Empty, host.stage())
        assertEquals(-1, host.snapshot().bestDayIndex)
        assertEquals(0, host.snapshot().totalAmount)
    }

    @Test
    fun `stats bucket records source days gaps and best amount`() {
        val entries = listOf(entry(0, 1000), entry(1, 900), entry(2, 1000))
        val host = hostWith(entries, 7000)
        host.accept(WeekEvent.Compile(nowMs = 0L))
        val s = host.stats().snapshot()
        assertEquals(3, s["sourceDays"])
        assertEquals(2900, s["totalAmount"])
        assertEquals(1, s["gapCount"])
        assertEquals(1000, s["bestAmount"])
    }

    @Test
    fun `snapshot copy immutable after re ready`() {
        val first = listOf(entry(0, 300), entry(1, 400))
        val host = hostWith(first, 7000)
        host.accept(WeekEvent.Compile(nowMs = 0L))
        val snap = host.snapshot()
        host.accept(WeekEvent.DataReady(listOf(entry(2, 900)), 7000))
        host.accept(WeekEvent.Compile(nowMs = 0L))
        assertEquals(700, snap.totalAmount)
        assertEquals(900, host.snapshot().totalAmount)
    }

    @Test
    fun `all zero amounts best day is first index and all are gaps`() {
        val entries = listOf(entry(1, 0), entry(0, 0))
        val state = hostWith(entries, 7000).accept(WeekEvent.Compile(nowMs = 0L)).state
        assertEquals(0, state.bestDayIndex)
        assertEquals(0, state.bestAmount)
        assertTrue(state.gapDays.contains(0))
        assertTrue(state.gapDays.contains(1))
    }

    // 边界 · 完成率恰为两千不触发钳制。
    @Test
    fun `rate exactly two thousand not clamped`() {
        val entries = listOf(entry(0, 14000))
        val host = hostWith(entries, 7000)
        val result = host.accept(WeekEvent.Compile(nowMs = 0L))
        assertEquals(WeekMark.Ok, result.mark)
        assertEquals(WeekStage.Ready, host.stage())
        assertEquals(2000, result.state.ratePerMille)
    }

    // 边界 · 当日量恰等于日均配额不算缺口。
    @Test
    fun `day at quota not counted gap`() {
        val entries = (0..6).map { entry(it, 1000) }
        val state = hostWith(entries, 7000).accept(WeekEvent.Compile(nowMs = 0L)).state
        assertTrue(state.gapDays.isEmpty())
        assertEquals(1000, state.ratePerMille)
    }
}
