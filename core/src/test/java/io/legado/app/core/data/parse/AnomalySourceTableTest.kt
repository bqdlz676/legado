package io.legado.app.core.data.parse

import io.legado.app.core.anomaly.AnomalySourceIndex.AnomalySourceRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异象史源表 TSV 解析件单测（纯 JVM，只用 org.junit；内存 fixture，不读盘 / 不联网）。
 *
 * 覆盖：null 文本回落空表、有源行四字段与有源标记解析、兜底行理由留痕、列数不符进
 * malformed、缺 anomalyId 进 skippedBusiness、行号非正 / 非数值落 null、有源标记
 * true/1/yes/y 与其余值口径。断言落到行字段、坏行计数与留痕清单；禁 @Ignore、禁空断言。
 */
class AnomalySourceTableTest {

    private val HEADER = "anomalyId\tbookName\tsectionName\tlineNo\tquote\tsourceResolved\tfallbackReason"

    private fun parse(vararg lines: String): AnomalySourceTable =
        AnomalySourceTable.fromText(listOf(HEADER, *lines).joinToString("\n"))

    @Test
    fun `null 文本回落空表不抛异常`() {
        val table = AnomalySourceTable.fromText(null)
        assertTrue(table.rows.isEmpty())
        assertEquals(0, table.skippedCount)
        assertEquals(0, table.skippedBusiness)
    }

    @Test
    fun `有源行四字段齐全且有源标记解析为真`() {
        val table = parse(
            "SOLAR_ECLIPSE\t诗经\t小雅·十月之交\t1291\t十月之交，朔月辛卯。\ttrue\t",
        )
        assertEquals(1, table.rows.size)
        val row: AnomalySourceRow = table.rows.first()
        assertEquals("SOLAR_ECLIPSE", row.anomalyId)
        assertEquals("诗经", row.bookName)
        assertEquals("小雅·十月之交", row.sectionName)
        assertEquals(1291, row.lineNo)
        assertTrue(row.quote.contains("十月之交"))
        assertTrue(row.sourceResolved)
        assertNull(row.fallbackReason)
    }

    @Test
    fun `兜底行四字段留空且理由留痕`() {
        val table = parse(
            "MARS_RETROGRADE_COR\t\t\t\t\tfalse\t内置兜底描述占位，供外部锚点缺失时降级展示",
        )
        assertEquals(1, table.rows.size)
        val row = table.rows.first()
        assertFalse(row.sourceResolved)
        assertEquals("", row.bookName)
        assertEquals("", row.sectionName)
        assertNull(row.lineNo)
        assertEquals("", row.quote)
        assertEquals("内置兜底描述占位，供外部锚点缺失时降级展示", row.fallbackReason)
    }

    @Test
    fun `列数不符行进 malformed 不进业务行`() {
        val table = parse(
            "BADCOL\t只有两列",
            "SOLAR_ECLIPSE\t诗经\t篇\t1\t句\ttrue\t",
        )
        assertEquals(1, table.rows.size)
        assertEquals(1, table.malformed.size)
        assertEquals(0, table.skippedBusiness)
    }

    @Test
    fun `缺 anomalyId 行进 skippedBusiness 计数`() {
        val table = parse(
            "\t书名\t篇\t1\t句\ttrue\t",
            "SOLAR_ECLIPSE\t诗经\t篇\t1\t句\ttrue\t",
        )
        assertEquals(1, table.rows.size)
        assertEquals(1, table.skippedBusiness)
        assertEquals(1, table.skippedCount)
    }

    @Test
    fun `行号非数值或非正数落 null 不抛`() {
        val table = parse(
            "SOLAR_ECLIPSE\t诗经\t篇\tabc\t句\ttrue\t",
            "LUNAR_ECLIPSE\t礼记\t昏义\t0\t句\ttrue\t",
        )
        assertEquals(2, table.rows.size)
        assertNull(table.rows[0].lineNo)
        assertNull(table.rows[1].lineNo)
    }

    @Test
    fun `有源标记 true 1 yes y 判有源其余一律兜底`() {
        val table = parse(
            "SOLAR_ECLIPSE\t书\t篇\t1\t句\ttrue\t",
            "SOLAR_ECLIPSE\t书\t篇\t2\t句\t1\t",
            "SOLAR_ECLIPSE\t书\t篇\t3\t句\tyes\t",
            "SOLAR_ECLIPSE\t书\t篇\t4\t句\ty\t",
            "SOLAR_ECLIPSE\t书\t篇\t5\t句\tTRUE\t",
            "LUNAR_ECLIPSE\t书\t篇\t6\t句\tfalse\t",
            "LUNAR_ECLIPSE\t书\t篇\t7\t句\t\t",
        )
        assertEquals(7, table.rows.size)
        assertEquals(5, table.rows.count { it.sourceResolved })
        assertEquals(2, table.rows.count { !it.sourceResolved })
    }
}
