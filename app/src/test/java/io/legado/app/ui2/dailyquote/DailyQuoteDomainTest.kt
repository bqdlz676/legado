package io.legado.app.ui2.dailyquote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 每日一句纯领域规则单测：清单解析兜底、按日取句与序号回退。
 * 不触 Android 接缝，纯 JVM 可跑。
 */
class DailyQuoteDomainTest {

    private fun quote(day: String, text: String) = DailyQuote(
        day = day,
        text = text,
        source = "《测试》",
        author = "",
    )

    @Test
    fun `parse blank json returns empty list`() {
        assertTrue(parseDailyQuotes(null).isEmpty())
        assertTrue(parseDailyQuotes("").isEmpty())
        assertTrue(parseDailyQuotes("   ").isEmpty())
    }

    @Test
    fun `parse malformed json returns empty list without throwing`() {
        assertTrue(parseDailyQuotes("not a json").isEmpty())
        assertTrue(parseDailyQuotes("{\"day\":").isEmpty())
        assertTrue(parseDailyQuotes("{\"a\":1}").isEmpty())
    }

    @Test
    fun `parse valid json keeps fields`() {
        val json = """
            [{"day":"01-01","text":"元亨利贞","source":"《周易·乾卦》","author":""}]
        """.trimIndent()
        val result = parseDailyQuotes(json)
        assertEquals(1, result.size)
        val item = result.first()
        assertEquals("01-01", item.day)
        assertEquals("元亨利贞", item.text)
        assertEquals("《周易·乾卦》", item.source)
    }

    @Test
    fun `parse drops members with blank text`() {
        val json = """
            [{"day":"01-01","text":"有句","source":"s","author":""},
             {"day":"01-02","text":"  ","source":"s","author":""}]
        """.trimIndent()
        val result = parseDailyQuotes(json)
        assertEquals(1, result.size)
        assertEquals("01-01", result.first().day)
    }

    @Test
    fun `pick exact day match wins`() {
        val quotes = listOf(quote("01-01", "甲"), quote("01-02", "乙"))
        assertEquals("乙", pickQuote(quotes, "01-02", 2)?.text)
    }

    @Test
    fun `pick missing day falls back by day of year modulo size`() {
        val quotes = listOf(quote("01-01", "甲"), quote("01-02", "乙"), quote("01-03", "丙"))
        assertEquals("甲", pickQuote(quotes, "02-01", 1)?.text)
        assertEquals("乙", pickQuote(quotes, "02-01", 2)?.text)
        assertEquals("丙", pickQuote(quotes, "02-01", 3)?.text)
        assertEquals("甲", pickQuote(quotes, "02-01", 4)?.text)
    }

    @Test
    fun `pick empty list returns null`() {
        assertNull(pickQuote(emptyList(), "01-01", 1))
    }
}
