package io.legado.app.core.a2.sci2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sci2 四件（Model / SciRules2 / SciCore2 / SciStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：`d.dddE±n` 互转；有效位舍入；小写 e / 空白 / 裸数推定；
 * 超有限范围钳制到 ±MAX_VALUE；空串、非法字符、指数残缺判 INVALID；负零符号保留；
 * 统计分项对账。
 */
class Sci2Test {

    /** 正例：3.14E+2 → 尾数 3.14、指数 2、值 314.0，规范大写形 PLAIN。 */
    @Test
    fun parsePlainMantissaExponent() {
        val out = SciCore2.parse("3.14E+2")
        assertEquals(3.14, out.mantissa, 1e-9)
        assertEquals(2, out.exponent)
        assertEquals(1, out.sign)
        assertEquals("3.14E+2", out.text)
        assertEquals(SciMark2.PLAIN, out.mark)
    }

    /** 推定：小写 e 按不区分大小写接受，标 ASSUMED，回执留规范大写形。 */
    @Test
    fun parseLowercaseEIsAssumed() {
        val out = SciCore2.parse("3.14e2")
        assertEquals(3.14, out.mantissa, 1e-9)
        assertEquals(2, out.exponent)
        assertEquals("3.14E+2", out.text)
        assertEquals(SciMark2.ASSUMED, out.mark)
    }

    /** 推定：首尾空白推定剥离，标 ASSUMED。 */
    @Test
    fun parseSurroundingWhitespaceAssumed() {
        val out = SciCore2.parse("  2.5E+1  ")
        assertEquals(2.5, out.mantissa, 1e-9)
        assertEquals(1, out.exponent)
        assertEquals("2.5E+1", out.text)
        assertEquals(SciMark2.ASSUMED, out.mark)
    }

    /** 正例：负尾数 -6.02E+23，符号位 -1，尾数 -6.02、指数 23。 */
    @Test
    fun parseNegativeMantissa() {
        val out = SciCore2.parse("-6.02E+23")
        assertEquals(-1, out.sign)
        assertEquals(-6.02, out.mantissa, 1e-9)
        assertEquals(23, out.exponent)
    }

    /** 正例：显式正号 +1.5E0，符号位 +1，指数 0。 */
    @Test
    fun parsePositivePlusSign() {
        val out = SciCore2.parse("+1.5E0")
        assertEquals(1, out.sign)
        assertEquals(1.5, out.mantissa, 1e-9)
        assertEquals(0, out.exponent)
        assertEquals(SciMark2.PLAIN, out.mark)
    }

    /** 边界：负零 -0.0E+0 保留负号，sign = -1，规范形 -0.0E+0。 */
    @Test
    fun parseNegativeZeroKept() {
        val out = SciCore2.parse("-0.0E+0")
        assertEquals(-1, out.sign)
        assertEquals("-0.0E+0", out.text)
        assertEquals(0, out.exponent)
    }

    /** 正例：314.0 按 3 位有效位生成 3.14E+2。 */
    @Test
    fun formatPlainNormalize() {
        val out = SciCore2.format(314.0, 3)
        assertEquals("3.14E+2", out.text)
        assertEquals(3.14, out.mantissa, 1e-9)
        assertEquals(2, out.exponent)
        assertEquals(1, out.sign)
    }

    /** 正例：0.000123 归一到 1.23E-4。 */
    @Test
    fun formatSmallNormalize() {
        val out = SciCore2.format(0.000123, 3)
        assertEquals("1.23E-4", out.text)
        assertEquals(1.23, out.mantissa, 1e-9)
        assertEquals(-4, out.exponent)
    }

    /** 边界：3.14159 定标 3 位有效位舍入为 3.14。 */
    @Test
    fun parseSignificantDigitsRounding() {
        val out = SciCore2.parse("3.14159E+0", sigDigits = 3)
        assertEquals(3.14, out.mantissa, 1e-9)
        assertEquals(0, out.exponent)
    }

