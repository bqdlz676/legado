package io.legado.app.core.host.statstreak

import org.junit.Assert.assertEquals
import org.junit.Test

/** statstreak 连续天数纯 JVM 单测；纯函数入参，断言均为具体值。 */
class StatstreakHostTest {

    private fun day(day: Int, active: Boolean) = StreakDay(dayIndex = day, active = active)

    private fun seededHost(records: List<StreakDay>): StatstreakHost {
        val host = StatstreakHost()
        host.accept(StreakEvent.DataReady(records))
        return host
    }

    @Test
    fun `three consecutive active days current and longest are three`() {
        val host = seededHost(listOf(day(0, true), day(1, true), day(2, true)))
        val result = host.accept(StreakEvent.Compile(nowDay = 2))
        assertEquals(StreakMark.Ok, result.mark)
        assertEquals(StreakStage.Ready, host.stage())
        assertEquals(3, result.snapshot.currentStreak)
        assertEquals(3, result.snapshot.longestStreak)
    }

    @Test
    fun `inactive today gives current streak zero`() {
        val host = seededHost(listOf(day(0, true), day(1, true), day(2, false)))
        val snapshot = host.accept(StreakEvent.Compile(nowDay = 2)).snapshot
        assertEquals(0, snapshot.currentStreak)
        assertEquals(2, snapshot.longestStreak)
    }

    @Test
    fun `current streak counts back from now day across active days`() {
        val host = seededHost(listOf(day(4, true), day(5, true), day(6, true)))
        assertEquals(2, host.accept(StreakEvent.Compile(nowDay = 5)).snapshot.currentStreak)
    }

    @Test
    fun `longest streak takes longest segment after break`() {
        val host = seededHost(listOf(day(0, true), day(1, true), day(3, true), day(4, true), day(5, true)))
        assertEquals(3, host.accept(StreakEvent.Compile(nowDay = 5)).snapshot.longestStreak)
    }

    @Test
    fun `break days list holds inactive gaps inside active span`() {
        val host = seededHost(listOf(day(0, true), day(1, false), day(2, true)))
        val snapshot = host.accept(StreakEvent.Compile(nowDay = 2)).snapshot
        assertEquals(listOf(1), snapshot.breakDays)
        assertEquals(3, snapshot.coveredDays)
    }

    @Test
    fun `empty source snapshot is zero`() {
        val host = seededHost(emptyList())
        val result = host.accept(StreakEvent.Compile(nowDay = 4))
        assertEquals(StreakMark.EmptySource, result.mark)
        assertEquals(StreakStage.Empty, host.stage())
        assertEquals(0, result.snapshot.longestStreak)
        assertEquals(0, result.snapshot.currentStreak)
    }

    @Test
    fun `duplicate day index is skipped and degrade`() {
        val host = seededHost(listOf(day(0, true), day(0, false), day(1, true)))
        val result = host.accept(StreakEvent.Compile(nowDay = 1))
        assertEquals(StreakMark.Degraded, result.mark)
        assertEquals(StreakStage.Degraded, host.stage())
        assertEquals(2, result.snapshot.coveredDays)
        assertEquals(2, result.snapshot.longestStreak)
    }

    @Test
    fun `all duplicate records fail`() {
        val host = seededHost(listOf(day(2, true), day(2, true)))
        val result = host.accept(StreakEvent.Compile(nowDay = 2))
        assertEquals(StreakMark.Degraded, result.mark)
        assertEquals(StreakStage.Degraded, host.stage())
        assertEquals(1, result.snapshot.longestStreak)
    }

    @Test
    fun `reset clears snapshot`() {
        val host = seededHost(listOf(day(0, true), day(1, true)))
        host.accept(StreakEvent.Compile(nowDay = 1))
        host.accept(StreakEvent.Reset)
        assertEquals(0, host.snapshot().longestStreak)
        assertEquals(0, host.snapshot().currentStreak)
        assertEquals(StreakStage.Empty, host.stage())
    }

    @Test
    fun `snapshot stays immutable after re ready`() {
        val host = seededHost(listOf(day(0, true), day(1, true)))
        host.accept(StreakEvent.Compile(nowDay = 1))
        val snap = host.snapshot()
        host.accept(StreakEvent.DataReady(listOf(day(2, true))))
        host.accept(StreakEvent.Compile(nowDay = 2))
        assertEquals(2, snap.longestStreak)
        assertEquals(1, host.snapshot().longestStreak)
    }

    @Test
    fun `stats bucket counts streaks and breaks`() {
        val host = seededHost(listOf(day(0, true), day(1, false), day(2, true)))
        host.accept(StreakEvent.Compile(nowDay = 2))
        val s = host.stats().snapshot()
        assertEquals(3, s["sourceDays"])
        assertEquals(1, s["currentStreak"])
        assertEquals(1, s["longestStreak"])
        assertEquals(1, s["breakCount"])
    }

    @Test
    fun `inactive day outside active span is not a break`() {
        val host = seededHost(listOf(day(0, true), day(2, true), day(4, false)))
        val snapshot = host.accept(StreakEvent.Compile(nowDay = 4)).snapshot
        assertEquals(emptyList<Int>(), snapshot.breakDays)
    }

    @Test
    fun `single active day streak is one`() {
        val host = seededHost(listOf(day(7, true)))
        val snapshot = host.accept(StreakEvent.Compile(nowDay = 7)).snapshot
        assertEquals(1, snapshot.currentStreak)
        assertEquals(1, snapshot.longestStreak)
    }

    @Test
    fun `non consecutive active days each run length one`() {
        val host = seededHost(listOf(day(0, true), day(2, true), day(4, true)))
        val snapshot = host.accept(StreakEvent.Compile(nowDay = 4)).snapshot
        assertEquals(1, snapshot.longestStreak)
        assertEquals(1, snapshot.currentStreak)
        assertEquals(emptyList<Int>(), snapshot.breakDays)
    }

    @Test
    fun `all inactive records yield zero streaks and no breaks`() {
        val host = seededHost(listOf(day(0, false), day(1, false)))
        val snapshot = host.accept(StreakEvent.Compile(nowDay = 1)).snapshot
        assertEquals(0, snapshot.currentStreak)
        assertEquals(0, snapshot.longestStreak)
        assertEquals(emptyList<Int>(), snapshot.breakDays)
    }

    // 主路径：基准日活跃但前一日不在活跃集，当前连读止于基准日，长度 1。
    @Test
    fun `active today with gap before current streak one`() {
        val host = seededHost(listOf(day(4, true), day(6, true)))
        val snapshot = host.accept(StreakEvent.Compile(nowDay = 6)).snapshot
        assertEquals(1, snapshot.currentStreak)
        assertEquals(1, snapshot.longestStreak)
        assertEquals(emptyList<Int>(), snapshot.breakDays)
    }

    // 边界：两日连续活跃，历史最长连读压在 2 等号，当前连读同为 2。
    @Test
    fun `two day consecutive longest streak two`() {
        val host = seededHost(listOf(day(0, true), day(1, true)))
        val snapshot = host.accept(StreakEvent.Compile(nowDay = 1)).snapshot
        assertEquals(2, snapshot.longestStreak)
        assertEquals(2, snapshot.currentStreak)
    }
}
