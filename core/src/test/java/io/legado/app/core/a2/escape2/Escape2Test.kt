package io.legado.app.core.a2.escape2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * escape2 三件（Escaper2 / Model / EscapeStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：命名字体 / 数字实体 / 百分号 UTF-8 组 / 反斜杠与
 * \\uXXXX 还原；未识别序列原文留痕并记 ASSUMED；非法字节组落替换符记 CLAMPED；
 * 空串记 INVALID；编码支路回源比对；统计分项对账。
 */
class Escape2Test {

    /** 正常：命名字体 &amp; 还原为 &，体例 HTML_ENTITY。 */
    @Test
    fun htmlNamedAmp() {
        val report = Escaper2.decodeAll("&amp;")
        assertEquals("&", report.decoded)
        assertEquals(EscapeKind2.HTML_ENTITY, report.tokens[0].kind)
        assertEquals(EscapeMark2.PLAIN, report.mark)
    }

    /** 正常：&lt; &gt; 还原为 < >，串回源比对 "<b>"。 */
    @Test
    fun htmlNamedLtGt() {
        val report = Escaper2.decodeAll("&lt;b&gt;")
        assertEquals("<b>", report.decoded)
        assertEquals(2, report.tokens.size)
    }

    /** 正常：十进制数字实体 &#65; 还原为 A（码点 65）。 */
    @Test
    fun htmlNumericDecimal() {
        val report = Escaper2.decodeAll("&#65;")
        assertEquals("A", report.decoded)
        assertEquals(65, report.tokens[0].decoded.codePointAt(0))
    }

    /** 正常：十六进制数字实体 &#x41; 还原为 A。 */
    @Test
    fun htmlNumericHex() {
        val report = Escaper2.decodeAll("&#x41;")
        assertEquals("A", report.decoded)
    }

    /** 非法：未知名实体 &foo; 原文保留，序列留痕，记 ASSUMED。 */
    @Test
    fun htmlUnknownEntityInvalid() {
        val report = Escaper2.decodeAll("&foo;")
        assertEquals("&foo;", report.decoded)
        assertTrue(report.invalidSequences.contains("&foo;"))
        assertEquals(EscapeMark2.ASSUMED, report.mark)
    }

    /** 非法：百分号后不足两位，截断序列 %2 留痕，原文保留。 */
    @Test
    fun percentTruncatedInvalid() {
        val report = Escaper2.decodeAll("a%2")
        assertEquals("a%2", report.decoded)
        assertTrue(report.invalidSequences.contains("%2"))
        assertEquals(EscapeMark2.ASSUMED, report.mark)
    }

    /** 非法：百分号后非十六进制 %ZZ 留痕。 */
    @Test
    fun percentBadHexInvalid() {
        val report = Escaper2.decodeAll("%ZZ")
        assertEquals("%ZZ", report.decoded)
        assertTrue(report.invalidSequences.contains("%ZZ"))
    }

    /** 正常：%20 还原为空格。 */
    @Test
    fun percentValidSpace() {
        val report = Escaper2.decodeAll("a%20b")
        assertEquals("a b", report.decoded)
        assertEquals(EscapeKind2.PERCENT, report.tokens[0].kind)
    }

    /** 正常：%E4%B8%AD 按 UTF-8 三字节组还原为「中」（码点 0x4E2D）。 */
    @Test
    fun percentUtf8Chinese() {
        val report = Escaper2.decodeAll("%E4%B8%AD")
        assertEquals("中", report.decoded)
        assertEquals(0x4E2D, report.decoded.codePointAt(0))
    }

    /** 正常：反斜杠转义 \\n / \\\\ / \\\" 分别还原换行 / 反斜杠 / 双引号。 */
    @Test
    fun backslashEscapes() {
        assertEquals("\n", Escaper2.decodeAll("\\n").decoded)
        assertEquals("\\", Escaper2.decodeAll("\\\\").decoded)
        assertEquals("\"", Escaper2.decodeAll("\\\"").decoded)
    }

    /** 正常：\\u4E2D 反斜杠 Unicode 转义还原为「中」。 */
    @Test
    fun backslashUnicode() {
        val report = Escaper2.decodeAll("\\u4E2D")
        assertEquals("中", report.decoded)
        assertEquals(EscapeKind2.BACKSLASH, report.tokens[0].kind)
    }

    /** 正常：HTML 编码支路把 < & 转成实体串。 */
    @Test
    fun htmlEncode() {
        assertEquals("&lt;", Escaper2.encodeHtml("<"))
        assertEquals("&amp;", Escaper2.encodeHtml("&"))
    }

    /** 正常：百分号编码支路把「中」编为 %E4%B8%AD（大写十六进制）。 */
    @Test
    fun percentEncodeChinese() {
        assertEquals("%E4%B8%AD", Escaper2.encodePercent("中"))
    }

    /** 非法：空串无可解码内容，回执记 INVALID。 */
    @Test
    fun emptyInvalid() {
        val report = Escaper2.decodeAll("")
        assertEquals("", report.decoded)
        assertEquals(EscapeMark2.INVALID, report.mark)
    }

    /** 边界：累加器体例分项 / 非法序列 / 三态分桶对账；Empty 基线等值。 */
    @Test
    fun snapshotRecorderAndEmpty() {
        val recorder = EscapeStats2Recorder()
        recorder.recordReport(Escaper2.decodeAll("&amp;"))
        recorder.recordReport(Escaper2.decodeAll("&foo;"))
        recorder.recordReport(Escaper2.decodeAll(""))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(1, stats.substitutionCount)
        assertEquals(1, stats.entityCount)
        assertEquals(1, stats.invalidSequenceCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(EscapeStats2.Empty, EscapeStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0))
    }
}
