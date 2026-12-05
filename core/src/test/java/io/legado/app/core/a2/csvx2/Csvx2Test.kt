package io.legado.app.core.a2.csvx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * csvx2 三件（CsvSplit / CsvQuote / CsvStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件口径：引号内逗号不切、成对双引号还原；未闭合引号标 unclosed 保留
 * 已读部分；空行标 emptyLine 不进字段口径；含逗号引号换行才包裹，内部引号翻倍；
 * null 字段判 invalid；统计分项计数与平均字段数对账。每条用例标注「改坏哪条规则
 * 会让它红」。
 */
class Csvx2Test {

    /** 正常：三个普通字段按逗号切分，保序。 */
    @Test
    fun plainFieldsSplitByComma() {
        val r = CsvSplit.splitLine("甲,乙,丙")
        assertFalse(r.unclosed)
        assertFalse(r.emptyLine)
        assertEquals(listOf("甲", "乙", "丙"), r.fields)
    }

    /** 正常：引号内逗号不参与切分，整段逗号留在字段里。 */
    @Test
    fun commaInsideQuoteKeptWhole() {
        val r = CsvSplit.splitLine("姓名,\"赵,钱\",年龄")
        assertFalse(r.unclosed)
        assertEquals(listOf("姓名", "赵,钱", "年龄"), r.fields)
    }

    /** 正常：成对双引号还原为单个引号。 */
    @Test
    fun doubledQuoteUnescapesToOne() {
        val r = CsvSplit.splitLine("\"说\"\"你好\"\",三")
        // 行尾游离引号按 KDoc「行尾仍处于引号内」打 unclosed。
        assertTrue(r.unclosed)
        assertEquals(listOf("说\"你好\"", "三"), r.fields)
    }

    /** 边界：行尾引号未闭合，标 unclosed，已读部分照留。 */
    @Test
    fun unclosedQuoteKeepsReadPart() {
        val r = CsvSplit.splitLine("甲,\"乙丙")
        assertTrue(r.unclosed)
        assertEquals(listOf("甲", "乙丙"), r.fields)
    }

    /** 边界：整行空白标 emptyLine，字段为空。 */
    @Test
    fun blankLineIsEmptyLine() {
        val r = CsvSplit.splitLine("   ")
        assertTrue(r.emptyLine)
        assertTrue(r.fields.isEmpty())
        assertFalse(r.unclosed)
    }

    /** 非法：null 输入判 emptyLine，不抛异常。 */
    @Test
    fun nullLineIsEmptyLine() {
        val r = CsvSplit.splitLine(null)
        assertTrue(r.emptyLine)
        assertTrue(r.fields.isEmpty())
    }

    /** 正常：整段文本按换行拆行，行尾回车去掉。 */
    @Test
    fun splitTextHandlesCrLf() {
        val rows = CsvSplit.splitText("a,b\r\nc,d")
        assertEquals(2, rows.size)
        assertEquals(listOf("a", "b"), rows[0].fields)
        assertEquals(listOf("c", "d"), rows[1].fields)
    }

    /** 正常：无特殊字符的字段裸写，不加引号。 */
    @Test
    fun plainFieldNotQuoted() {
        val f = CsvQuote.escape("甲乙丙")
        assertFalse(f.invalid)
        assertFalse(f.quoted)
        assertEquals("甲乙丙", f.escaped)
    }

    /** 正常：含逗号字段被引号包裹。 */
    @Test
    fun commaFieldGetsQuoted() {
        val f = CsvQuote.escape("赵,钱")
        assertTrue(f.quoted)
        assertEquals("\"赵,钱\"", f.escaped)
    }

    /** 正常：内部引号翻倍后再包裹。 */
    @Test
    fun internalQuoteDoubled() {
        val f = CsvQuote.escape("说\"你好\"")
        assertTrue(f.quoted)
        assertEquals("\"说\"\"你好\"\"\"", f.escaped)
    }

    /** 边界：含换行字段被引号包裹，避免断行。 */
    @Test
    fun newlineFieldGetsQuoted() {
        val f = CsvQuote.escape("甲\n乙")
        assertTrue(f.quoted)
        assertEquals("\"甲\n乙\"", f.escaped)
    }

    /** 非法：null 字段判 invalid，返空串不抛异常。 */
    @Test
    fun nullFieldIsInvalid() {
        val f = CsvQuote.escape(null)
        assertTrue(f.invalid)
        assertEquals("", f.escaped)
    }

    /** 对账：解析行 / unclosed / emptyLine 分项入账，均值按解析行摊。 */
    @Test
    fun statsCountLinesAndAverageFields() {
        val recorder = CsvStatsRecorder()
        recorder.record(CsvSplit.splitLine("a,b"))
        recorder.record(CsvSplit.splitLine("x,\"未闭合"))
        recorder.record(CsvSplit.splitLine(""))
        val s = recorder.snapshot()
        assertEquals(2L, s.lineCount)
        assertEquals(1L, s.unclosedCount)
        assertEquals(1L, s.emptyLineCount)
        assertEquals(2.0, s.avgFieldCount, 1e-9)
    }

    /** 对账：invalid 转义单独入账，不计字段口径；空基线归零不除零。 */
    @Test
    fun invalidFieldCountedSeparately() {
        val recorder = CsvStatsRecorder()
        recorder.record(CsvQuote.escape(null))
        recorder.record(CsvQuote.escape("正常"))
        val s = recorder.snapshot()
        assertEquals(1L, s.invalidCount)
        assertEquals(0.0, s.avgFieldCount, 1e-9)
        assertEquals(0L, CsvStats.Empty.invalidCount)
    }
}
