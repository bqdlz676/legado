package io.legado.app.core.schedule

import io.legado.app.core.port.ClockPort
import io.legado.app.core.schedule.ScheduleContract.CompletionRecord
import io.legado.app.core.schedule.ScheduleContract.ScheduleRule.Interval
import io.legado.app.core.schedule.ScheduleContract.ScheduleRule
import io.legado.app.core.schedule.ScheduleContract.ScheduleState
import io.legado.app.core.schedule.ScheduleContract.ScheduleUnit
import io.legado.app.core.schedule.ScheduleContract.TodayStatus
import io.legado.app.core.schedule.ScheduleContract.Weekday
import io.legado.app.core.schedule.ScheduleContract.ScheduleRule.Weekly
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D20 今日 / 逾期解析单测（纯 JVM，固定时钟 + 固定时区，不读系统时钟）。
 *
 * 逐条回源 `ScheduleEngine.kt` / `ScheduleContract.kt` KDoc 边界口径：空表、早于起始日、
 * 规则非法、区间倒置、记录缺失、时间倒挂、未知单元、早于起始日记录、跨月 / 跨年 / 闰年、
 * 已结束单元、时区换算。断言只看公开结果槽位，不锁私有遍历实现。
 */
class ScheduleEngineTest {

    private val shanghai: ZoneId = ZoneId.of("Asia/Shanghai")
    private val today: LocalDate = LocalDate.of(2026, 11, 30) // ISO 周一

    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private fun clockAt(date: LocalDate, hour: Int = 9): ClockPort = FixedClock(
        LocalDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, 0)
            .atZone(shanghai).toInstant().toEpochMilli(),
    )

    private fun unit(
        id: String,
        rule: ScheduleRule = ScheduleRule.Daily,
        start: LocalDate = today.minusDays(7),
        end: LocalDate? = null,
    ) = ScheduleUnit(id = id, title = "计划$id", startDate = start, endDate = end, rule = rule)

    private fun record(unitId: String, date: LocalDate, at: Long = 1_000L) =
        CompletionRecord(unitId = unitId, date = date, completedAt = at)

    private fun resolve(
        state: ScheduleState,
        clock: ClockPort = clockAt(today),
        zone: ZoneId = shanghai,
    ) = ScheduleEngine.resolveToday(clock, zone, state)

    @Test
    fun `empty schedule yields empty slots but keeps today date`() {
        // 回源 KDoc：空表不抛、不留白；今日日期恒返回，供视觉侧挂「今日」头。
        val outcome = resolve(ScheduleState.empty())
        assertEquals(today, outcome.todayDate)
        assertTrue(outcome.today.isEmpty())
        assertTrue(outcome.overdue.isEmpty())
        assertTrue(outcome.skipped.isEmpty())
        assertTrue(outcome.ignoredRecords.isEmpty())
    }

    @Test
    fun `current time before start date produces no task and no overdue`() {
        // 回源 KDoc：早于起始日不排任务、也不计逾期（未来计划不记欠账）。
        val outcome = resolve(ScheduleState(units = listOf(unit("a", start = today.plusDays(3))), records = emptyList()))
        assertTrue(outcome.today.isEmpty())
        assertTrue(outcome.overdue.isEmpty())
    }

    @Test
    fun `daily task is pending without record and done with today record`() {
        val pending = resolve(ScheduleState(units = listOf(unit("a")), records = emptyList()))
        assertEquals(1, pending.today.size)
        assertEquals(TodayStatus.PENDING, pending.today.first().status)

        val done = resolve(ScheduleState(
            units = listOf(unit("a")),
            records = listOf(record("a", today, 2_000L)),
        ))
        assertEquals(TodayStatus.DONE, done.today.first().status)
    }

    @Test
    fun `weekly non matching weekday is absent from today list`() {
        // 今日周一；只列周二，今日不命中；起始日前的同日轴上也无匹配日，不产生逾期。
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a", Weekly(setOf(Weekday.TUESDAY)), start = today.minusDays(3))),
            records = emptyList(),
        ))
        assertTrue(outcome.today.isEmpty())
        assertTrue(outcome.overdue.isEmpty())
    }

    @Test
    fun `interval matching today appears in today list`() {
        // 起始日恰为 7 天前，Interval(7) 今日命中（首日余数 0 口径推进到第 7 天）。
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a", Interval(7), start = today.minusDays(7))),
            records = emptyList(),
        ))
        assertEquals(1, outcome.today.size)
    }

    @Test
    fun `overdue collects all missed days before today`() {
        // Daily，起始日 3 天前、无记录；逾期 = 起始日 / 前 2 天 / 昨天共 3 天，最早漏配日为起始日。
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a", start = today.minusDays(3))),
            records = emptyList(),
        ))
        assertEquals(1, outcome.overdue.size)
        assertEquals(today.minusDays(3), outcome.overdue.first().oldestMissedDate)
        assertEquals(3, outcome.overdue.first().missedCount)
    }

    @Test
    fun `partially completed day reduces missed count and keeps earliest missed`() {
        // 覆盖起始日后一天；漏配 = 起始日、昨天，共 2 天，最早仍是起始日。
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a", start = today.minusDays(3))),
            records = listOf(record("a", today.minusDays(2))),
        ))
        assertEquals(2, outcome.overdue.first().missedCount)
        assertEquals(today.minusDays(3), outcome.overdue.first().oldestMissedDate)
    }

    @Test
    fun `invalid rule unit is skipped without today or overdue entry`() {
        val outcome = resolve(ScheduleState(
            units = listOf(
                unit("bad-interval", Interval(0)),
                unit("bad-weekly", Weekly(emptySet())),
            ),
            records = emptyList(),
        ))
        assertTrue(outcome.today.isEmpty())
        assertTrue(outcome.overdue.isEmpty())
        assertEquals(2, outcome.skipped.size)
        assertTrue(outcome.skipped.all { it.reason == ScheduleContract.SkipReason.INVALID_RULE })
    }

    @Test
    fun `inverted range unit is skipped`() {
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a", start = today, end = today.minusDays(2))),
            records = emptyList(),
        ))
        assertEquals(1, outcome.skipped.size)
        assertEquals(ScheduleContract.SkipReason.INVALID_RANGE, outcome.skipped.first().reason)
    }

    @Test
    fun `record for unknown unit is ignored`() {
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a")),
            records = listOf(record("ghost", today)),
        ))
        assertEquals(1, outcome.ignoredRecords.size)
        assertEquals(ScheduleContract.IgnoreReason.UNKNOWN_UNIT, outcome.ignoredRecords.first().reason)
    }

    @Test
    fun `reversed time record is ignored and not counted as done`() {
        // 完成时刻晚于解析当下：倒挂记录忽略，今日仍按待办计。
        val futureAt = clockAt(today).nowMillis() + 3_600_000L
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a")),
            records = listOf(record("a", today, futureAt)),
        ))
        assertEquals(ScheduleContract.IgnoreReason.REVERSED_TIME, outcome.ignoredRecords.first().reason)
        assertEquals(TodayStatus.PENDING, outcome.today.first().status)
    }

    @Test
    fun `record before start date is ignored`() {
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a", start = today.minusDays(2))),
            records = listOf(record("a", today.minusDays(5))),
        ))
        assertEquals(ScheduleContract.IgnoreReason.BEFORE_START, outcome.ignoredRecords.first().reason)
    }

    @Test
    fun `ended unit still reports missed days up to end date`() {
        // 终止日为 2 天前：逾期扫到终止日为止（起始 / 前 4 / 前 3 / 前 2 共 4 天），结束日后不新增。
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a", start = today.minusDays(5), end = today.minusDays(2))),
            records = emptyList(),
        ))
        assertEquals(4, outcome.overdue.first().missedCount)
        assertEquals(today.minusDays(5), outcome.overdue.first().oldestMissedDate)
    }

    @Test
    fun `daily task started on leap day matches on that leap day`() {
        val leapDay = LocalDate.of(2024, 2, 29)
        val outcome = resolve(
            ScheduleState(units = listOf(unit("a", start = leapDay)), records = emptyList()),
            clockAt(leapDay),
        )
        assertEquals(1, outcome.today.size)
        assertEquals(leapDay, outcome.today.first().date)
    }

    @Test
    fun `interval from leap day advances to next calendar day`() {
        // 2024-02-29 次日为 2024-03-01（闰年 2 月最后一天口径交 java.time 日期轴）。
        val leapDay = LocalDate.of(2024, 2, 29)
        val outcome = resolve(
            ScheduleState(
                units = listOf(unit("a", Interval(1), start = leapDay)),
                records = emptyList(),
            ),
            clockAt(LocalDate.of(2024, 3, 1)),
        )
        assertEquals(1, outcome.today.size)
    }

    @Test
    fun `interval one started on leap day matches on that leap day`() {
        // 回源 KDoc：ScheduleContract.kt:217 首日余数 0 命中；ScheduleEngine.kt:93-101
        // 今日在区间内且规则命中即进 todayList。Interval(1) 锚定 2024-02-29 当日，今天该读它。
        val leapDay = LocalDate.of(2024, 2, 29)
        val outcome = resolve(
            ScheduleState(units = listOf(unit("a", Interval(1), start = leapDay)), records = emptyList()),
            clockAt(leapDay),
        )
        assertEquals(1, outcome.today.size)
        assertEquals(leapDay, outcome.today.first().date)
    }

    @Test
    fun `leap day anchored interval resolves across non leap year by elapsed day axis`() {
        // 回源 KDoc：ScheduleContract.kt:217「自起始日起经过天数能被间隔整除」；:223 elapsed =
        // ChronoUnit.DAYS.between(start, date)；ScheduleEngine.kt:93-94 区间与规则两轴同时满足才命中。
        // 跨闰年手工核算（python datetime 实测，报告 §三 贴数）：
        //   2024-02-29 → 2025-02-28 = 365 天；2024-02-29 → 2025-03-01 = 366 天。
        // Interval(1)：365 % 1 == 0、366 % 1 == 0，两天都命中（每日轴无漏配日）。
        // Interval(365)：365 % 365 == 0 → 2025-02-28 命中；366 % 365 == 1 → 2025-03-01 不命中，
        //   钉住判定走经过天数整除，不是「月日相同」的日历回退。
        // 〔KDoc 未定义，此断言锁现实现，待产品口径〕KDoc 未定义锚定 2/29 的计划在平年 2 月
        // 如何回退（落 2/28 还是 3/1）；现实现沿 LocalDate 自然日轴推进，不构造伪 2/29 槽位。
        // 本用例锁的是现实现行为，不是契约承诺；口径待产品裁定（报告「新发现问题」挂号）。
        val leapDay = LocalDate.of(2024, 2, 29)
        val dailyUnit = unit("daily", Interval(1), start = leapDay)
        val yearlyUnit = unit("yearly", Interval(365), start = leapDay)
        val state = ScheduleState(units = listOf(dailyUnit, yearlyUnit), records = emptyList())

        val feb28 = resolve(state, clockAt(LocalDate.of(2025, 2, 28)))
        assertEquals(2, feb28.today.size) // Interval(1) 与 Interval(365) 同日都命中

        val mar01 = resolve(state, clockAt(LocalDate.of(2025, 3, 1)))
        assertEquals(1, mar01.today.size) // Interval(1) 命中；Interval(365) 经过 366 天不整除
        assertEquals("daily", mar01.today.first().unitId)
    }

    @Test
    fun `interval seven crosses month boundary within same year`() {
        // 回源 KDoc：ScheduleContract.kt:217 整除口径；:209-210 闭区间含首尾；
        // ScheduleEngine.kt:118/:127 逾期上界取终止日与昨天的较早者；:133 命中且未完成才计漏配。
        // 单元 2026-01-30 → 2026-03-02，Interval(7)；同年跨月、不跨年。
        // 手工核算（python datetime 实测）：起始 1/30，匹配日 1/30(0)、2/6(7)、2/13(14)、2/20(21)、2/27(28)。
        val start = LocalDate.of(2026, 1, 30)
        val end = LocalDate.of(2026, 3, 2)
        val u = unit("a", Interval(7), start = start, end = end)
        val state = ScheduleState(units = listOf(u), records = emptyList())

        // 2026-02-13：elapsed 14，14 % 7 == 0，今日命中；漏配 1/30、2/6 共 2 天，最早 1/30。
        val mid = resolve(state, clockAt(LocalDate.of(2026, 2, 13)))
        assertEquals(1, mid.today.size)
        assertEquals(2, mid.overdue.first().missedCount)
        assertEquals(start, mid.overdue.first().oldestMissedDate)

        // 2026-02-27：elapsed 28，28 % 7 == 0，今日命中；漏配 1/30、2/6、2/13、2/20 共 4 天。
        val late = resolve(state, clockAt(LocalDate.of(2026, 2, 27)))
        assertEquals(1, late.today.size)
        assertEquals(4, late.overdue.first().missedCount)
        assertEquals(start, late.overdue.first().oldestMissedDate)

        // 辅助反例 2026-02-14：elapsed 15，15 % 7 == 1，今日不命中；漏配 1/30、2/6、2/13 共 3 天。
        val off = resolve(state, clockAt(LocalDate.of(2026, 2, 14)))
        assertTrue(off.today.isEmpty())
        assertEquals(3, off.overdue.first().missedCount)
    }

    @Test
    fun `cross year daily task matches after year rollover`() {
        // 起始 2025-12-30，解析于 2026-01-02；逾期 12/30、12/31、1/1 共 3 天，今日仍待办。
        val outcome = resolve(ScheduleState(
            units = listOf(unit("a", start = LocalDate.of(2025, 12, 30))),
            records = emptyList(),
        ), clockAt(LocalDate.of(2026, 1, 2)))
        assertEquals(1, outcome.today.size)
        assertEquals(3, outcome.overdue.first().missedCount)
        assertEquals(LocalDate.of(2025, 12, 30), outcome.overdue.first().oldestMissedDate)
    }

    @Test
    fun `today date follows injected zone instead of utc date`() {
        // 同一时刻：上海已进 2026-01-01 凌晨，UTC 仍是 2025-12-31；日期由注入时区换算，core 不读系统默认时区。
        val instant = LocalDateTime.of(2026, 1, 1, 0, 30)
            .atZone(ZoneId.of("Asia/Shanghai")).toInstant()
        val shanghaiOutcome = ScheduleEngine.resolveToday(FixedClock(instant.toEpochMilli()), shanghai, ScheduleState.empty())
        val utcOutcome = ScheduleEngine.resolveToday(FixedClock(instant.toEpochMilli()), ZoneId.of("UTC"), ScheduleState.empty())
        assertEquals(LocalDate.of(2026, 1, 1), shanghaiOutcome.todayDate)
        assertEquals(LocalDate.of(2025, 12, 31), utcOutcome.todayDate)
    }
}
