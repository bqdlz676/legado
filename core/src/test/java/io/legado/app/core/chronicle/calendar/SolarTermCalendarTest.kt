package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import io.legado.app.core.data.parse.ParseTestAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * [SolarTermCalendar] 节气单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：同年节气按时刻升序、最近节气 + 相差天数、跨年边界取下一节气（12 月下旬 → 次年 1 月）；
 * 另附真实节气表集成测。每条用例标注「改坏哪条规则会让它红」。
 */
class SolarTermCalendarTest {

    /** 节气样本：2024 冬至 + 2025 小寒 / 大寒，用于跨年边界检索。 */
    private val termsSample = buildString {
        appendLine("year\tterm\tdatetime_local\tlon_sun")
        appendLine("2024\t冬至\t2024-12-21 17:20\t270.00")
        appendLine("2025\t小寒\t2025-01-05 10:32\t285.00")
        appendLine("2025\t大寒\t2025-01-20 03:59\t300.00")
    }

    /** 装配内联样本；其余四表按空表降级。 */
    private fun load(): CalendarTables = CalendarTables.fromText(
        daysText = null,
        yearsText = null,
        termsText = termsSample,
        moonsText = null,
        shushuText = null,
    )

    /** 同年节气：按交节时刻升序（小寒 → 大寒）；无记录返空表。 */
    @Test
    fun `同年节气 按交节时刻升序`() {
        // 红点：排序落到表原始次序、或无记录造占位节气，断言会红。
        val terms = SolarTermCalendar.from(load()).termsOf(2025)
        assertEquals(listOf("小寒", "大寒"), terms.map { it.name })
        assertTrue("未登记年份返空表", SolarTermCalendar.from(load()).termsOf(1900).isEmpty())
    }

    /** 最近节气：2024-12-25 距冬至 4 天；diff = 给定日 − 节气日。 */
    @Test
    fun `最近节气 带回相差天数`() {
        // 红点：就近取错节气、或相差天数折零头 / 符号反了，断言会红。
        val at = SolarTermCalendar.from(load()).termAt(LocalDate.of(2024, 12, 25))
        assertEquals("冬至", at?.term?.name)
        assertEquals(4, at?.daysDiff)
    }

    /** 跨年边界：2024-12-25 的下一节气是 2025-01-05 小寒，跨年份自动跨表。 */
    @Test
    fun `跨年边界 下一节气落入次年一月`() {
        // 红点：跨年被公历年截断、或下一节气取成同年旧节气，断言会红。
        val next = SolarTermCalendar.from(load()).nextTerm(LocalDate.of(2024, 12, 25))
        assertEquals("小寒", next?.name)
        assertEquals(2025, next?.year)
        assertEquals("2025-01-05 10:32", next?.dateTime?.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
    }

    /** 末节气之后：表内无更晚节气返回 null，不外推次年节气。 */
    @Test
    fun `无更晚节气 返回null不外推`() {
        val next = SolarTermCalendar.from(load()).nextTerm(LocalDate.of(2025, 1, 21))
        assertNull("大寒之后无更晚节气", next)
    }

    /** 集成测：真实节气表任选一日最近节气非空；任一表未注入则跳过。 */
    @Test
    fun `集成测 真实节气表就近对账`() {
        val terms = ParseTestAssets.readText("calendar/solar_terms.tsv")
        if (terms != null) {
            val tables = CalendarTables.fromText(null, null, terms, null, null)
            val at = SolarTermCalendar.from(tables).termAt(LocalDate.of(2024, 6, 15))
            assertTrue("真实表任意日最近节气应非空", at?.term?.name != null)
        } else {
            // 空表兜底：无有效交节时刻 termAt 返 null，不外推（SolarTermCalendar.kt:54-56）。
            val empty = CalendarTables.fromText(null, null, null, null, null)
            assertNull("缺件降级 最近节气返 null", SolarTermCalendar.from(empty).termAt(LocalDate.of(2024, 6, 15)))
        }
    }
}
