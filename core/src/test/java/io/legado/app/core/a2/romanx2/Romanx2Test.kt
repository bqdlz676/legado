package io.legado.app.core.a2.romanx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * romanx2 四件（Model / RomanxRules2 / RomanxCore2 / RomanxStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：标准减法形互转；范围 1..3999；小写 / 首尾空白推定；
 * 越界上界钳制；空串、非法字符、非规范减法形判 INVALID；统计分项对账。
 * 本包与 W368 落盘的 roman2 并存，互不 import。
 */
class Romanx2Test {

    /** 正例：1994 → MCMXCIV（M + CM + XC + IV）。 */
    @Test
    fun toRoman1994() {
        val out = RomanxCore2.toRoman(1994)
        assertEquals("MCMXCIV", out.text)
        assertEquals(1994, out.value)
        assertEquals(RomanxMark2.PLAIN, out.mark)
    }

    /** 正例：58 → LVIII（累加形，无减法对）。 */
    @Test
    fun toRoman58() {
        val out = RomanxCore2.toRoman(58)
        assertEquals("LVIII", out.text)
        assertEquals(58, out.value)
    }

    /** 边界：上界 3999 → MMMCMXCIX。 */
    @Test
    fun toRoman3999UpperBound() {
        val out = RomanxCore2.toRoman(3999)
        assertEquals("MMMCMXCIX", out.text)
        assertEquals(3999, out.value)
        assertEquals(RomanxMark2.PLAIN, out.mark)
    }

    /** 边界：下界 1 → I。 */
    @Test
    fun toRoman1LowerBound() {
        val out = RomanxCore2.toRoman(1)
        assertEquals("I", out.text)
        assertEquals(1, out.value)
    }

    /** 正例：XII 解析为 12，规范大写记 PLAIN。 */
    @Test
    fun parseXII() {
        val out = RomanxCore2.parse("XII")
        assertEquals(12, out.value)
        assertEquals("XII", out.text)
        assertEquals(RomanxMark2.PLAIN, out.mark)
    }

    /** 正例：MCMLXXXIV 解析为 1984。 */
    @Test
    fun parseMCMLXXXIV() {
        val out = RomanxCore2.parse("MCMLXXXIV")
        assertEquals(1984, out.value)
    }

    /** 推定：小写原文按不区分大小写接受，标 ASSUMED，回执留规范大写形。 */
    @Test
    fun parseLowercaseIsAssumed() {
        val out = RomanxCore2.parse("xii")
        assertEquals(12, out.value)
        assertEquals("XII", out.text)
        assertEquals(RomanxMark2.ASSUMED, out.mark)
    }

    /** 正例：生成串必须能解析回原数，往返一致。 */
    @Test
    fun roundTripConsistent() {
        val built = RomanxCore2.toRoman(1666)
        assertEquals("MDCLXVI", built.text)
        assertEquals(1666, RomanxCore2.parse(built.text!!).value)
    }

    /** 正例：减法对 IV = 4。 */
    @Test
    fun parseSubtractiveIV() {
        val out = RomanxCore2.parse("IV")
        assertEquals(4, out.value)
    }

    /** 正例：CMXC = 900 + 90 = 990。 */
    @Test
    fun parseSubtractiveCMXC() {
        val out = RomanxCore2.parse("CMXC")
        assertEquals(990, out.value)
    }

    /** 边界：六组减法对整数转罗马全部落位。 */
    @Test
    fun toRomanSubtractiveEdges() {
        assertEquals("IV", RomanxCore2.toRoman(4).text)
        assertEquals("IX", RomanxCore2.toRoman(9).text)
        assertEquals("XL", RomanxCore2.toRoman(40).text)
        assertEquals("XC", RomanxCore2.toRoman(90).text)
        assertEquals("CD", RomanxCore2.toRoman(400).text)
        assertEquals("CM", RomanxCore2.toRoman(900).text)
    }

    /** 边界：MMM = 3000，千位累加上限。 */
    @Test
    fun parseMMMThousandBound() {
        val out = RomanxCore2.parse("MMM")
        assertEquals(3000, out.value)
    }

    /** 非法：空串与纯空白判 EMPTY。 */
    @Test
    fun emptyAndBlankInvalid() {
        val empty = RomanxCore2.parse("")
        assertTrue(empty.value == null)
        assertEquals(RomanxMark2.INVALID, empty.mark)
        assertEquals(RomanxIssueKind2.EMPTY, empty.issue?.kind)

        val blank = RomanxCore2.parse("   ")
        assertEquals(RomanxMark2.INVALID, blank.mark)
        assertEquals(RomanxIssueKind2.EMPTY, blank.issue?.kind)
    }

    /** 非法：非法字符、非规范减法形（VX 减位、IIII 连写超三次）均判 INVALID。 */
    @Test
    fun illegalFormsInvalid() {
        val letter = RomanxCore2.parse("ABC")
        assertEquals(RomanxMark2.INVALID, letter.mark)
        assertEquals(RomanxIssueKind2.ILLEGAL_CHAR, letter.issue?.kind)

        val badSubtract = RomanxCore2.parse("VX")
        assertEquals(RomanxMark2.INVALID, badSubtract.mark)
        assertEquals(RomanxIssueKind2.BAD_SUBTRACT, badSubtract.issue?.kind)

        val repeated = RomanxCore2.parse("IIII")
        assertEquals(RomanxMark2.INVALID, repeated.mark)
        assertEquals(RomanxIssueKind2.BAD_SUBTRACT, repeated.issue?.kind)

        assertTrue(!RomanxCore2.isValid("VX"))
    }

    /** 非法 / 钳制：≤0 判非法；>3999 钳制到 3999；累加器分项对账。 */
    @Test
    fun zeroNegOverflowAndStats() {
        val zero = RomanxCore2.toRoman(0)
        assertEquals(RomanxMark2.INVALID, zero.mark)
        assertEquals(RomanxIssueKind2.ZERO_OR_NEG, zero.issue?.kind)
        assertNull(zero.value)

        val neg = RomanxCore2.toRoman(-7)
        assertEquals(RomanxMark2.INVALID, neg.mark)

        val over = RomanxCore2.toRoman(4000)
        assertEquals(RomanxMark2.CLAMPED, over.mark)
        assertEquals(3999, over.value)
        assertEquals("MMMCMXCIX", over.text)

        val recorder = RomanxStats2Recorder()
        recorder.recordConvert(zero)
        recorder.recordConvert(over)
        recorder.recordParse(RomanxCore2.parse("XII"))
        recorder.recordParse(RomanxCore2.parse("VX"))
        val stats = recorder.snapshot()
        assertEquals(4, stats.rounds)
        assertEquals(1, stats.convertedCount)
        assertEquals(1, stats.parsedCount)
        assertEquals(1, stats.plainCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(2, stats.invalidCount)
        assertEquals(0, RomanxStats2.Empty.assumedCount)
    }
}
