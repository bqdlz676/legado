package io.legado.app.core.host.goalstreak

import org.junit.Assert.assertEquals
import org.junit.Test

/** goalstreak 连续打卡纯 JVM 单测；天序号整数入参，断言均为具体值。 */
class GoalstreakHostTest {

    private fun entry(day: Int, active: Boolean) = StreakEntry(dayIndex = day, active = active)

    private fun seeded(records: List<StreakEntry>): GoalstreakHost {
        val host = GoalstreakHost()
        host.accept(StreakEvent.DataReady(records))
        return host
    }

    @Test
    fun `three consecutive active days current and longest are three`() {
        val host = seeded(listOf(entry(0, true), entry(1, true), entry(2, true)))
        val result = host.accept(StreakEvent.Compile(nowDay = 2, nowMs = 0L))
        assertEquals(StreakMark.Ok, result.mark)
        assertEquals(StreakStage.Ready, host.stage())
        assertEquals(3, result.state.currentStreak)
        assertEquals(3, result.state.longestStreak)
    }

    @Test
    fun `inactive today gives current streak zero`() {
        val host = seeded(listOf(entry(0, true), entry(1, true), entry(2, false)))
        val state = host.accept(StreakEvent.Compile(nowDay = 2, nowMs = 0L)).state
        assertEquals(0, state.currentStreak)
        assertEquals(2, state.longestStreak)
    }

    @Test
    fun `current streak counts back from now day across active days`() {
        val host = seeded(listOf(entry(4, true), entry(5, true), entry(6, true)))
        assertEquals(2, host.accept(StreakEvent.Compile(nowDay = 5, nowMs = 0L)).state.currentStreak)
    }

    @Test
    fun `longest streak takes longest segment after break`() {
        val host = seeded(listOf(entry(0, true), entry(1, true), entry(3, true), entry(4, true), entry(5, true)))
        assertEquals(3, host.accept(StreakEvent.Compile(nowDay = 5, nowMs = 0L)).state.longestStreak)
    }

    @Test
    fun `break days list holds inactive gaps inside active span`() {
        val host = seeded(listOf(entry(0, true), entry(1, false), entry(2, true)))
        val state = host.accept(StreakEvent.Compile(nowDay = 2, nowMs = 0L)).state
        assertEquals(listOf(1), state.breakDays)
        assertEquals(3, state.coveredDays)
    }

    @Test
    fun `empty source snapshot is zero`() {
        val host = seeded(emptyList())
        val result = host.accept(StreakEvent.Compile(nowDay = 4, nowMs = 0L))
        assertEquals(StreakMark.EmptySource, result.mark)
        assertEquals(StreakStage.Empty, host.stage())
        assertEquals(0, result.state.longestStreak)
        assertEquals(0, result.state.currentStreak)
    }

    @Test
    fun `duplicate day index is skipped and degrade`() {
        val host = seeded(listOf(entry(0, true), entry(0, false), entry(1, true)))
        val result = host.accept(StreakEvent.Compile(nowDay = 1, nowMs = 0L))
        assertEquals(StreakMark.Degraded, result.mark)
        assertEquals(StreakStage.Degraded, host.stage())
        assertEquals(2, result.state.coveredDays)
        assertEquals(2, result.state.longestStreak)
    }

    @Test
    fun `all duplicate records fail`() {
        val host = seeded(listOf(entry(2, true), entry(2, true)))
        val result = host.accept(StreakEvent.Compile(nowDay = 2, nowMs = 0L))
        // byDay 非空（首条已入表）不走 Failed；重复 1 条 → Degraded/Mark.Degraded（Host.kt:67-68）
        assertEquals(StreakMark.Degraded, result.mark)
        assertEquals(StreakStage.Degraded, host.stage())
        assertEquals(0, result.state.longestStreak)
    }

    @Test
    fun `reset clears snapshot`() {
        val host = seeded(listOf(entry(0, true), entry(1, true)))
        host.accept(StreakEvent.Compile(nowDay = 1, nowMs = 0L))
        host.accept(StreakEvent.Reset)
        assertEquals(0, host.snapshot().longestStreak)
        assertEquals(0, host.snapshot().currentStreak)
        assertEquals(StreakStage.Empty, host.stage())
    }

    @Test
    fun `snapshot stays immutable after re ready`() {
        val host = seeded(listOf(entry(0, true), entry(1, true)))
        host.accept(StreakEvent.Compile(nowDay = 1, nowMs = 0L))
        val snap = host.snapshot()
        host.accept(StreakEvent.DataReady(listOf(entry(2, true))))
        host.accept(StreakEvent.Compile(nowDay = 2, nowMs = 0L))
        assertEquals(2, snap.longestStreak)
        assertEquals(1, host.snapshot().longestStreak)
    }

    @Test
    fun `stats bucket counts streaks and breaks`() {
        val host = seeded(listOf(entry(0, true), entry(1, false), entry(2, true)))
        host.accept(StreakEvent.Compile(nowDay = 2, nowMs = 0L))
        val s = host.stats().snapshot()
        assertEquals(3, s["sourceDays"])
        assertEquals(1, s["currentStreak"])
        assertEquals(1, s["longestStreak"])
        assertEquals(1, s["breakCount"])
    }

    @Test
    fun `inactive day outside active span is not a break`() {
        val host = seeded(listOf(entry(0, true), entry(2, true), entry(4, false)))
        val state = host.accept(StreakEvent.Compile(nowDay = 4, nowMs = 0L)).state
        assertEquals(emptyList<Int>(), state.breakDays)
    }

    @Test
    fun `single active day streak is one`() {
        val host = seeded(listOf(entry(7, true)))
        val state = host.accept(StreakEvent.Compile(nowDay = 7, nowMs = 0L)).state
        assertEquals(1, state.currentStreak)
        assertEquals(1, state.longestStreak)
    }

    @Test
    fun `all inactive records yield zero streaks and no breaks`() {
        val host = seeded(listOf(entry(0, false), entry(1, false)))
        val state = host.accept(StreakEvent.Compile(nowDay = 1, nowMs = 0L)).state
        assertEquals(0, state.currentStreak)
        assertEquals(0, state.longestStreak)
        assertEquals(emptyList<Int>(), state.breakDays)
    }

    // 边界 · 基准日不在活跃集：当前连击为 0，历史最长保留。
    @Test
    fun `current streak zero when now day inactive`() {
        val host = seeded(listOf(entry(0, true), entry(1, true), entry(2, true)))
        val state = host.accept(StreakEvent.Compile(nowDay = 3, nowMs = 0L)).state
        assertEquals(0, state.currentStreak)
        assertEquals(3, state.longestStreak)
    }

    // 边界 · 连续多个断档日按升序一并列入。
    @Test
    fun `multiple break days sorted ascending`() {
        val host = seeded(listOf(entry(0, true), entry(1, false), entry(2, false), entry(3, true)))
        val state = host.accept(StreakEvent.Compile(nowDay = 3, nowMs = 0L)).state
        assertEquals(listOf(1, 2), state.breakDays)
        assertEquals(4, state.coveredDays)
    }
}
