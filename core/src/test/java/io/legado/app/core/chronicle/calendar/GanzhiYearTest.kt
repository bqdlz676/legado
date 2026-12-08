package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import io.legado.app.core.data.parse.ParseTestAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GanzhiYearQuery] 年柱单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：公元前负年份命中（-841、-221）、生肖 / 出处附记单查、缺年份缺失原因；
 * 另附真实年表集成测。每条用例标注「改坏哪条规则会让它红」。
 */
class GanzhiYearTest {

    /** 年柱样本：两条公元前负年份 + 一条近世；era_ref 可空。 */
    private val yearsSample = buildString {
        appendLine("year\tganzhi_year\tzodiac\tera_ref")
        appendLine("-841\t己未\t羊\t")
        appendLine("-221\t己卯\t兔\t")
        appendLine("1900\t庚子\t鼠\t近世")
    }

    /** 装配内联样本；其余四表按空表降级。 */
    private fun load(): CalendarTables = CalendarTables.fromText(
        daysText = null,
        yearsText = yearsSample,
        termsText = null,
        moonsText = null,
        shushuText = null,
    )

    /** 公元前：-841 命中己未羊，era_ref 空带回 null；-221 命中己卯兔。 */
    @Test
    fun `公元前负年份 命中年干支与生肖`() {
        // 红点：负年份被越界闸门拦截、或干支 / 生肖取错，断言会红。
        val early = GanzhiYearQuery.from(load()).of(-841)
        assertTrue(early is GanzhiYearResult.Resolved)
        val earlyEntry = (early as GanzhiYearResult.Resolved).entry
        assertEquals("己未", earlyEntry.ganzhi)
        assertEquals("羊", earlyEntry.zodiac)
        assertNull("era_ref 留空带回 null", earlyEntry.eraRef)

        val qin = GanzhiYearQuery.from(load()).of(-221)
        val qinEntry = (qin as GanzhiYearResult.Resolved).entry
        assertEquals("己卯", qinEntry.ganzhi)
        assertEquals("兔", qinEntry.zodiac)
    }

    /** 单查：生肖 / 出处附记按年命中；未登记年份返回 null。 */
    @Test
    fun `生肖与出处附记 单查命中 未登记返null`() {
        // 红点：未登记年份被就近同周期顶替、或附记造占位出处，断言会红。
        val query = GanzhiYearQuery.from(load())
        assertEquals("羊", query.zodiacOf(-841))
        assertNull(query.eraRefOf(-841))
        assertEquals("近世", query.eraRefOf(1900))
        assertNull("未登记年份生肖返 null", query.zodiacOf(-800))
        assertNull("未登记年份出处返 null", query.eraRefOf(-800))
    }

    /** 缺年份：表内无该年行落 Missing，原因具体到年份，不就近取同周期年份顶替。 */
    @Test
    fun `缺年份 返回缺失且原因具体`() {
        // 红点：缺年份被同周期干支顶替、或原因不含年份，断言会红。
        val missing = GanzhiYearQuery.from(load()).of(-800)
        assertTrue(missing is GanzhiYearResult.Missing)
        assertTrue((missing as GanzhiYearResult.Missing).reason.contains("-800"))
    }

    /** 越界：晚于表末年落 Missing，原因写明超出表覆盖，不外推 2100 之后。 */
    @Test
    fun `超出表覆盖 后段年份返回缺失`() {
        val out = GanzhiYearQuery.from(load()).of(2100)
        assertTrue(out is GanzhiYearResult.Missing)
        assertTrue((out as GanzhiYearResult.Missing).reason.contains("超出表覆盖"))
    }

    /** 集成测：真实年表 -841、-221 命中；任一表未注入则跳过。 */
    @Test
    fun `集成测 真实年表公元前年份对账`() {
        val years = ParseTestAssets.readText("calendar/ganzhi_years.tsv")
        if (years != null) {
            val tables = CalendarTables.fromText(null, years, null, null, null)
            val early = GanzhiYearQuery.from(tables).of(-841)
            assertEquals("己未", (early as GanzhiYearResult.Resolved).entry.ganzhi)
            val qin = GanzhiYearQuery.from(tables).of(-221)
            assertEquals("己卯", (qin as GanzhiYearResult.Resolved).entry.ganzhi)
        } else {
            // 缺表兜底：年表未装载落 Missing，原因具体，不按六十周期反推
            // （GanzhiYear.kt:60-61）；生肖单查未登记返 null。
            val empty = CalendarTables.fromText(null, null, null, null, null)
            val missing = GanzhiYearQuery.from(empty).of(-841)
            assertTrue("缺件降级 应落 Missing", missing is GanzhiYearResult.Missing)
            assertNull("缺件降级 生肖单查返 null", GanzhiYearQuery.from(empty).zodiacOf(-841))
        }
    }
}
