package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import io.legado.app.core.data.parse.ParseTestAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * [GanzhiDayQuery] 日干支单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：表内首日 / 末日边界、越界缺失原因、闰年 2 月 29 命中、六十甲子序位归属；
 * 另附五件真实表集成测。每条用例标注「改坏哪条查询规则会让它红」。
 */
class GanzhiDayTest {

    /** 干支日样本：首尾边界三日 + 闰年 2 月 29 一条。 */
    private val daysSample = buildString {
        appendLine("date\tganzhi_day\tweekday\tjulian_day")
        appendLine("1900-01-01\t甲戌\tMon\t2415021")
        appendLine("1900-01-02\t乙亥\tTue\t2415022")
        appendLine("2024-02-29\t壬子\tThu\t2460330")
        appendLine("2100-12-31\t丁未\tFri\t2488434")
    }

    /** 术数样本：六十甲子序位；序位与日干支一一对应。 */
    private val shushuSample = buildString {
        appendLine("kind\tkey\tvalue\tnote")
        appendLine("liushi_jiazi\t甲戌\t11\t干支序位")
        appendLine("liushi_jiazi\t乙亥\t12\t干支序位")
        appendLine("liushi_jiazi\t壬子\t49\t干支序位")
        appendLine("liushi_jiazi\t丁未\t44\t干支序位")
    }

    /** 装配内联样本为查询表；其余三表按空表降级。 */
    private fun load(): CalendarTables = CalendarTables.fromText(
        daysText = daysSample,
        yearsText = null,
        termsText = null,
        moonsText = null,
        shushuText = shushuSample,
    )

    /** 边界：首日 1900-01-01 命中甲戌，序位 11；末日 2100-12-31 命中丁未，序位 44。 */
    @Test
    fun `首尾边界 首日末日命中干支与序位`() {
        // 红点：边界日被越界闸门拦截、或序位取错，干支 / 序位断言会红。
        val first = GanzhiDayQuery.from(load()).of(LocalDate.of(1900, 1, 1))
        assertTrue(first is GanzhiDayResult.Resolved)
        val firstDay = (first as GanzhiDayResult.Resolved).day
        assertEquals("甲戌", firstDay.ganzhi)
        assertEquals("甲", firstDay.stem)
        assertEquals("戌", firstDay.branch)
        assertEquals(11, firstDay.ordinal)

        val last = GanzhiDayQuery.from(load()).of(LocalDate.of(2100, 12, 31))
        val lastDay = (last as GanzhiDayResult.Resolved).day
        assertEquals("丁未", lastDay.ganzhi)
        assertEquals(44, lastDay.ordinal)
    }

    /** 越界：早于首日 / 晚于末日落 Missing，原因写明「超出表覆盖」，不按周期反推。 */
    @Test
    fun `越界日期 返回缺失且原因写明超出表覆盖`() {
        // 红点：越界日期被反推成干支、或原因不含「超出表覆盖」，断言会红。
        val before = GanzhiDayQuery.from(load()).of(LocalDate.of(1899, 12, 31))
        assertTrue(before is GanzhiDayResult.Missing)
        assertTrue((before as GanzhiDayResult.Missing).reason.contains("超出表覆盖"))

        val after = GanzhiDayQuery.from(load()).of(LocalDate.of(2101, 1, 1))
        assertTrue(after is GanzhiDayResult.Missing)
        assertTrue((after as GanzhiDayResult.Missing).reason.contains("超出表覆盖"))
    }

    /** 闰年：2024-02-29 为合法闰日，查表命中壬子；LocalDate 构造不抛异常。 */
    @Test
    fun `闰年二月二十九 闰日命中干支`() {
        // 红点：闰日被当成非法日期、或干支未命中，解析断言会红。
        val leap = GanzhiDayQuery.from(load()).of(LocalDate.of(2024, 2, 29))
        val leapDay = (leap as GanzhiDayResult.Resolved).day
        assertEquals("壬子", leapDay.ganzhi)
        assertEquals(49, leapDay.ordinal)
    }

    /** 表内缺行：日表缺该日时落 Missing，原因具体到日期，不外推补值。 */
    @Test
    fun `表内缺行 返回缺失且原因具体`() {
        // 红点：缺行日期被就近干支顶替、或原因不含日期，断言会红。
        val missing = GanzhiDayQuery.from(load()).of(LocalDate.of(2024, 3, 1))
        assertTrue(missing is GanzhiDayResult.Missing)
        assertTrue((missing as GanzhiDayResult.Missing).reason.contains("2024-03-01"))
    }

    /** 集成测：真实日表首日 / 末日干支非空；任一表未注入则跳过。 */
    @Test
    fun `集成测 真实日表边界干支对账`() {
        val days = ParseTestAssets.readText("calendar/ganzhi_days.tsv")
        val shushu = ParseTestAssets.readText("calendar/shushu_tables.tsv")
        if (days != null && shushu != null) {
            val tables = CalendarTables.fromText(days, null, null, null, shushu)
            val first = GanzhiDayQuery.from(tables).of(LocalDate.of(1900, 1, 1))
            assertTrue((first as GanzhiDayResult.Resolved).day.ganzhi.isNotEmpty())
            val last = GanzhiDayQuery.from(tables).of(LocalDate.of(2100, 12, 31))
            assertTrue((last as GanzhiDayResult.Resolved).day.ganzhi.isNotEmpty())
            assertNull("表外日期不应反推", tables.ganzhiOf(LocalDate.of(1899, 12, 31)))
        } else {
            // 缺表兜底：日表未装载落 Missing，无表可查不反推（GanzhiDay.kt:53-54）。
            val empty = CalendarTables.fromText(null, null, null, null, null)
            val missing = GanzhiDayQuery.from(empty).of(LocalDate.of(1900, 1, 1))
            assertTrue("缺件降级 应落 Missing", missing is GanzhiDayResult.Missing)
        }
    }
}
