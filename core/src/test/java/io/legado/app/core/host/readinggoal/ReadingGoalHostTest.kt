package io.legado.app.core.host.readinggoal

import io.legado.app.core.host.readinggoal.GoalTarget
import io.legado.app.core.host.readinggoal.ReadingGoalEvent
import io.legado.app.core.host.readinggoal.ReadingGoalHost
import io.legado.app.core.host.readinggoal.ReadingGoalMark
import io.legado.app.core.host.readinggoal.ReadingGoalStage
import io.legado.app.core.host.readinggoal.ReadingGoalStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readinggoal 阅读目标状态机纯 JVM 单测。
 *
 * 判据回源派单 W-405 §B：目标双向钳制、负分钟非法、当日达成只计一次、
 * 跨日连续天数更新、月度达成计数、四态显式。断言按字段全等比对，改坏即红。
 */
class ReadingGoalHostTest {

    private fun hostWithTarget(minutes: Int = 30, books: Int = 3): ReadingGoalHost {
        val host = ReadingGoalHost()
        host.accept(ReadingGoalEvent.SetTarget(GoalTarget(minutes, books)))
        return host
    }

    // §B 判据 1 · minutesPerDay 低于下界钳到 1，计 clamped。
    @Test
    fun `set target clamps minutes below lower bound`() {
        val host = ReadingGoalHost()
        host.accept(ReadingGoalEvent.SetTarget(GoalTarget(0, 5)))
        assertEquals(1, host.state().target!!.minutesPerDay)
        assertEquals(1, host.stats().clamped)
    }

    // §B 判据 1 · minutesPerDay 高于上界钳到 600，计 clamped。
    @Test
    fun `set target clamps minutes above upper bound`() {
        val host = ReadingGoalHost()
        host.accept(ReadingGoalEvent.SetTarget(GoalTarget(700, 5)))
        assertEquals(600, host.state().target!!.minutesPerDay)
        assertEquals(1, host.stats().clamped)
    }

    // §B 判据 1 · booksPerMonth 双向钳到 [0, 100]。
    @Test
    fun `set target clamps books below zero and above hundred`() {
        val host = ReadingGoalHost()
        host.accept(ReadingGoalEvent.SetTarget(GoalTarget(30, -3)))
        assertEquals(0, host.state().target!!.booksPerMonth)
        host.accept(ReadingGoalEvent.SetTarget(GoalTarget(30, 120)))
        assertEquals(100, host.state().target!!.booksPerMonth)
        assertEquals(2, host.stats().clamped)
    }

    // §B 判据 2 · AddMinutes 负数计非法，当日分钟数不变。
    @Test
    fun `add minutes negative invalid and unchanged`() {
        val host = hostWithTarget()
        val result = host.accept(ReadingGoalEvent.AddMinutes(-15))
        assertEquals(ReadingGoalMark.INVALID, result.mark)
        assertTrue(result.reason != null)
        assertEquals(0, host.state().todayMinutes)
        assertEquals(1, host.stats().invalid)
    }

    // §B 判据 2 · AddMinutes 正数累加进当日进度。
    @Test
    fun `add minutes positive accumulates`() {
        val host = hostWithTarget()
        host.accept(ReadingGoalEvent.AddMinutes(20))
        assertEquals(20, host.state().todayMinutes)
    }

    // §B 判据 3 · 达到当日目标置 achieved；同日再补分钟不重复计达成。
    @Test
    fun `reaching day goal sets achieved and counts once`() {
        val host = hostWithTarget(minutes = 30)
        host.accept(ReadingGoalEvent.AddMinutes(30))
        assertTrue(host.state().achieved)
        assertEquals(1, host.stats().achieved)
        host.accept(ReadingGoalEvent.AddMinutes(10))
        assertTrue(host.state().achieved)
        assertEquals(1, host.stats().achieved)
    }

    // §B 判据 5 · BookFinished 累加本月读完本数。
    @Test
    fun `book finished increments month finished`() {
        val host = hostWithTarget(books = 3)
        host.accept(ReadingGoalEvent.BookFinished)
        assertEquals(1, host.state().monthFinished)
    }

