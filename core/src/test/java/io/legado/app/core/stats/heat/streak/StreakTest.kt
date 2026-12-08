package io.legado.app.core.stats.heat.streak

import io.legado.app.core.stats.heat.day.DayKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * streak 子包单测：零读数断链、同日取最大、最长 / 当前连续、昨日仍在续、断链归零、
 * 里程碑只报最高档、空集除零兜底、汇总均值与峰值并列取早。纯 JVM；只写不跑，编译待 CI。
 */
class StreakTest {

    private fun day(y: Int, m: Int, d: Int) = DayKey(y, m, d)

    private fun amount(y: Int, m: Int, d: Int, seconds: Long) =
        DayAmount(day(y, m, d), seconds)

    // —— 连续段断开 ——

    @Test
    fun `零读数断链不计入连续段`() {
        val readings = listOf(
            amount(2026, 12, 1, 100L),
            amount(2026, 12, 2, 0L),
            amount(2026, 12, 3, 100L),
        )
        val streak = StreakScan.scan(readings, day(2026, 12, 3))
        assertEquals(1, streak.current)
        assertEquals(1, streak.longest)
        assertEquals(day(2026, 12, 3), streak.until)
    }

    @Test
    fun `同日重复读数取最大后续链`() {
        val readings = listOf(
            amount(2026, 12, 1, 120L),
            amount(2026, 12, 1, 400L),
            amount(2026, 12, 2, 200L),
        )
        val streak = StreakScan.scan(readings, day(2026, 12, 2))
        assertEquals(2, streak.current)
        assertEquals(2, streak.longest)
    }

    @Test
    fun `最长连续段与当前连续分别统计`() {
        val readings = listOf(
            amount(2026, 12, 1, 100L),
            amount(2026, 12, 2, 100L),
            amount(2026, 12, 3, 100L),
            amount(2026, 12, 5, 100L),
            amount(2026, 12, 6, 100L),
        )
        val streak = StreakScan.scan(readings, day(2026, 12, 6))
        assertEquals(3, streak.longest)
        assertEquals(2, streak.current)
        assertEquals(day(2026, 12, 6), streak.until)
    }

    @Test
    fun `锚点当天无读但昨日有读当前连续仍在续`() {
        val readings = listOf(
            amount(2026, 12, 2, 100L),
            amount(2026, 12, 3, 100L),
        )
        val streak = StreakScan.scan(readings, day(2026, 12, 4))
        assertEquals(2, streak.current)
        assertEquals(2, streak.longest)
    }

    @Test
    fun `断开两天当前连续归零`() {
        val readings = listOf(amount(2026, 12, 1, 100L))
        val streak = StreakScan.scan(readings, day(2026, 12, 4))
        assertEquals(0, streak.current)
        assertEquals(1, streak.longest)
    }

    @Test
    fun `空集回执三值归零且截至日为 null`() {
        val streak = StreakScan.scan(emptyList(), day(2026, 12, 7))
        assertEquals(0, streak.current)
        assertEquals(0, streak.longest)
        assertNull(streak.until)
    }

    // —— 里程碑：跨档只报最高档 ——

    @Test
    fun `里程碑阈值边界与最高档裁决`() {
        assertNull(Milestone.hit(2))
        assertEquals(Milestone.D3, Milestone.hit(3))
        assertEquals(Milestone.D7, Milestone.hit(7))
        assertEquals(Milestone.D30, Milestone.hit(30))
        assertEquals(Milestone.D100, Milestone.hit(100))
    }

    @Test
    fun `跨档一次只报最高档`() {
        assertEquals(Milestone.D30, Milestone.hit(50))
        assertEquals(Milestone.D100, Milestone.hit(101))
        assertEquals(Milestone.D7, Milestone.hit(9))
    }

    // —— 汇总：总量 / 有读日 / 日均 / 峰值 ——

    @Test
    fun `汇总总量有读日数与日均`() {
        val readings = listOf(
            amount(2026, 12, 1, 600L),
            amount(2026, 12, 2, 300L),
            amount(2026, 12, 3, 0L),
        )
        val stats = HeatStatsAggregator.summarize(readings)
        assertEquals(900L, stats.totalSeconds)
        assertEquals(2, stats.activeDays)
        assertEquals(450.0, stats.dailyAverage, 1e-9)
    }

    @Test
    fun `峰值日并列取较早日期`() {
        val readings = listOf(
            amount(2026, 12, 2, 300L),
            amount(2026, 12, 3, 300L),
        )
        val stats = HeatStatsAggregator.summarize(readings)
        assertEquals(day(2026, 12, 2), stats.peakDay)
        assertEquals(300L, stats.peakSeconds)
    }

    @Test
    fun `空集汇总除零兜底不崩`() {
        val stats = HeatStatsAggregator.summarize(emptyList())
        assertEquals(0L, stats.totalSeconds)
        assertEquals(0, stats.activeDays)
        assertEquals(0.0, stats.dailyAverage, 1e-9)
        assertNull(stats.peakDay)
        assertEquals(0L, stats.peakSeconds)
    }

    @Test
    fun `全零读数有读日为零日均兜底`() {
        val readings = listOf(
            amount(2026, 12, 1, 0L),
            amount(2026, 12, 2, -30L),
        )
        val stats = HeatStatsAggregator.summarize(readings)
        assertEquals(0, stats.activeDays)
        assertEquals(0.0, stats.dailyAverage, 1e-9)
        assertNull(stats.peakDay)
    }
}
