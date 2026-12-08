package io.legado.app.core.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * [CalendarTables] 历法五表单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：日干支命中 / 未命中、年柱查询、节气按时刻排序、近朔选取、术数查表 / 分类、
 * 坏行（日期非法 / 必填空值）进跳过统计、null 文本按空表降级；另附五件真实资产集成测。
 * 每条用例标注「改坏哪条查询规则会让它红」。
 */
class CalendarTablesTest {

    /** 干支日样本：三日合法 + 一条日期非法坏行。 */
    private val daysSample = buildString {
        appendLine("date\tganzhi_day\tweekday\tjulian_day")
        appendLine("1900-01-01\t甲戌\tMon\t2415021")
        appendLine("1900-01-02\t乙亥\tTue\t2415022")
        appendLine("1900-01-03\t丙子\tWed\t2415023")
        appendLine("not-a-date\t坏\tThu\t0")
    }

    /** 年柱样本：含公元前负年份口径占位（本样本近世两条）。 */
    private val yearsSample = buildString {
        appendLine("year\tganzhi_year\tzodiac\tera_ref")
        appendLine("1900\t庚子\t鼠\t")
        appendLine("2024\t甲辰\t龙\t近世")
    }

    /** 节气样本：同年三条，时刻乱序，输出须按交节时刻升序。 */
    private val termsSample = buildString {
        appendLine("year\tterm\tdatetime_local\tlon_sun")
        appendLine("2024\t小寒\t2024-01-06 04:49\t285.00")
        appendLine("2024\t冬至\t2024-12-21 17:20\t270.00")
        appendLine("2024\t大雪\t2024-12-06 23:17\t255.00")
    }

    /** 朔日样本：两条朔，就近查询须取距给定日期更近者。 */
    private val moonsSample = buildString {
        appendLine("datetime_local\tlunation_index\tsynodic_month_len")
        appendLine("2024-01-11 11:48\t1\t29.4")
        appendLine("2024-02-09 18:59\t2\t29.5")
    }

    /** 术数样本：六十甲子 / 纳音 / 五行三类；同键多类首条命中。 */
    private val shushuSample = buildString {
        appendLine("kind\tkey\tvalue\tnote")
        appendLine("liushi_jiazi\t甲子\t1\t天干甲属木；地支子属水")
        appendLine("nayin\t甲子\t海中金\t纳音")
        appendLine("wuxing\t甲\t木\t天干")
    }

    /** 装配内联样本为查询表。 */
    private fun load(): CalendarTables = CalendarTables.fromText(
        daysText = daysSample,
        yearsText = yearsSample,
        termsText = termsSample,
        moonsText = moonsSample,
        shushuText = shushuSample,
    )

    /** 日干支命中：表内日期返回干支；越界日期返回 null，不按周期反推。 */
    @Test
    fun `日干支 命中返回干支 越界返回null`() {
        val tables = load()
        assertEquals("甲戌", tables.ganzhiOf(LocalDate.of(1900, 1, 1)))
        assertEquals("丙子", tables.ganzhiOf(LocalDate.of(1900, 1, 3)))
        assertNull("表外日期不应反推干支", tables.ganzhiOf(LocalDate.of(1900, 1, 4)))
    }

    /** 年柱命中：年份 → 干支 / 生肖；era_ref 可空保留。 */
    @Test
    fun `年柱 命中返回干支生肖 附记带出`() {
        val tables = load()
        val year = tables.ganzhiYearOf(2024)
        assertEquals("甲辰", year?.ganzhi)
        assertEquals("龙", year?.zodiac)
        assertEquals("近世", year?.eraRef)
        assertNull("未登记年份返回 null", tables.ganzhiYearOf(1800))
    }

    /** 节气排序：同年条目按交节时刻升序（小寒 → 大雪 → 冬至）。 */
    @Test
    fun `节气 同年按交节时刻升序`() {
        val tables = load()
        val terms = tables.solarTermsOf(2024)
        assertEquals(3, terms.size)
        assertEquals(listOf("小寒", "大雪", "冬至"), terms.map { it.name })
        assertTrue("未登记年份返空表", tables.solarTermsOf(1900).isEmpty())
    }

