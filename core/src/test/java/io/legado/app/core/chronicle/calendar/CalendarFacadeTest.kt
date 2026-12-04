package io.legado.app.core.chronicle.calendar

import io.legado.app.core.chronicle.ChronicleEntry
import io.legado.app.core.data.parse.CalendarTables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * [CalendarFacade] 编年画像门面单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：describe 全字段装配、画像日干支与独立 [GanzhiDayQuery.of] 同值（同一数据源）、
 * 缺行字段落 null 并带原因、空表降级、[ChronicleEntry] 接线转发。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class CalendarFacadeTest {

    /** 干支日样本：首尾边界三日。 */
    private val daysSample = buildString {
        appendLine("date\tganzhi_day\tweekday\tjulian_day")
        appendLine("1900-01-01\t甲戌\tMon\t2415021")
        appendLine("1900-01-02\t乙亥\tTue\t2415022")
        appendLine("2100-12-31\t丁未\tFri\t2488434")
    }

    /** 年柱样本：含公元前 -841 与近世 1900。 */
    private val yearsSample = buildString {
        appendLine("year\tganzhi_year\tzodiac\tera_ref")
        appendLine("-841\t己未\t羊\t")
        appendLine("1900\t庚子\t鼠\t近世")
        appendLine("2024\t甲辰\t龙\t")
    }

    /** 节气样本：跨年边界三条。 */
    private val termsSample = buildString {
        appendLine("year\tterm\tdatetime_local\tlon_sun")
        appendLine("2024\t冬至\t2024-12-21 17:20\t270.00")
        appendLine("2025\t小寒\t2025-01-05 10:32\t285.00")
        appendLine("2025\t大寒\t2025-01-20 03:59\t300.00")
    }

    /** 朔望样本：两次朔。 */
    private val moonsSample = buildString {
        appendLine("datetime_local\tlunation_index\tsynodic_month_len")
        appendLine("2024-01-11 11:48\t1\t29.4")
        appendLine("2024-02-09 18:59\t2\t29.5")
    }

    /** 术数样本：六十甲子 / 纳音 / 旬空 / 建除 / 五行。 */
    private val shushuSample = buildString {
        appendLine("kind\tkey\tvalue\tnote")
        appendLine("liushi_jiazi\t甲戌\t11\t干支序位")
        appendLine("liushi_jiazi\t乙亥\t12\t干支序位")
        appendLine("liushi_jiazi\t丁未\t44\t干支序位")
        appendLine("nayin\t甲戌乙亥\t山头火\t纳音")
        appendLine("xun_kong\t甲戌旬\t申/酉\t旬空")
        appendLine("jianchu\t开\t11\t建除")
        appendLine("wuxing\t甲\t木\t天干五行")
        appendLine("wuxing\t戌\t土\t地支五行")
    }

    /** 装配内联五表为查询表。 */
    private fun load(): CalendarTables = CalendarTables.fromText(
        daysText = daysSample,
        yearsText = yearsSample,
        termsText = termsSample,
        moonsText = moonsSample,
        shushuText = shushuSample,
    )

    /** 全字段装配：1900-01-01 干支日 / 年柱 / 节气 / 月相 / 纳音 / 旬空 / 建除 / 五行齐备。 */
    @Test
    fun `describe 全字段装配 各术数命中`() {
        // 红点：任一字段取空、查表口径分叉，对应断言会红。
        val profile = CalendarFacade(load()).describe(LocalDate.of(1900, 1, 1))

        assertEquals("甲戌", profile.dayGanzhi?.ganzhi)
        assertEquals("庚子", profile.yearGanzhi?.ganzhi)
        assertTrue("最近节气非空", profile.solarTerm != null)
        assertTrue("最近朔非空", profile.lunarPhase?.nearestNewMoon != null)
        assertEquals("山头火", profile.nayin)
        assertEquals("申/酉", profile.xunkong)
        assertEquals("开", profile.jianchu)
        assertEquals("木", profile.wuxing)
    }

    /** 一致性硬线：画像日干支与独立单查同值，同一数据源，断言数据类相等。 */
    @Test
    fun `画像日干支与独立单查完全同值`() {
        // 红点：门面另起一套查表口径、或干支被二次推算改写，相等断言会红。
        val tables = load()
        val date = LocalDate.of(1900, 1, 1)
        val profile = CalendarFacade(tables).describe(date)
        val standalone = (GanzhiDayQuery.from(tables).of(date) as GanzhiDayResult.Resolved).day
        assertEquals(standalone, profile.dayGanzhi)
    }

    /** 缺行：表内缺该日干支，日干支 / 纳音 / 旬空 / 建除 / 五行落 null，原因具体留痕。 */
    @Test
    fun `缺行字段 返null并带原因`() {
        // 红点：缺行日被就近干支顶替、或缺失字段不留原因，断言会红。
        val profile = CalendarFacade(load()).describe(LocalDate.of(1900, 1, 3))
        assertNull("缺行日干支返 null", profile.dayGanzhi)
        assertNull("日干支缺则纳音返 null", profile.nayin)
        assertNull("日干支缺则旬空返 null", profile.xunkong)
        assertNull("日支缺则建除返 null", profile.jianchu)
        assertNull("天干缺则五行返 null", profile.wuxing)
        assertTrue(profile.reasons.containsKey("dayGanzhi"))
        assertTrue(profile.reasons.containsKey("nayin"))
        assertTrue(profile.reasons.containsKey("xunkong"))
        assertTrue(profile.reasons.containsKey("jianchu"))
        assertTrue(profile.reasons.containsKey("wuxing"))
        // 年柱独立于日柱：1900 年仍命中庚子，不受缺日影响。
        assertEquals("庚子", profile.yearGanzhi?.ganzhi)
    }

    /** 公元前：按日期公历年查年柱，-841 命中己未羊；日柱缺行不影响年柱。 */
    @Test
    fun `公元前年份 年柱随画像带出`() {
        val profile = CalendarFacade(load()).describe(LocalDate.of(-841, 6, 15))
        assertEquals("己未", profile.yearGanzhi?.ganzhi)
        assertEquals("羊", profile.yearGanzhi?.zodiac)
        assertNull("日表无公元前日柱", profile.dayGanzhi)
    }

    /** 空表降级：五表全空，各字段为 null，原因留痕，不出空白对象。 */
    @Test
    fun `空表 全字段返null原因留痕`() {
        val empty = CalendarTables.fromText(null, null, null, null, null)
        val profile = CalendarFacade(empty).describe(LocalDate.of(1900, 1, 1))
        assertNull(profile.dayGanzhi)
        assertNull(profile.yearGanzhi)
        assertNull(profile.solarTerm)
        assertNull(profile.lunarPhase?.nearestNewMoon)
        assertNull(profile.nayin)
        assertNull(profile.xunkong)
        assertNull(profile.jianchu)
        assertNull(profile.wuxing)
        assertTrue(profile.reasons.isNotEmpty())
    }

    /** 接线自证：[ChronicleEntry] 转发门面 describe，结论与门面直出一致。 */
    @Test
    fun `编年域入口 转发门面画像`() {
        // 红点：入口未接门面、或转发时丢字段，相等断言会红。
        val tables = load()
        val date = LocalDate.of(1900, 1, 1)
        val viaEntry = ChronicleEntry(tables).describe(date)
        val direct = CalendarFacade(tables).describe(date)
        assertEquals(direct, viaEntry)
        assertEquals("甲戌", viaEntry.dayGanzhi?.ganzhi)
    }
}
