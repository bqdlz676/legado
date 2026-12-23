package io.legado.app.core.habit

import io.legado.app.core.habit.ReadingStreakTracker.CheckInRecord
import io.legado.app.core.habit.ReadingStreakTracker.StreakOutcome.Empty
import io.legado.app.core.habit.ReadingStreakTracker.StreakOutcome.Invalid
import io.legado.app.core.habit.ReadingStreakTracker.StreakOutcome.Valid
import io.legado.app.core.habit.ReadingStreakTracker.StreakStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadingStreakTracker] 阅读打卡连续 / 补签 / 断签纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：日界按本地偏移切分、同日合并求和、≥ 阈值达标、今日未完成不打断历史串、
 * 补签只补窗口内最近缺口、未来脏数据剔除留痕、偏移 / 额度 / 阈值越界整批拒绝，以及跨年、闰日、
 * 夏令时偏移变化、十万条记录确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ReadingStreakTrackerTest {

    /** 一日毫秒数（夹具日界除数，与生产默认一致）。 */
    private val dayMs: Double = ReadingStreakTracker.DEFAULT_DAY_MS

    /** 夹具当前偏移：+8 小时（分钟）。 */
    private val offsetMinutes: Int = 480

    /** 夹具基准时刻：2025-01-02 12:00（+08），纯算术日界，不调系统日历。 */
    private val nowMs: Double = 1735790400000.0

    /** 夹具达标阈值：300 秒。 */
    private val threshold: Int = 300

    /** 快捷构造相对今日第 [dayOffset] 天的打卡记录；[dayOffset]=0 为今日。 */
    private fun rec(dayOffset: Int, seconds: Int, offset: Int? = null): CheckInRecord =
        CheckInRecord(nowMs - dayOffset * dayMs, seconds, offset)

    /** 从有效态取出结果；红点：出口落到 Empty / Invalid 时这里先红。 */
    private fun validOf(outcome: ReadingStreakTracker.StreakOutcome): StreakStats {
        assertTrue(outcome is Valid)
        return (outcome as Valid).stats
    }

    @Test
    fun `空记录出 Empty 态不猜默认连续天数`() {
        // 红点：空表走了零值统计分支，连续天数 / 最长会出 0 而非 Empty。
        val outcome = ReadingStreakTracker.evaluate(emptyList(), nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold)
        assertTrue(outcome is Empty)
    }

    @Test
    fun `仅今日达标 当前与最长连续均为 1 无断签`() {
        // 红点：首日达标被算成 0 连续，或断签清单误列昨日。
        val stats = validOf(
            ReadingStreakTracker.evaluate(listOf(rec(0, 300)), nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold),
        )
        assertEquals(1, stats.currentStreak)
        assertEquals(1, stats.longestStreak)
        assertTrue(stats.todayQualified)
        assertEquals(emptyList<Int>(), stats.breakDays)
        assertEquals(emptyList<Int>(), stats.eligibleMakeUpGaps)
        assertEquals(0, stats.makeUpApplied)
        assertEquals(1, stats.streakAfterMakeUp)
        assertEquals(3, stats.remainingMakeUpQuota)
    }

    @Test
    fun `昨日达标今日未完成 当前连续从昨日起算今日标未达标`() {
        // 红点：今日未达标被立即打断历史串，当前连续落成 0；或今日被误判已达标。
        val stats = validOf(
            ReadingStreakTracker.evaluate(listOf(rec(1, 300)), nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold),
        )
        assertEquals(1, stats.currentStreak)
        assertEquals(1, stats.longestStreak)
        assertEquals(false, stats.todayQualified)
        assertEquals(emptyList<Int>(), stats.breakDays)
    }

    @Test
    fun `昨日断签今日达标 当前连续重置为 1 断签清单含昨日`() {
        // 红点：断签后连续串没有重置，或断签日清单漏掉昨日。
        val stats = validOf(
            ReadingStreakTracker.evaluate(
                listOf(rec(2, 300), rec(0, 300)),
                nowMs, offsetMinutes, makeUpQuota = 1, dailyThresholdSeconds = threshold,
            ),
        )
        assertEquals(1, stats.currentStreak)
        assertEquals(1, stats.longestStreak)
        assertEquals(listOf(stats.todayIndex - 1), stats.breakDays)
        assertEquals(listOf(stats.todayIndex - 1), stats.eligibleMakeUpGaps)
    }

    @Test
    fun `连续三天达标 当前与最长连续均为 3`() {
        // 红点：相邻日序号差 1 未计入同一段，连续天数断成多个 1。
        val stats = validOf(
            ReadingStreakTracker.evaluate(
                listOf(rec(0, 300), rec(1, 300), rec(2, 300)),
                nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
            ),
        )
        assertEquals(3, stats.currentStreak)
        assertEquals(3, stats.longestStreak)
        assertEquals(emptyList<Int>(), stats.breakDays)
    }

    @Test
    fun `连续跨年 十二月三十一日与一月一日相连不断`() {
        // 红点：按自然月 / 年切串，年界处把相邻两日误判为断签。
        val eve = CheckInRecord(1735617600000.0, 300) // 2024-12-31 12:00 +08
        val first = CheckInRecord(1735704000000.0, 300) // 2025-01-01 12:00 +08
        val stats = validOf(
            ReadingStreakTracker.evaluate(listOf(eve, first), nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold),
        )
        assertEquals(false, stats.todayQualified)
        assertEquals(2, stats.currentStreak)
        assertEquals(2, stats.longestStreak)
        assertEquals(listOf(20088, 20089), stats.qualifiedDays)
        assertEquals(emptyList<Int>(), stats.breakDays)
    }

    @Test
    fun `闰日二月二十九日达标计入连续串`() {
        // 红点：闰日被日历口径漏掉，或与前一日之间多出一个伪缺口。
        val leapNow = 1709265600000.0 // 2024-03-01 12:00 +08
        val feb28 = CheckInRecord(1709092800000.0, 300)
        val feb29 = CheckInRecord(1709179200000.0, 300)
        val stats = validOf(
            ReadingStreakTracker.evaluate(listOf(feb28, feb29), leapNow, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold),
        )
        assertEquals(2, stats.currentStreak)
        assertEquals(2, stats.longestStreak)
        assertEquals(listOf(19781, 19782), stats.qualifiedDays)
        assertEquals(emptyList<Int>(), stats.breakDays)
    }

    @Test
    fun `同一天多条记录合并求和过阈值判达标`() {
        // 红点：同日记录逐条独立判定，单条不足阈值即整天漏掉。
        val stats = validOf(
            ReadingStreakTracker.evaluate(
                listOf(rec(0, 180), rec(0, 180)),
                nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
            ),
        )
        assertTrue(stats.todayQualified)
        assertEquals(1, stats.currentStreak)
        assertEquals(listOf(stats.todayIndex), stats.qualifiedDays)
    }

    @Test
    fun `同一天多条合并后仍低于阈值判未达标`() {
        // 红点：合并口径未生效，把第一条达标或整天误判有阅读。
        val stats = validOf(
            ReadingStreakTracker.evaluate(
                listOf(rec(0, 100), rec(0, 100)),
                nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
            ),
        )
        assertEquals(false, stats.todayQualified)
        assertEquals(0, stats.currentStreak)
        assertEquals(0, stats.longestStreak)
        assertEquals(emptyList<Int>(), stats.qualifiedDays)
    }

    @Test
    fun `补签额度用尽 推演连续天数与当前一致`() {
        // 红点：额度 0 仍占用缺口推演，或剩余额度落成负数。
        val stats = validOf(
            ReadingStreakTracker.evaluate(
                listOf(rec(2, 300), rec(0, 300)),
                nowMs, offsetMinutes, makeUpQuota = 0, dailyThresholdSeconds = threshold,
            ),
        )
        assertEquals(1, stats.currentStreak)
        assertEquals(1, stats.streakAfterMakeUp)
        assertEquals(0, stats.makeUpApplied)
        assertEquals(0, stats.remainingMakeUpQuota)
        assertEquals(listOf(stats.todayIndex - 1), stats.eligibleMakeUpGaps)
    }

    @Test
    fun `补签补上最近缺口后 当前连续天数推演提升`() {
        // 红点：补签日未计入连续串，推演连续天数停在补签前；或补签顺序不是从最近向前。
        val stats = validOf(
            ReadingStreakTracker.evaluate(
                listOf(rec(2, 300), rec(0, 300)),
                nowMs, offsetMinutes, makeUpQuota = 1, dailyThresholdSeconds = threshold,
            ),
        )
        assertEquals(1, stats.currentStreak)
        assertEquals(1, stats.makeUpApplied)
        assertEquals(0, stats.remainingMakeUpQuota)
        assertEquals(3, stats.streakAfterMakeUp)
    }

    @Test
    fun `窗口外旧缺口不可补 不进可补签清单`() {
        // 红点：补签回溯超出最近窗口，把一周前的旧缺口也算成可补。
        val stats = validOf(
            ReadingStreakTracker.evaluate(
                listOf(rec(10, 300), rec(8, 300), rec(0, 300)),
                nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
            ),
        )
        val T = stats.todayIndex
        assertEquals(1, stats.currentStreak)
        // 断签清单含窗口内外全部旧缺口；窗口外 T-9（9 天前）不进可补签清单。
        assertEquals(listOf(T - 9, T - 7, T - 6, T - 5, T - 4, T - 3, T - 2, T - 1), stats.breakDays)
        assertEquals(listOf(T - 7, T - 6, T - 5, T - 4, T - 3, T - 2, T - 1), stats.eligibleMakeUpGaps)
        assertEquals(3, stats.makeUpApplied)
        assertEquals(0, stats.remainingMakeUpQuota)
    }

    @Test
    fun `未来时刻记录剔除留痕 不进历史裁决`() {
        // 红点：未来脏数据被计入今日达标，或整条记录静默丢弃不留痕。
        val outcome = ReadingStreakTracker.evaluate(
            listOf(rec(0, 300), CheckInRecord(nowMs + dayMs, 300)),
            nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
        )
        assertTrue(outcome is Valid)
        val valid = outcome as Valid
        assertEquals(1, valid.dropped.size)
        assertTrue(valid.stats.todayQualified)
        assertEquals(1, valid.stats.currentStreak)
    }

    @Test
    fun `当前时区偏移越界整批拒绝`() {
        // 红点：偏移越界被静默默认成 0 或 UTC，日界切错。
        val tooFarEast = ReadingStreakTracker.evaluate(
            listOf(rec(0, 300)), nowMs, offsetMinutes = 15 * 60, makeUpQuota = 3, dailyThresholdSeconds = threshold,
        )
        val tooFarWest = ReadingStreakTracker.evaluate(
            listOf(rec(0, 300)), nowMs, offsetMinutes = -13 * 60, makeUpQuota = 3, dailyThresholdSeconds = threshold,
        )
        assertTrue(tooFarEast is Invalid)
        assertTrue(tooFarWest is Invalid)
    }

    @Test
    fun `记录自带偏移越界整批拒绝`() {
        // 红点：记录偏移未校验，越界值参与日界除法。
        val outcome = ReadingStreakTracker.evaluate(
            listOf(CheckInRecord(nowMs, 300, offsetMinutes = 900)),
            nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
        )
        assertTrue(outcome is Invalid)
    }

    @Test
    fun `负阅读秒数整批拒绝`() {
        // 红点：负秒数被当 0 计入，掩盖上报错误。
        val outcome = ReadingStreakTracker.evaluate(
            listOf(rec(0, -1)), nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
        )
        assertTrue(outcome is Invalid)
    }

    @Test
    fun `补签额度为负整批拒绝`() {
        // 红点：负额度被兜底成 0，掩盖配置错误。
        val outcome = ReadingStreakTracker.evaluate(
            listOf(rec(0, 300)), nowMs, offsetMinutes, makeUpQuota = -1, dailyThresholdSeconds = threshold,
        )
        assertTrue(outcome is Invalid)
    }

    @Test
    fun `达标阈值非正整批拒绝`() {
        // 红点：阈值 ≤ 0 被兜底成默认值，达标口径失真。
        val outcome = ReadingStreakTracker.evaluate(
            listOf(rec(0, 300)), nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = 0,
        )
        assertTrue(outcome is Invalid)
    }

    @Test
    fun `历史记录自带偏移优先 按当时本地日归日`() {
        // 红点：历史记录被当前偏移重排，深夜 / 跨时区打卡被搬到相邻日。
        // 2025-01-01 00:30（+08）：按当前 +08 归 20089；记录自带 UTC 偏移归 20088。
        val record = CheckInRecord(1735662600000.0, 300, offsetMinutes = 0)
        val stats = validOf(
            ReadingStreakTracker.evaluate(listOf(record), nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold),
        )
        assertEquals(listOf(20088), stats.qualifiedDays)
    }

    @Test
    fun `十万条记录分组裁决 同输入两次结果一致`() {
        // 红点：分组依赖哈希序 / 就地改动入参，两次调用结果漂移；或大数据量下连续串算错。
        val records = buildList {
            for (day in 0 until 1000) {
                repeat(100) { add(rec(day, 3)) }
            }
        }
        val first = ReadingStreakTracker.evaluate(records, nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold)
        val second = ReadingStreakTracker.evaluate(records, nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold)
        assertTrue(first is Valid)
        assertTrue(second is Valid)
        assertEquals((first as Valid).stats, (second as Valid).stats)
        assertEquals(1000, (first as Valid).stats.currentStreak)
        assertEquals(1000, (first as Valid).stats.longestStreak)
    }

    @Test
    fun `断签清单按升序排列且不含今日`() {
        // 红点：断签日未排序，或把尚未结束的今日计入断签。
        val stats = validOf(
            ReadingStreakTracker.evaluate(
                listOf(rec(3, 300), rec(1, 300)),
                nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
            ),
        )
        assertEquals(listOf(stats.todayIndex - 2), stats.breakDays)
        assertTrue(!stats.breakDays.contains(stats.todayIndex))
        assertEquals(false, stats.todayQualified)
    }

    @Test
    fun `全部记录为未来脏数据 出零值结果并逐条留痕`() {
        // 红点：全未来记录被静默丢成 Empty，或零值统计未带剔除留痕。
        val outcome = ReadingStreakTracker.evaluate(
            listOf(CheckInRecord(nowMs + dayMs, 300), CheckInRecord(nowMs + 2 * dayMs, 300)),
            nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
        )
        assertTrue(outcome is Valid)
        val valid = outcome as Valid
        assertEquals(2, valid.dropped.size)
        assertEquals(0, valid.stats.currentStreak)
        assertEquals(0, valid.stats.longestStreak)
        assertEquals(emptyList<Int>(), valid.stats.qualifiedDays)
    }

    @Test
    fun `时间戳非有限整批拒绝`() {
        // 红点：NaN / Infinity 参与日界除法产生伪日序号。
        val outcome = ReadingStreakTracker.evaluate(
            listOf(CheckInRecord(Double.NaN, 300)), nowMs, offsetMinutes, makeUpQuota = 3, dailyThresholdSeconds = threshold,
        )
        assertTrue(outcome is Invalid)
    }
}
