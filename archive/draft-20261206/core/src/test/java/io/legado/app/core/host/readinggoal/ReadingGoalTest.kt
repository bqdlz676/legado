package io.legado.app.core.host.readinggoal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W566 阅读目标与打卡纯 JVM 单测：逐条对照派单判据，断言均为具体值——
 * 改坏行为即变红。org.junit 4；不引 kotlin.test，不触网络 / IO / 时钟 / 随机。
 */
class ReadingGoalTest {

    private fun host(goal: ReadingGoal = ReadingGoal(30, 20, 5)) = ReadingGoalHost(goal)

    // clamped · 分钟低于下界 5，钳到 5。
    @Test
    fun `clamp minutes below lower bound to five`() {
        val g = ReadingGoal(0, 30, 3).clamped()
        assertEquals(5, g.minutesPerDay)
    }

    // clamped · 分钟高于上界 720，钳到 720。
    @Test
    fun `clamp minutes above upper bound to seven hundred twenty`() {
        val g = ReadingGoal(9999, 30, 3).clamped()
        assertEquals(720, g.minutesPerDay)
    }

    // clamped · 页数下界 1、上界 500。
    @Test
    fun `clamp pages below one and above five hundred`() {
        assertEquals(1, ReadingGoal(30, -2, 3).clamped().pagesPerDay)
        assertEquals(500, ReadingGoal(30, 600, 3).clamped().pagesPerDay)
    }

    // clamped · 每周天数下界 1、上界 7。
    @Test
    fun `clamp days per week below one and above seven`() {
        assertEquals(1, ReadingGoal(30, 20, 0).clamped().daysPerWeek)
        assertEquals(7, ReadingGoal(30, 20, 9).clamped().daysPerWeek)
    }

    // 同日累加：第二次 record 叠进同日进度。
    @Test
    fun `record accumulates progress on same day`() {
        val h = host()
        h.record(DayProgress(0, 20, 10))
        h.record(DayProgress(0, 15, 8))
        val today = h.today(0)
        assertEquals(35, today!!.minutes)
        assertEquals(18, today.pages)
    }

    // 分钟达标：分钟到目标即 met，页未到也算达标。
    @Test
    fun `record met by minutes`() {
        val verdict = host().record(DayProgress(0, 30, 5))
        assertTrue(verdict.met)
        assertEquals(1f, verdict.minuteRatio, 1e-6f)
    }

    // 页达标：页到目标即 met，分钟未到也算达标。
    @Test
    fun `record met by pages`() {
        val verdict = host().record(DayProgress(0, 5, 20))
        assertTrue(verdict.met)
        assertEquals(1f, verdict.pageRatio, 1e-6f)
    }

    // 两项都不达标：met 为 false。
    @Test
    fun `record neither meets goal`() {
        val verdict = host().record(DayProgress(0, 10, 5))
        assertFalse(verdict.met)
        assertEquals(10f / 30f, verdict.minuteRatio, 1e-6f)
        assertEquals(5f / 20f, verdict.pageRatio, 1e-6f)
    }

    // 比例夹取：超额比例封顶 1；负分钟比例压到 0。
    @Test
    fun `ratio clamped to one over target and zero below zero`() {
        val over = host().record(DayProgress(0, 90, 60))
        assertEquals(1f, over.minuteRatio, 1e-6f)
        assertEquals(1f, over.pageRatio, 1e-6f)
        val negative = host().record(DayProgress(0, -5, -2))
        assertEquals(0f, negative.minuteRatio, 1e-6f)
        assertEquals(0f, negative.pageRatio, 1e-6f)
        assertFalse(negative.met)
    }

    // weeklyMet：达标记 1，缺日（不在列表）计 0；空表为 0。
    @Test
    fun `weekly met counts met days and missing days zero`() {
        val h = host()
        val days = listOf(
            DayProgress(0, 30, 5),
            DayProgress(1, 10, 5),
        )
        assertEquals(1, h.weeklyMet(days))
        assertEquals(0, h.weeklyMet(emptyList()))
    }

    // streak：连续三日达标，从今天往前计 3。
    @Test
    fun `streak counts consecutive met days`() {
        val h = host()
        h.record(DayProgress(0, 30, 5))
        h.record(DayProgress(1, 30, 5))
        h.record(DayProgress(2, 30, 5))
        assertEquals(3, h.streak(2))
    }

    // streak：中间断档即停，不回溯越过未达标日。
    @Test
    fun `streak stops at break`() {
        val h = host()
        h.record(DayProgress(0, 30, 5))
        h.record(DayProgress(1, 10, 5))
        h.record(DayProgress(2, 30, 5))
        assertEquals(1, h.streak(2))
    }

    // streak：宿主内无任何记录，连击为 0。
    @Test
    fun `streak zero without records`() {
        assertEquals(0, host().streak(3))
    }

    // setGoal：内部再钳一次；换阈后按新目标判定。
    @Test
    fun `set goal clamps again and new threshold applies`() {
        val h = host()
        h.setGoal(ReadingGoal(0, 0, 0))
        val below = h.record(DayProgress(0, 4, 0))
        assertFalse(below.met)
        val met = h.record(DayProgress(0, 1, 1))
        assertTrue(met.met)
    }

    // Stats：三项计数自增；低连击观测不回写最佳值。
    @Test
    fun `stats bump met missed and observe streak`() {
        val stats = ReadingGoalStats()
        stats.bumpMet()
        stats.bumpMet()
        stats.bumpMissed()
        stats.observeStreak(4)
        stats.observeStreak(2)
        val snap = stats.snapshot()
        assertEquals(2, snap.daysMet)
        assertEquals(1, snap.daysMissed)
        assertEquals(4, snap.bestStreak)
    }

    // Stats：merge 计数相加、连击取大；不改写原两组。
    @Test
    fun `stats merge sums counts and takes max streak`() {
        val a = ReadingGoalStats().apply { bumpMet(); bumpMissed(); observeStreak(3) }
        val b = ReadingGoalStats().apply { bumpMet(); bumpMet(); bumpMissed(); observeStreak(5) }
        val merged = a.merge(b)
        assertEquals(3, merged.snapshot().daysMet)
        assertEquals(2, merged.snapshot().daysMissed)
        assertEquals(5, merged.snapshot().bestStreak)
        assertEquals(1, a.snapshot().daysMet)
        assertEquals(3, b.snapshot().bestStreak)
    }

    // Stats：空基线快照三项全零。
    @Test
    fun `stats empty snapshot all zero`() {
        val snap = ReadingGoalStats.Empty.snapshot()
        assertEquals(0, snap.daysMet)
        assertEquals(0, snap.daysMissed)
        assertEquals(0, snap.bestStreak)
    }

    // 对账：未记录日序查询返回 null。
    @Test
    fun `today returns null for unrecorded day`() {
        assertNull(host().today(7))
    }
}