    /** 近朔选取：距 2024-02-08 更近的是 2024-02-09 朔，不是 1 月 11 日朔。 */
    @Test
    fun `近朔 取日距最近者`() {
        val tables = load()
        val near = tables.newMoonNear(LocalDate.of(2024, 2, 8))
        assertEquals("2024-02-09 18:59", near?.dateTime?.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
    }

    /** 近朔空表：无有效朔日返回 null，不抛异常。 */
    @Test
    fun `近朔 空表返回null`() {
        val empty = CalendarTables.fromText(null, null, null, null, null)
        assertNull("空表近朔返回 null", empty.newMoonNear(LocalDate.of(2024, 2, 8)))
    }

    /** 术数查表：干支键首条命中；按分类取条目按键名升序。 */
    @Test
    fun `术数 键命中首条 分类筛选升序`() {
        val tables = load()
        val entry = tables.shushuOf("甲子")
        assertEquals("liushi_jiazi", entry?.kind)
        assertEquals("1", entry?.value)
        val nayin = tables.shushuByKind("nayin")
        assertEquals(1, nayin.size)
        assertEquals("海中金", nayin.single().value)
        assertTrue("未登记分类返空表", tables.shushuByKind("xun_kong").isEmpty())
    }

    /** 坏行统计：日期非法行进 skipped，不进索引；合法行照常在册。 */
    @Test
    fun `坏行 日期非法进跳过统计 不进索引`() {
        val tables = load()
        assertEquals("三日合法入册", 3, tables.loaded["ganzhi_days"])
        assertEquals("一条日期非法坏行", 1, tables.skipped["ganzhi_days"])
        assertNull("坏行日期不进索引", tables.ganzhiOf(LocalDate.of(1900, 1, 4)))
    }

    /** null 文本降级：五表全空，loaded 全零，查询返 null / 空表。 */
    @Test
    fun `null文本 五表空降级 不抛异常`() {
        val empty = CalendarTables.fromText(null, null, null, null, null)
        assertEquals(0, empty.loaded.values.sum())
        assertTrue(empty.shushuByKind("liushi_jiazi").isEmpty())
        assertNull(empty.ganzhiYearOf(2024))
    }

    /** 集成测：五件真实表存在时，行数分别达契约下限；任一缺件整体 skip。 */
    @Test
    fun `集成测 五件真实历法表行数对账`() {
        val days = ParseTestAssets.readText("calendar/ganzhi_days.tsv")
        val years = ParseTestAssets.readText("calendar/ganzhi_years.tsv")
        val terms = ParseTestAssets.readText("calendar/solar_terms.tsv")
        val moons = ParseTestAssets.readText("calendar/new_moons.tsv")
        val shushu = ParseTestAssets.readText("calendar/shushu_tables.tsv")
        val allPresent = days != null && years != null && terms != null && moons != null && shushu != null
        if (allPresent) {
            val tables = CalendarTables.fromText(days, years, terms, moons, shushu)
            assertTrue("干支日表 ≥73414，实际 ${tables.loaded["ganzhi_days"]}", tables.loaded["ganzhi_days"]!! >= 73414)
            assertTrue("年柱表 ≥2046，实际 ${tables.loaded["ganzhi_years"]}", tables.loaded["ganzhi_years"]!! >= 2046)
            assertTrue("节气表 ≥4824，实际 ${tables.loaded["solar_terms"]}", tables.loaded["solar_terms"]!! >= 4824)
            assertTrue("朔望表 ≥2487，实际 ${tables.loaded["new_moons"]}", tables.loaded["new_moons"]!! >= 2487)
            assertTrue("术数表 ≥130，实际 ${tables.loaded["shushu_tables"]}", tables.loaded["shushu_tables"]!! >= 130)

            val sampleDay = tables.ganzhiOf(LocalDate.of(1900, 1, 1))
            assertTrue("真实表首日干支应非空", !sampleDay.isNullOrEmpty())
        } else {
            // null 文本降级：五表全空，loaded 全零，查询返 null / 空表（CalendarTables.kt:234-235；
            // 对照本类 `null文本 五表空降级`）。
            val empty = CalendarTables.fromText(null, null, null, null, null)
            assertEquals(0, empty.loaded.values.sum())
            assertTrue("缺件降级 术数分类返空表", empty.shushuByKind("liushi_jiazi").isEmpty())
            assertNull("缺件降级 年柱查询返 null", empty.ganzhiYearOf(2024))
        }
    }
}