    // §B 判据 5 · 读完本数达到月度目标计 monthDone；超出不重复计。
    @Test
    fun `reaching monthly target counts month done`() {
        val host = hostWithTarget(books = 2)
        host.accept(ReadingGoalEvent.BookFinished)
        assertEquals(0, host.stats().monthDone)
        host.accept(ReadingGoalEvent.BookFinished)
        assertEquals(1, host.stats().monthDone)
        host.accept(ReadingGoalEvent.BookFinished)
        assertEquals(1, host.stats().monthDone)
    }

    // §B 判据 4 · 昨日达标：NewDay 后 streakDays +1，当日进度清零、achieved 归 false。
    @Test
    fun `new day increments streak when yesterday achieved`() {
        val host = hostWithTarget(minutes = 30)
        host.accept(ReadingGoalEvent.AddMinutes(30))
        host.accept(ReadingGoalEvent.NewDay)
        assertEquals(1, host.state().streakDays)
        assertEquals(0, host.state().todayMinutes)
        assertFalse(host.state().achieved)
    }

    // §B 判据 4 · 昨日未达标：NewDay 后 streakDays 归 0。
    @Test
    fun `new day resets streak when yesterday not achieved`() {
        val host = hostWithTarget(minutes = 30)
        host.accept(ReadingGoalEvent.AddMinutes(10))
        host.accept(ReadingGoalEvent.NewDay)
        assertEquals(0, host.state().streakDays)
    }

    // §B 判据 6 · 未设目标为 Empty；合法目标进 Ready；钳制后进 Degraded。
    @Test
    fun `stage empty ready and degraded by target history`() {
        val fresh = ReadingGoalHost()
        assertEquals(ReadingGoalStage.Empty, fresh.stage())
        hostWithTarget().accept(ReadingGoalEvent.AddMinutes(5))
        assertEquals(ReadingGoalStage.Ready, hostWithTarget().stage())
        val clamped = ReadingGoalHost()
        clamped.accept(ReadingGoalEvent.SetTarget(GoalTarget(999, -1)))
        assertEquals(ReadingGoalStage.Degraded, clamped.stage())
    }

    // §B 判据 2 · 未设目标时 AddMinutes 被驳回，不改快照。
    @Test
    fun `add minutes before target rejected`() {
        val host = ReadingGoalHost()
        val result = host.accept(ReadingGoalEvent.AddMinutes(10))
        assertEquals(ReadingGoalMark.REJECTED, result.mark)
        assertEquals(0, host.state().todayMinutes)
        assertEquals(1, host.stats().rejected)
    }

    // §B 判据 6 · Reset 回到未设目标初始态；累计统计不清零。
    @Test
    fun `reset clears target and counters while stats retained`() {
        val host = hostWithTarget()
        host.accept(ReadingGoalEvent.AddMinutes(20))
        host.accept(ReadingGoalEvent.Reset)
        assertNull(host.state().target)
        assertEquals(0, host.state().todayMinutes)
        assertEquals(0, host.state().monthFinished)
        assertTrue(host.stats().events >= 2)
    }

    // 对账：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = hostWithTarget()
        host.accept(ReadingGoalEvent.BookFinished)
        val stats = host.stats()
        assertEquals(0, stats.clamped)
        assertFalse(ReadingGoalStats.Empty === stats)
        assertEquals(0, ReadingGoalStats.Empty.snapshot()["achieved"])
        assertTrue(stats.snapshot().containsKey("monthDone"))
    }

    // 主路径：设目标 + 加分钟 + 读完三条事件，events=3。
    @Test
    fun `event total accumulates across events`() {
        val host = hostWithTarget()
        host.accept(ReadingGoalEvent.AddMinutes(20))
        host.accept(ReadingGoalEvent.BookFinished)
        assertEquals(3, host.stats().events)
    }

    // 边界：未设目标时 BookFinished 被驳回，本月读完数保持 0。
    @Test
    fun `book finished before target rejected`() {
        val host = ReadingGoalHost()
        val result = host.accept(ReadingGoalEvent.BookFinished)
        assertEquals(ReadingGoalMark.REJECTED, result.mark)
        assertEquals(0, host.state().monthFinished)
        assertEquals(1, host.stats().rejected)
    }
}
