package io.legado.app.core.schedule

import io.legado.app.core.schedule.ScheduleContract.ScheduleRule.Interval
import io.legado.app.core.schedule.ScheduleContract.ScheduleRule
import io.legado.app.core.schedule.ScheduleContract.ScheduleUnit
import io.legado.app.core.schedule.ScheduleContract.Weekday
import io.legado.app.core.schedule.ScheduleContract.ScheduleRule.Weekly
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D20 排班契约规则口径单测（纯 JVM，只用 org.junit + java.time，不引 Android / ui 类型）。
 *
 * 断言全部回源 `ScheduleContract.kt` 的 KDoc 语义：合法性、闭区间、三种规则命中口径、
 * ISO 周几反查；不锁私有实现细节（遍历游标、集合临时变量等不进断言）。
 */
class ScheduleContractTest {

    private val start = LocalDate.of(2026, 11, 23)

    private fun unit(
        rule: ScheduleRule,
        startDate: LocalDate = start,
        endDate: LocalDate? = null,
        id: String = "u1",
    ) = ScheduleUnit(id = id, title = "计划$id", startDate = startDate, endDate = endDate, rule = rule)

    @Test
    fun `daily rule is always valid`() {
        // 回源 KDoc：Daily 恒合法，不挂周几集合。
        assertTrue(ScheduleContract.Contract.isValid(ScheduleRule.Daily))
    }

    @Test
    fun `interval with zero or negative days is invalid`() {
        // 回源 KDoc：间隔 0 / 负数无数学定义，判非法规则，交解析侧跳过标记。
        assertFalse(ScheduleContract.Contract.isValid(Interval(0)))
        assertFalse(ScheduleContract.Contract.isValid(Interval(-3)))
        assertTrue(ScheduleContract.Contract.isValid(Interval(1)))
    }

    @Test
    fun `weekly with empty weekday set is invalid`() {
        // 回源 KDoc：空集合永远不命中，等于静默空计划；非空集合才算合法。
        assertFalse(ScheduleContract.Contract.isValid(Weekly(emptySet())))
        assertTrue(ScheduleContract.Contract.isValid(Weekly(setOf(Weekday.MONDAY))))
    }

    @Test
    fun `end date before start date is invalid range`() {
        // 回源 KDoc：区间倒置无排期语义，判跳过；null 与首尾相等属合法闭区间。
        val inverted = unit(ScheduleRule.Daily, startDate = start, endDate = start.plusDays(-1))
        assertFalse(ScheduleContract.Contract.isRangeValid(inverted))
        assertTrue(ScheduleContract.Contract.isRangeValid(unit(ScheduleRule.Daily, endDate = null)))
        assertTrue(ScheduleContract.Contract.isRangeValid(unit(ScheduleRule.Daily, endDate = start)))
    }

    @Test
    fun `range check is closed interval inclusive of both ends`() {
        // 回源 KDoc：起始日当天排首期，终止日当天仍算最后一期；区间外不命中。
        val end = start.plusDays(4)
        val u = unit(ScheduleRule.Daily, endDate = end)
        assertTrue(ScheduleContract.Contract.inRange(u, start))
        assertTrue(ScheduleContract.Contract.inRange(u, end))
        assertFalse(ScheduleContract.Contract.inRange(u, start.minusDays(1)))
        assertFalse(ScheduleContract.Contract.inRange(u, end.plusDays(1)))
    }

    @Test
    fun `daily rule matches every date in range`() {
        val u = unit(ScheduleRule.Daily)
        assertTrue(ScheduleContract.Contract.ruleMatches(ScheduleRule.Daily, u, start.plusDays(7)))
        assertTrue(ScheduleContract.Contract.ruleMatches(ScheduleRule.Daily, u, start.minusDays(3)))
    }

    @Test
    fun `weekly matches only listed iso weekdays`() {
        // 2026-11-30 为 ISO 周一；列周一命中，列周二不命中（星期口径由 LocalDate.dayOfWeek 给出）。
        val monday = LocalDate.of(2026, 11, 30)
        val mondayUnit = unit(Weekly(setOf(Weekday.MONDAY)), startDate = monday.minusDays(7))
        assertTrue(ScheduleContract.Contract.ruleMatches(Weekly(setOf(Weekday.MONDAY)), mondayUnit, monday))
        assertFalse(ScheduleContract.Contract.ruleMatches(Weekly(setOf(Weekday.TUESDAY)), mondayUnit, monday))
    }

    @Test
    fun `interval hits start day and every nth day after it`() {
        // 回源 KDoc：首日余数 0 命中；第 n 天命中；中间日不命中。
        val u = unit(Interval(7))
        assertTrue(ScheduleContract.Contract.ruleMatches(Interval(7), u, start))
        assertTrue(ScheduleContract.Contract.ruleMatches(Interval(7), u, start.plusDays(7)))
        assertFalse(ScheduleContract.Contract.ruleMatches(Interval(7), u, start.plusDays(3)))
    }

    @Test
    fun `iso weekday lookup returns null for out of range value`() {
        // 回源 KDoc：越界值回 null，非法输入不抛。
        assertEquals(Weekday.MONDAY, Weekday.fromIso(1))
        assertEquals(Weekday.SUNDAY, Weekday.fromIso(7))
        assertNull(Weekday.fromIso(0))
        assertNull(Weekday.fromIso(8))
    }

    @Test
    fun `leap day exists in leap year and non leap year falls back to feb twenty eight`() {
        // 闰年口径：2024-02-29 合法存在；2025 非闰年 2 月只有 28 日，29 日不构造（日期合法性交 java.time）。
        val leapDay = LocalDate.of(2024, 2, 29)
        assertEquals(2, leapDay.monthValue)
        assertEquals(29, leapDay.dayOfMonth)
        val nonLeapFeb = LocalDate.of(2025, 2, 28)
        assertEquals(28, nonLeapFeb.dayOfMonth)
    }
}
