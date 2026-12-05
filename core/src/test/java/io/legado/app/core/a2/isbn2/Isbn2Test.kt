package io.legado.app.core.a2.isbn2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * isbn2 三件（IsbnValidator2 / IsbnNormalize2 / Isbn2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：ISBN-13 权重 1/3 模 10；ISBN-10 权重 10..1 模 11，
 * 末位 X 记 10；ISSN 权重 8..1 模 11；缺末位推定补全标 ASSUMED；归一替换标 CLAMPED；
 * 失败回执带 0 基定位下标。所有校验位固定值均由对应算法独立回算。
 */
class Isbn2Test {

    // —— 正例 ——

    /** 正例：规范 ISBN-13 原样通过，前缀 978。 */
    @Test
    fun isbn13PlainValid() {
        val recorder = Isbn2Stats2Recorder()
        val r = IsbnValidator2.validate("9787111213826")
        recorder.record(r.mark, r.format)
        assertEquals(IsbnFormat2.ISBN13, r.format)
        assertEquals(IsbnMark2.PLAIN, r.mark)
        assertEquals("9787111213826", r.canonical)
        assertEquals('6', r.checkDigit)
        assertEquals("978", r.prefix)
        assertNull(r.issue)
        assertEquals(0, recorder.snapshot().invalidCount)
    }

    /** 正例：979 段 ISBN-13 原样通过。 */
    @Test
    fun isbn13KnownPrefix979() {
        val r = IsbnValidator2.validate("9791090636002")
        assertEquals(IsbnMark2.PLAIN, r.mark)
        assertEquals("979", r.prefix)
        assertEquals('2', r.checkDigit)
    }

    /** 正例：规范 ISBN-10 原样通过，前缀挂接 978。 */
    @Test
    fun isbn10PlainValid() {
        val recorder = Isbn2Stats2Recorder()
        val r = IsbnValidator2.validate("7111213823")
        recorder.record(r.mark, r.format)
        assertEquals(IsbnFormat2.ISBN10, r.format)
        assertEquals(IsbnMark2.PLAIN, r.mark)
        assertEquals('3', r.checkDigit)
        assertEquals("978", r.prefix)
        assertEquals(1, recorder.snapshot().isbn10Ops)
    }

    /** 正例：末位 X 的 ISBN-10 通过核验。 */
    @Test
    fun isbn10EndingX() {
        val r = IsbnValidator2.validate("100000001X")
        assertEquals(IsbnMark2.PLAIN, r.mark)
        assertEquals('X', r.checkDigit)
        assertEquals("100000001X", r.canonical)
    }

    /** 正例：规范 ISSN 通过核验。 */
    @Test
    fun issnPlainValid() {
        val recorder = Isbn2Stats2Recorder()
        val r = IsbnValidator2.validate("10018409")
        recorder.record(r.mark, r.format)
        assertEquals(IsbnFormat2.ISSN, r.format)
        assertEquals(IsbnMark2.PLAIN, r.mark)
        assertEquals('9', r.checkDigit)
        assertEquals("ISSN", r.prefix)
        assertEquals(1, recorder.snapshot().issnOps)
    }

    /** 正例：末位 X 的 ISSN 通过核验。 */
    @Test
    fun issnEndingX() {
        val r = IsbnValidator2.validate("2096031X")
        assertEquals(IsbnMark2.PLAIN, r.mark)
        assertEquals('X', r.checkDigit)
    }

    /** 正例：ISBN-10 转 ISBN-13，前挂 978 并重算校验位。 */
    @Test
    fun convertIsbn10To13() {
        val converted = IsbnNormalize2.toIsbn13FromIsbn10("7111213823")
        assertEquals("9787111213826", converted)
    }

    // —— 边界 ——

    /** 边界：连字符变体归一后通过，标 CLAMPED。 */
    @Test
    fun hyphenVariantClamped() {
        val recorder = Isbn2Stats2Recorder()
        val r = IsbnValidator2.validate("978-7-111-21382-6")
        recorder.record(r.mark, r.format)
        assertEquals(IsbnMark2.CLAMPED, r.mark)
        assertEquals("9787111213826", r.canonical)
        assertEquals(1, recorder.snapshot().clampedCount)
    }

    /** 边界：带标号与空格混排，剥离标号后归一通过。 */
    @Test
    fun labelAndSpaceClamped() {
        val r = IsbnValidator2.validate("ISBN: 978 7 111 21382 6")
        assertEquals(IsbnMark2.CLAMPED, r.mark)
        assertEquals("9787111213826", r.canonical)
    }

    /** 边界：缺末位校验位，推定补全，标 ASSUMED。 */
    @Test
    fun assumedMissingIsbn13Check() {
        val recorder = Isbn2Stats2Recorder()
        val r = IsbnValidator2.validate("978711121382")
        recorder.record(r.mark, r.format)
        assertEquals(IsbnMark2.ASSUMED, r.mark)
        assertEquals('6', r.checkDigit)
        assertEquals("9787111213826", r.canonical)
        assertEquals(1, recorder.snapshot().assumedCount)
    }

    /** 边界：全角数字钳制为半角后通过。 */
    @Test
    fun fullWidthDigitsClamped() {
        val r = IsbnValidator2.validate("９７８７１１１２１３８２６")
        assertEquals(IsbnMark2.CLAMPED, r.mark)
        assertEquals("9787111213826", r.canonical)
    }

    // —— 非法 ——

    /** 非法：校验位不符，定位到末位。 */
    @Test
    fun badCheckDigitInvalid() {
        val recorder = Isbn2Stats2Recorder()
        val r = IsbnValidator2.validate("9787111213827")
        recorder.record(r.mark, r.format)
        assertEquals(IsbnMark2.INVALID, r.mark)
        assertNull(r.checkDigit)
        assertEquals(IsbnIssueKind2.BAD_CHECK_DIGIT, r.issue?.kind)
        assertEquals(12, r.issue?.at)
        assertEquals(1, recorder.snapshot().invalidCount)
    }

    /** 非法：空串，标 EMPTY。 */
    @Test
    fun emptyInputInvalid() {
        val r = IsbnValidator2.validate("   ")
        assertEquals(IsbnMark2.INVALID, r.mark)
        assertEquals(IsbnIssueKind2.EMPTY, r.issue?.kind)
        assertEquals(-1, r.issue?.at)
    }

    /** 非法：数字位混入字母，定位到该字符下标。 */
    @Test
    fun nonDigitInvalid() {
        val r = IsbnValidator2.validate("97871112138A6")
        assertEquals(IsbnMark2.INVALID, r.mark)
        assertEquals(IsbnIssueKind2.NON_DIGIT, r.issue?.kind)
        assertEquals(11, r.issue?.at)
    }

    /** 非法：位数不符任何已知形态，标 WRONG_LENGTH。 */
    @Test
    fun wrongLengthInvalid() {
        val r = IsbnValidator2.validate("97871112138")
        assertEquals(IsbnMark2.INVALID, r.mark)
        assertEquals(IsbnIssueKind2.WRONG_LENGTH, r.issue?.kind)
        assertEquals(-1, r.issue?.at)
        assertEquals(IsbnFormat2.UNKNOWN, r.format)
    }
}
