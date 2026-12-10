package io.legado.app.core.a2.punct2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * punct2 三件（PunctNormalizer / Model / PunctStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：半角句读归全角；叠用叹问号压到两个；点号串压为省略号；
 * 段首缩进与不可见字符剥离清除；段内空白压成一个；换行保留；空串判非法；统计对账。
 */
class Punct2Test {

    /** 正常：半角逗号 / 叹号归全角，转换个数留痕。 */
    @Test
    fun halfWidthPunctuationConvertsToFullWidth() {
        val report = PunctNormalizer.normalize("你好,世界!")
        assertEquals("你好，世界！", report.normalized)
        assertEquals(2, report.fullWidthConverted)
        assertEquals(Mark2.ASSUMED, report.mark)
    }

    /** 正常：段首全角缩进被剥离，字符数留痕。 */
    @Test
    fun leadingIndentIsStripped() {
        val report = PunctNormalizer.normalize("　　开端")
        assertEquals("开端", report.normalized)
        assertEquals(2, report.leadingIndentStripped)
    }

    /** 正常：零宽符与 BOM 被清除，个数留痕。 */
    @Test
    fun invisibleCharsAreRemoved() {
        val report = PunctNormalizer.normalize("你\u200B好\uFEFF")
        assertEquals("你好", report.normalized)
        assertEquals(2, report.invisibleRemoved)
    }

    /** 正常：叠用叹号压到两个，记一次压缩段。 */
    @Test
    fun repeatedExclamationIsCappedToTwo() {
        val report = PunctNormalizer.normalize("哇！！！！")
        assertEquals("哇！！", report.normalized)
        assertEquals(1, report.collapsedRuns)
        assertEquals(Mark2.CLAMPED, report.mark)
    }

    /** 正常：三点省略号压为中文省略号。 */
    @Test
    fun dotRunBecomesEllipsis() {
        val report = PunctNormalizer.normalize("你好...")
        assertEquals("你好……", report.normalized)
        assertEquals(1, report.collapsedRuns)
    }

    /** 边界：段内连续空白压成一个，被去掉的空白字符数留痕。 */
    @Test
    fun interiorWhitespaceIsCompressed() {
        val report = PunctNormalizer.normalize("a  b   c")
        assertEquals("a b c", report.normalized)
        assertEquals(3, report.whitespaceCompressed)
    }

    /** 正常：无需规整的正文保持原样，标记 PLAIN。 */
    @Test
    fun plainTextIsUnchanged() {
        val report = PunctNormalizer.normalize("正文一段")
        assertEquals("正文一段", report.normalized)
        assertEquals(Mark2.PLAIN, report.mark)
        assertFalse(report.invalid)
    }

    /** 边界：夹在数字之间的小数点按小数点保留，不误转句号。 */
    @Test
    fun decimalPointBetweenDigitsIsKept() {
        val report = PunctNormalizer.normalize("价格3.5元")
        assertEquals("价格3.5元", report.normalized)
        assertEquals(0, report.fullWidthConverted)
    }

    /** 正常：半角圆括号成对归全角。 */
    @Test
    fun halfWidthParenthesesConvert() {
        val report = PunctNormalizer.normalize("(甲乙)")
        assertEquals("（甲乙）", report.normalized)
        assertEquals(2, report.fullWidthConverted)
    }

    /** 边界：Tab 与空格混排的段首缩进一并剥离。 */
    @Test
    fun mixedTabAndSpaceIndentStripped() {
        val report = PunctNormalizer.normalize("\t  x")
        assertEquals("x", report.normalized)
        assertEquals(3, report.leadingIndentStripped)
    }

    /** 边界：段落换行保留，行内叠空白被压缩。 */
    @Test
    fun newlinePreservedWhileInteriorSpacesCompressed() {
        val report = PunctNormalizer.normalize("行一\n行二  后")
        assertEquals("行一\n行二 后", report.normalized)
        assertEquals(1, report.whitespaceCompressed)
    }

    /** 边界：已是规范双省略号不再重复压缩。 */
    @Test
    fun canonicalEllipsisLeftAlone() {
        val report = PunctNormalizer.normalize("长路……")
        assertEquals("长路……", report.normalized)
        assertEquals(0, report.collapsedRuns)
    }

    /** 正常：累加器跨两段累计，转换与压缩分项对账。 */
    @Test
    fun recorderAccumulatesAcrossReports() {
        val recorder = PunctStats2Recorder()
        recorder.record(PunctNormalizer.normalize("你好,世界!"))
        recorder.record(PunctNormalizer.normalize("哇！！！！"))
        val stats = recorder.snapshot()
        assertEquals(2, stats.rounds)
        assertEquals(2, stats.convertedCount)
        assertEquals(1, stats.collapsedRunCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.assumedCount)
    }

    /** 非法：空串判非法，回执归一为空文本。 */
    @Test
    fun blankStringIsInvalid() {
        val report = PunctNormalizer.normalize("")
        assertTrue(report.invalid)
        assertEquals(Mark2.INVALID, report.mark)
        assertEquals("", report.normalized)
    }

    /** 非法：纯空白串按空串口径判非法。 */
    @Test
    fun whitespaceOnlyIsInvalid() {
        val report = PunctNormalizer.normalize("   \t　")
        assertTrue(report.invalid)
        assertEquals(Mark2.INVALID, report.mark)
    }
}
