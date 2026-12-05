package io.legado.app.core.a2.number2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * number2 三件（ChineseNumeral / Model / NumberStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：中文小写 / 大写 / 繁体 / 阿拉伯分体例解析；尾部量词
 * 剥离；章节序号缺「第」记推定；区间上下界校验，反转与多分隔符判非法；失败给 null
 * 不用 0 兜底；统计分项对账。
 */
class Number2Test {

    /** 正常：中文小写「二十五」解析为 25。 */
    @Test
    fun lowerChineseTwentyFive() {
        val result = ChineseNumeral.parse("二十五")
        assertEquals(25L, result.value)
        assertEquals(NumeralCase2.LOWER, result.numeralCase)
    }

    /** 正常：单「十」按 10 计，不缺省为 1。 */
    @Test
    fun bareTenIsTen() {
        assertEquals(10L, ChineseNumeral.parse("十").value)
    }

    /** 正常：含零的「一百零八」解析为 108。 */
    @Test
    fun oneHundredEight() {
        assertEquals(108L, ChineseNumeral.parse("一百零八").value)
    }

    /** 正常：阿拉伯数字串解析为 Long，体例记 DIGIT。 */
    @Test
    fun arabicDigitsParseAsLong() {
        val result = ChineseNumeral.parse("42")
        assertEquals(42L, result.value)
        assertEquals(NumeralCase2.DIGIT, result.numeralCase)
    }

    /** 正常：大写「叁」解析为 3，体例记 UPPER。 */
    @Test
    fun upperDigitSan() {
        val result = ChineseNumeral.parse("叁")
        assertEquals(3L, result.value)
        assertEquals(NumeralCase2.UPPER, result.numeralCase)
    }

    /** 正常：尾部量词剥离并留痕，数值不受量词影响。 */
    @Test
    fun trailingUnitIsSplit() {
        val result = ChineseNumeral.parse("三章")
        assertEquals(3L, result.value)
        assertEquals("章", result.unit)
    }

    /** 正常：带「第」的章节序号解析为 PLAIN。 */
    @Test
    fun chapterOrdinalWithPrefix() {
        val result = ChineseNumeral.chapterOrdinal("第一章")
        assertEquals(1L, result.value)
        assertEquals("章", result.unit)
        assertEquals(Mark2.PLAIN, result.mark)
    }

    /** 边界：缺「第」字的章节序号记推定态。 */
    @Test
    fun chapterOrdinalWithoutPrefixIsAssumed() {
        val result = ChineseNumeral.chapterOrdinal("三回")
        assertEquals(3L, result.value)
        assertEquals("回", result.unit)
        assertEquals(Mark2.ASSUMED, result.mark)
    }

    /** 正常：中文区间「三到五」上下界分别落位。 */
    @Test
    fun chineseRangeLowHigh() {
        val range = ChineseNumeral.parseRange("三到五")
        assertEquals(3L, range.low)
        assertEquals(5L, range.high)
        assertTrue(!range.invalid)
    }

    /** 正常：阿拉伯区间「1-10」解析为 1..10。 */
    @Test
    fun digitRangeLowHigh() {
        val range = ChineseNumeral.parseRange("1-10")
        assertEquals(1L, range.low)
        assertEquals(10L, range.high)
    }

    /** 边界：单值区间上下界相等。 */
    @Test
    fun singleValueRangeIsPointInterval() {
        val range = ChineseNumeral.parseRange("二十")
        assertEquals(20L, range.low)
        assertEquals(20L, range.high)
    }

    /** 正常：万级单位「一万二千」解析为 12000。 */
    @Test
    fun wanScaleNumber() {
        assertEquals(12000L, ChineseNumeral.parse("一万二千").value)
    }

    /** 边界：繁体万「壹萬」解析为 10000，体例记 TRADITIONAL。 */
    @Test
    fun traditionalWanScale() {
        val result = ChineseNumeral.parse("壹萬")
        assertEquals(10000L, result.value)
        assertEquals(NumeralCase2.TRADITIONAL, result.numeralCase)
    }

    /** 非法：区间下界大于上界，标记 CLAMPED 且 invalid。 */
    @Test
    fun reversedRangeIsClampedAndInvalid() {
        val range = ChineseNumeral.parseRange("十到三")
        assertEquals(10L, range.low)
        assertEquals(3L, range.high)
        assertEquals(Mark2.CLAMPED, range.mark)
        assertTrue(range.invalid)
    }

    /** 非法：纯符号串解析失败给 null；空串与多分隔符区间判非法。 */
    @Test
    fun garbageAndEmptyAreInvalid() {
        val garbage = ChineseNumeral.parse("abc")
        assertNull(garbage.value)
        assertEquals(Mark2.INVALID, garbage.mark)

        val empty = ChineseNumeral.parse("")
        assertTrue(empty.value == null)
        assertTrue(ChineseNumeral.parseRange("").invalid)
        assertTrue(ChineseNumeral.parseRange("1-3-5").invalid)

        // 累加器承接单值与区间两条支路，非法 / 钳制 / 成功分项对账。
        val recorder = NumberStats2Recorder()
        recorder.recordParse(garbage)
        recorder.recordParse(ChineseNumeral.parse("三章"))
        recorder.recordRange(ChineseNumeral.parseRange("十到三"))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(1, stats.parsedCount)
        assertEquals(2, stats.invalidCount)
        assertEquals(1, stats.lowerCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.rangeCount)
    }
}
