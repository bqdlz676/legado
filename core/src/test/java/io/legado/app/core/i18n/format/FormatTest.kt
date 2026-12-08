package io.legado.app.core.i18n.format

import io.legado.app.core.i18n.format.PluralSelector.PluralResult
import io.legado.app.core.i18n.format.PluralSelector.PluralResult.MissingForms
import io.legado.app.core.i18n.format.PluralSelector.PluralResult.Selected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChineseNumberFormatter] / [QuantityPhrase] / [CompactNumberFormatter] / [PluralSelector] 单测。
 * 纯 JVM，只用 org.junit；覆盖中文读数、量词拼接、短单位 / 分组、复数类别与边界兜底。
 */
class FormatTest {

    /** 1. 个位数读数：3 → 三。 */
    @Test
    fun chineseThree() {
        assertEquals("三", ChineseNumberFormatter.format(3).text)
    }

    /** 2. 十几读数：12 → 十二（口语收口不带「一」）。 */
    @Test
    fun chineseTwelve() {
        assertEquals("十二", ChineseNumberFormatter.format(12).text)
    }

    /** 3. 整十口语：10 → 十，不作「一十」。 */
    @Test
    fun chineseTen() {
        assertEquals("十", ChineseNumberFormatter.format(10).text)
    }

    /** 4. 二十读数：20 → 二十。 */
    @Test
    fun chineseTwenty() {
        assertEquals("二十", ChineseNumberFormatter.format(20).text)
    }

    /** 5. 中间空位补零：105 → 一百零五。 */
    @Test
    fun chineseHundredFive() {
        assertEquals("一百零五", ChineseNumberFormatter.format(105).text)
    }

    /** 6. 十位空位补零：1001 → 一千零一。 */
    @Test
    fun chineseThousandOne() {
        assertEquals("一千零一", ChineseNumberFormatter.format(1001).text)
    }

    /** 7. 负数不在读数口径，保留阿拉伯数字并标 NEGATIVE。 */
    @Test
    fun chineseNegativeKept() {
        val result = ChineseNumberFormatter.format(-5)
        assertEquals(ChineseNumberFormatter.Mark.NEGATIVE, result.mark)
        assertEquals("-5", result.text)
    }

    /** 8. 超 9999 保留阿拉伯数字并标 RANGE_CLAMP。 */
    @Test
    fun chineseOverRangeKept() {
        val result = ChineseNumberFormatter.format(10000)
        assertEquals(ChineseNumberFormatter.Mark.RANGE_CLAMP, result.mark)
        assertEquals("10000", result.text)
    }

    /** 9. 中文量词拼接：3 章 → 三章。 */
    @Test
    fun phraseThreeChapter() {
        assertEquals("三章", QuantityPhrase.phrase(3, "章", "zh").text)
    }

    /** 10. 中文量词拼接：12 章 → 十二章。 */
    @Test
    fun phraseTwelveChapter() {
        assertEquals("十二章", QuantityPhrase.phrase(12, "章", "zh").text)
    }

    /** 11. 量词缺失只出数字，标 MISSING_MEASURE，不拼空后缀。 */
    @Test
    fun phraseMissingMeasure() {
        val result = QuantityPhrase.phrase(3, "", "zh")
        assertEquals(QuantityPhrase.Mark.MISSING_MEASURE, result.mark)
        assertEquals("三", result.text)
    }

    /** 12. 中文短单位：12000 → 1.2万。 */
    @Test
    fun compactWan() {
        assertEquals("1.2万", CompactNumberFormatter.formatCompact(12000, "zh").text)
    }

    /** 13. 中文短单位：1 亿整 → 1亿（去尾零）。 */
    @Test
    fun compactYi() {
        assertEquals("1亿", CompactNumberFormatter.formatCompact(100_000_000, "zh").text)
    }

    /** 14. 千分位分组：1234567 → 1,234,567。 */
    @Test
    fun grouped() {
        assertEquals("1,234,567", CompactNumberFormatter.formatGrouped(1_234_567))
    }

    /** 15. 英文复数：count=1 落 ONE 形式。 */
    @Test
    fun pluralEnOne() {
        val forms = PluralSelector.PluralForms(one = "1 chapter", other = "{count} chapters")
        val result = PluralSelector.select(1, forms, "en")
        assertTrue(result is Selected)
        assertEquals(PluralSelector.Category.ONE, (result as Selected).category)
    }

    /** 16. 英文复数：count=2 落 OTHER 形式。 */
    @Test
    fun pluralEnOther() {
        val forms = PluralSelector.PluralForms(one = "1 chapter", other = "{count} chapters")
        val result = PluralSelector.select(2, forms, "en")
        assertEquals(PluralSelector.Category.OTHER, (result as Selected).category)
    }

    /** 17. 中文无屈折复数：count=1 也恒落 OTHER。 */
    @Test
    fun pluralZhAlwaysOther() {
        val forms = PluralSelector.PluralForms(other = "{count} 章")
        val result = PluralSelector.select(1, forms, "zh")
        assertTrue(result is Selected)
        assertEquals(PluralSelector.Category.OTHER, (result as Selected).category)
    }

    /** 18. 形式表全缺落 MissingForms，首选类别留痕 ONE。 */
    @Test
    fun pluralMissingForms() {
        val result = PluralSelector.select(1, PluralSelector.PluralForms(), "en")
        assertTrue(result is MissingForms)
        assertEquals(PluralSelector.Category.ONE, (result as MissingForms).category)
    }

    /** 19. 负数数量落 InvalidCount，不抛异常。 */
    @Test
    fun pluralNegativeInvalid() {
        val result = PluralSelector.select(-1, PluralSelector.PluralForms(other = "x"), "en")
        assertTrue(result is PluralResult.InvalidCount)
    }
}