    /** 正例：整数尾数 5E3 → 尾数 5.0、指数 3、值 5000。 */
    @Test
    fun parseIntegerMantissa() {
        val out = SciCore2.parse("5E3")
        assertEquals(5.0, out.mantissa, 1e-9)
        assertEquals(3, out.exponent)
        assertEquals("5.0E+3", out.text)
        assertEquals(SciMark2.PLAIN, out.mark)
    }

    /** 推定：裸十进制 12.5 无指数段，按指数 0 推定，归一为 1.25E+1。 */
    @Test
    fun parseBareDecimalAssumed() {
        val out = SciCore2.parse("12.5")
        assertEquals(1.25, out.mantissa, 1e-9)
        assertEquals(1, out.exponent)
        assertEquals("1.25E+1", out.text)
        assertEquals(SciMark2.ASSUMED, out.mark)
    }

    /** 钳制：9.9E999 超出 Double 有限范围，钳制到 +MAX_VALUE，标 CLAMPED。 */
    @Test
    fun parseOverflowClamped() {
        val out = SciCore2.parse("9.9E999")
        assertEquals(SciMark2.CLAMPED, out.mark)
        assertEquals(Double.MAX_VALUE, out.mantissa, 1e-9)
        assertEquals(1, out.sign)
        assertEquals(SciIssueKind2.OUT_OF_RANGE, out.issue?.kind)
    }

    /** 非法：空串与纯空白判 EMPTY。 */
    @Test
    fun emptyBlankInvalid() {
        val empty = SciCore2.parse("")
        assertTrue(empty.mantissa == null)
        assertEquals(SciMark2.INVALID, empty.mark)
        assertEquals(SciIssueKind2.EMPTY, empty.issue?.kind)

        val blank = SciCore2.parse("   ")
        assertEquals(SciMark2.INVALID, blank.mark)
        assertEquals(SciIssueKind2.EMPTY, blank.issue?.kind)
    }

    /** 非法：非法字符、指数残缺、指数非数字、小数点重复均判 INVALID 并留痕。 */
    @Test
    fun illegalFormsInvalid() {
        val letter = SciCore2.parse("abc")
        assertEquals(SciMark2.INVALID, letter.mark)
        assertEquals(SciIssueKind2.ILLEGAL_CHAR, letter.issue?.kind)

        val bareExp = SciCore2.parse("3.14E")
        assertEquals(SciMark2.INVALID, bareExp.mark)
        assertEquals(SciIssueKind2.BAD_EXPONENT, bareExp.issue?.kind)

        val expLetters = SciCore2.parse("1.2E+xx")
        assertEquals(SciMark2.INVALID, expLetters.mark)
        assertEquals(SciIssueKind2.BAD_EXPONENT, expLetters.issue?.kind)

        val twoDots = SciCore2.parse("1.2.3E1")
        assertEquals(SciMark2.INVALID, twoDots.mark)
        assertEquals(SciIssueKind2.ILLEGAL_CHAR, twoDots.issue?.kind)

        assertTrue(!SciCore2.isValid("abc"))
    }

    /** 计数：累加器对账轮次 / 解析 / 生成与三态分桶；Empty 全零；生成→解析往返一致。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = SciStats2Recorder()
        val plain = SciCore2.parse("3.14E+2")
        val assumed = SciCore2.parse("3.14e2")
        val clamped = SciCore2.parse("9.9E999")
        val invalid = SciCore2.parse("")
        val formatted = SciCore2.format(314.0, 3)
        recorder.recordParse(plain)
        recorder.recordParse(assumed)
        recorder.recordParse(clamped)
        recorder.recordParse(invalid)
        recorder.recordFormat(formatted)

        val stats = recorder.snapshot()
        assertEquals(5, stats.rounds)
        assertEquals(4, stats.parseCount)
        assertEquals(1, stats.formatCount)
        assertEquals(1, stats.plainCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, SciStats2.Empty.assumedCount)

        val roundTrip = SciCore2.parse(formatted.text!!)
        assertEquals(314.0, roundTrip.mantissa!! * Math.pow(10.0, roundTrip.exponent!!.toDouble()), 1e-6)
        assertEquals(-1, invalid.issue!!.at)
    }
}
