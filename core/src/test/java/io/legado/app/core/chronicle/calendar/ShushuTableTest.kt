package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import io.legado.app.core.data.parse.ParseTestAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [ShushuTable] 术数单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：纳音双甲子命中、旬空定旬首回表、建除按日支序位、五行单字直查；未命中返回 null。
 * 另附真实术数表集成测。每条用例标注「改坏哪条规则会让它红」。
 */
class ShushuTableTest {

    /** 术数样本：六十甲子 / 纳音 / 旬空 / 建除 / 五行五类。 */
    private val shushuSample = buildString {
        appendLine("kind\tkey\tvalue\tnote")
        appendLine("liushi_jiazi\t甲子\t1\t干支序位")
        appendLine("liushi_jiazi\t乙丑\t2\t干支序位")
        appendLine("liushi_jiazi\t甲戌\t11\t干支序位")
        appendLine("liushi_jiazi\t乙亥\t12\t干支序位")
        appendLine("nayin\t甲子乙丑\t海中金\t纳音")
        appendLine("nayin\t甲戌乙亥\t山头火\t纳音")
        appendLine("xun_kong\t甲子旬\t戌/亥\t旬空")
        appendLine("xun_kong\t甲戌旬\t申/酉\t旬空")
        appendLine("jianchu\t建\t1\t建除")
        appendLine("jianchu\t除\t2\t建除")
        appendLine("jianchu\t开\t11\t建除")
        appendLine("wuxing\t甲\t木\t天干五行")
        appendLine("wuxing\t子\t水\t地支五行")
    }

    /** 装配内联样本；其余四表按空表降级。 */
    private fun load(): CalendarTables = CalendarTables.fromText(
        daysText = null,
        yearsText = null,
        termsText = null,
        moonsText = null,
        shushuText = shushuSample,
    )

    /** 纳音：干支在双甲子键中命中；未命中返回 null。 */
    @Test
    fun `纳音 双甲子键命中`() {
        // 红点：纳音按单干支精确匹配漏命中、或未命中被造占位五行，断言会红。
        val table = ShushuTable.from(load())
        assertEquals("海中金", table.nayinOf("甲子"))
        assertEquals("山头火", table.nayinOf("甲戌"))
        assertNull("未登记干支纳音返 null", table.nayinOf("壬午"))
    }

    /** 旬空：甲子旬空戌亥，甲戌旬空申酉；按序位定旬首回表。 */
    @Test
    fun `旬空 定旬首回表取所空两支`() {
        // 红点：旬首算错、或旬空键拼接错位，断言会红。
        val table = ShushuTable.from(load())
        assertEquals("戌/亥", table.xunkongOf("甲子"))
        assertEquals("申/酉", table.xunkongOf("甲戌"))
        assertNull("未登记干支旬空返 null", table.xunkongOf("壬午"))
    }

    /** 建除：子日建、丑日除、戌日开；非法日支返回 null。 */
    @Test
    fun `建除 按日支序位取名`() {
        // 红点：序位与建除名错位、或非法日支被放行，断言会红。
        val table = ShushuTable.from(load())
        assertEquals("建", table.jianchuOf("子"))
        assertEquals("除", table.jianchuOf("丑"))
        assertEquals("开", table.jianchuOf("戌"))
        assertNull("非法日支返 null", table.jianchuOf("X"))
    }

    /** 五行：天干 / 地支单字直查；未命中返回 null。 */
    @Test
    fun `五行 单字直查`() {
        // 红点：五行按双字匹配漏命中、或未命中被造占位五行，断言会红。
        val table = ShushuTable.from(load())
        assertEquals("木", table.wuxingOf("甲"))
        assertEquals("水", table.wuxingOf("子"))
        assertNull("未登记单字五行返 null", table.wuxingOf("丑"))
    }

    /** 集成测：真实术数表甲子纳音 / 甲木对账；任一表未注入则跳过。 */
    @Test
    fun `集成测 真实术数表对账`() {
        val shushu = ParseTestAssets.readText("calendar/shushu_tables.tsv")
        if (shushu != null) {
            val tables = CalendarTables.fromText(null, null, null, null, shushu)
            val table = ShushuTable.from(tables)
            assertEquals("海中金", table.nayinOf("甲子"))
            assertEquals("木", table.wuxingOf("甲"))
        } else {
            // 空表兜底：未命中返 null，不造占位（ShushuTable.kt:26-30,60-63）。
            val empty = ShushuTable.from(CalendarTables.fromText(null, null, null, null, null))
            assertNull("缺件降级 纳音返 null", empty.nayinOf("甲子"))
            assertNull("缺件降级 五行返 null", empty.wuxingOf("甲"))
        }
    }
}
