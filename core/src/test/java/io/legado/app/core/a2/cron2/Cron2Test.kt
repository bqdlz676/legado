package io.legado.app.core.a2.cron2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cron2 三件（CronKernel2 / CronField2 / Cron2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：五段解析、字段范围校验、严格晚于参照时刻的下一触发；
 * dom/dow 双受限按 OR；步长 ≤0 钳制；段数 / 越界 / 坏 token 判非法。
 * 本层只算不调度：测试不启线程、不读系统时钟，参照时刻全部显式带入（UTC 纪元秒）。
 */
class Cron2Test {

    private val epoch202601010000 = 1767225600L // 2026-01-01 00:00:00Z（周四）

    /** 正例：每分钟触发，10:00:00 之后下一触发为 10:01:00。 */
    @Test
    fun everyMinuteNextMinute() {
        val expr = CronKernel2.parse("* * * * *")
        val fire = CronKernel2.next(expr, 1767261600L) // 2026-01-01 10:00:00Z
        assertTrue(fire.matched)
        assertEquals(1767261660L, fire.epochSecond) // 2026-01-01 10:01:00Z
        assertEquals(CronMark2.PLAIN, fire.mark)
    }

    /** 正例：指定分 / 时，当天 07:00 之后命中 08:30。 */
    @Test
    fun fixedMinuteHourSameDay() {
        val expr = CronKernel2.parse("30 8 * * *")
        val fire = CronKernel2.next(expr, 1767250800L) // 2026-01-01 07:00:00Z
        assertTrue(fire.matched)
        assertEquals(1767256200L, fire.epochSecond) // 2026-01-01 08:30:00Z
    }

    /** 正例：限定日 15 号，命中当月 15 日 12:00。 */
    @Test
    fun dayOfMonthMatch() {
        val expr = CronKernel2.parse("0 12 15 * *")
        val fire = CronKernel2.next(expr, epoch202601010000)
        assertTrue(fire.matched)
        assertEquals(1768478400L, fire.epochSecond) // 2026-01-15 12:00:00Z
    }

    /** 正例：限定周一（dow=1），参照日周四，下一命中为 1 月 5 日 09:00。 */
    @Test
    fun dayOfWeekMatch() {
        val expr = CronKernel2.parse("0 9 * * 1")
        val fire = CronKernel2.next(expr, epoch202601010000)
        assertTrue(fire.matched)
        assertEquals(1767603600L, fire.epochSecond) // 2026-01-05 09:00:00Z
    }

    /** 正例：限定月 6 月，命中 6 月 1 日 00:00。 */
    @Test
    fun monthRestriction() {
        val expr = CronKernel2.parse("0 0 1 6 *")
        val fire = CronKernel2.next(expr, epoch202601010000)
        assertTrue(fire.matched)
        assertEquals(1780272000L, fire.epochSecond) // 2026-06-01 00:00:00Z
    }

    /** 正例：小时区间 9-18，10:00 之后下一整点为 11:00。 */
    @Test
    fun hourRangeField() {
        val expr = CronKernel2.parse("0 9-18 * * *")
        val fire = CronKernel2.next(expr, 1767261600L) // 2026-01-01 10:00:00Z
        assertTrue(fire.matched)
        assertEquals(1767265200L, fire.epochSecond) // 2026-01-01 11:00:00Z
    }

    /** 正例：分钟步长 15，10:00 之后命中 10:15。 */
    @Test
    fun stepMinuteField() {
        val expr = CronKernel2.parse("*/15 * * * *")
        val fire = CronKernel2.next(expr, 1767261600L) // 2026-01-01 10:00:00Z
        assertTrue(fire.matched)
        assertEquals(1767262500L, fire.epochSecond) // 2026-01-01 10:15:00Z
    }

    /** 边界：参照时刻恰为触发点，不重复命中当下，取下一日同一时刻。 */
    @Test
    fun exactInstantNotRepeated() {
        val expr = CronKernel2.parse("0 10 * * *")
        val fire = CronKernel2.next(expr, 1767261600L) // 2026-01-01 10:00:00Z
        assertTrue(fire.matched)
        assertEquals(1767348000L, fire.epochSecond) // 2026-01-02 10:00:00Z
    }

    /** 边界：年末 31 日 23:00 触发，命中 2026-12-31 23:00。 */
    @Test
    fun monthEndDecember31() {
        val expr = CronKernel2.parse("0 23 31 12 *")
        val fire = CronKernel2.next(expr, epoch202601010000)
        assertTrue(fire.matched)
        assertEquals(1798758000L, fire.epochSecond) // 2026-12-31 23:00:00Z
    }

    /** 边界：dow=0 表示周日，参照日周四，下一命中为 1 月 4 日周日 12:00。 */
    @Test
    fun sundayDowZero() {
        val expr = CronKernel2.parse("0 12 * * 0")
        val fire = CronKernel2.next(expr, epoch202601010000)
        assertTrue(fire.matched)
        assertEquals(1767528000L, fire.epochSecond) // 2026-01-04 12:00:00Z
    }

    /** 边界：dom 与 dow 双受限按 OR；周一 1 月 5 日早于 15 号，先命中周一。 */
    @Test
    fun domDowOrSemantics() {
        val expr = CronKernel2.parse("0 12 15 * 1")
        val fire = CronKernel2.next(expr, epoch202601010000)
        assertTrue(fire.matched)
        assertEquals(1767614400L, fire.epochSecond) // 2026-01-05 12:00:00Z
    }

    /** 非法：段数只有 4 段，整式 INVALID，推算不命中。 */
    @Test
    fun wrongTokenCountInvalid() {
        val expr = CronKernel2.parse("* * * *")
        assertEquals(CronMark2.INVALID, expr.mark)
        val fire = CronKernel2.next(expr, epoch202601010000)
        assertFalse(fire.matched)
        assertEquals(0L, fire.epochSecond)
        assertEquals(CronMark2.INVALID, fire.mark)
    }

    /** 非法：分钟 60 越出 0..59，整式 INVALID。 */
    @Test
    fun outOfRangeMinuteInvalid() {
        val expr = CronKernel2.parse("60 * * * *")
        assertEquals(CronMark2.INVALID, expr.mark)
    }

    /** 非法：字段 token 不可解析为数字，整式 INVALID。 */
    @Test
    fun nonNumericTokenInvalid() {
        val expr = CronKernel2.parse("abc * * * *")
        assertEquals(CronMark2.INVALID, expr.mark)
    }

    /** 统计快照三态分桶对账：PLAIN / CLAMPED / INVALID 解析各一，命中推算一次。 */
    @Test
    fun statsSnapshotBuckets() {
        val recorder = Cron2Stats2Recorder()
        val plain = CronKernel2.parse("0 12 * * 1")
        val clamped = CronKernel2.parse("*/0 * * * *")
        val bad = CronKernel2.parse("* * *")
        recorder.recordParse(plain)
        recorder.recordParse(clamped)
        recorder.recordParse(bad)
        recorder.recordNext(CronKernel2.next(plain, epoch202601010000))
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(3, snap.parseCount)
        assertEquals(1, snap.nextCount)
        assertEquals(1, snap.matchCount)
        assertEquals(0, snap.emptyCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        // 步长兜底后表达式仍可推算：每分钟触发，参照日 00:00 之后命中 00:01。
        val clampedFire = CronKernel2.next(clamped, epoch202601010000)
        assertTrue(clampedFire.matched)
        assertEquals(1767225660L, clampedFire.epochSecond)
    }
}
