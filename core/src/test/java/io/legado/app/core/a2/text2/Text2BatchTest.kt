package io.legado.app.core.a2.text2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * text2 三件（TextSanitizer / WhitespaceFolder / TextCleanStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：空白折叠、全角转半角、标点归一；孤立代理项与非法
 * 控制字符剔除计数；成对增补字符保留；超长截断保护；上限非法落 invalid 回退空串；
 * 统计清洗、跳过、截断计数与平均长度逐项对账。
 */
class Text2BatchTest {

    /** 正常：干净 ASCII 文本原样保留，落 Assumed。 */
    @Test
    fun plainAsciiStaysAssumed() {
        val outcome = TextSanitizer.normalize("hello", maxLength = 20)
        assertTrue(outcome is TextOutcome.Assumed)
        assertEquals("hello", (outcome as TextOutcome.Assumed).cleaned.text)
    }

    /** 正常：连续空白压成单个半角空格，首尾空白去除。 */
    @Test
    fun spacesAreFolded() {
        assertEquals("a b c", WhitespaceFolder.foldSpaces("a  b\t c\n"))
    }

    /** 正常：全角 ASCII 与表意空格转半角。 */
    @Test
    fun fullWidthAsciiBecomesHalfWidth() {
        assertEquals("a!", WhitespaceFolder.fullWidthToHalf("ａ！"))
        assertEquals(" ", WhitespaceFolder.fullWidthToHalf("\u3000"))
    }

    /** 正常：中文标点归一到半角对应符，引号统一为直双引号。 */
    @Test
    fun punctuationIsNormalized() {
        assertEquals("ni,hao.", WhitespaceFolder.normalizePunctuation("ni，hao。"))
        assertEquals("\"q\"", WhitespaceFolder.normalizePunctuation("“q”"))
    }

    /** 非法：孤立高代理项剔除并计数；成对增补字符保留。 */
    @Test
    fun isolatedSurrogateSkippedPairedKept() {
        val broken = "abc\uD83D"
        val result = WhitespaceFolder.stripIllegal(broken)
        assertEquals("abc", result.kept)
        assertEquals(1, result.skipped)

        val paired = "x\uD83D\uDE00y"
        val kept = WhitespaceFolder.stripIllegal(paired)
        assertEquals(paired, kept.kept)
        assertEquals(0, kept.skipped)
    }

    /** 非法：普通控制字符剔除，换行/制表/回车保留。 */
    @Test
    fun controlCharsSkippedWhitespaceKept() {
        val mixed = "a\u0001b\rc\td"
        val result = WhitespaceFolder.stripIllegal(mixed)
        assertEquals("ab\rc\td", result.kept)
        assertEquals(1, result.skipped)
    }

    /** 边界：超长文本截断到上限，truncated 置位，落 Clamped。 */
    @Test
    fun overlongTextIsTruncated() {
        val outcome = TextSanitizer.normalize("一二三四五六七八九十", maxLength = 4)
        assertTrue(outcome is TextOutcome.Clamped)
        val clamped = outcome as TextOutcome.Clamped
        assertTrue(clamped.cleaned.truncated)
        assertEquals(4, clamped.cleaned.text.length)
        assertEquals(10, clamped.cleaned.originalLength)
    }

    /** 边界：含非法码点时跳过计数外露，落 Clamped。 */
    @Test
    fun skippedCountIsExposed() {
        val outcome = TextSanitizer.normalize("a\u0002b", maxLength = 20)
        assertTrue(outcome is TextOutcome.Clamped)
        val cleaned = (outcome as TextOutcome.Clamped).cleaned
        assertEquals(1, cleaned.skippedCount)
        assertEquals("ab", cleaned.text)
    }

    /** 边界：空文本直出 Assumed，不记账跳过与截断。 */
    @Test
    fun emptyTextIsAssumed() {
        val outcome = TextSanitizer.normalize("", maxLength = 10)
        assertTrue(outcome is TextOutcome.Assumed)
        val cleaned = (outcome as TextOutcome.Assumed).cleaned
        assertEquals(0, cleaned.originalLength)
        assertFalse(cleaned.truncated)
    }

    /** 非法：截断上限为负落 Invalid，回退文本为空串，不抛异常。 */
    @Test
    fun negativeLimitIsInvalid() {
        val outcome = TextSanitizer.normalize("任意文本", maxLength = -1)
        assertTrue(outcome is TextOutcome.Invalid)
        assertEquals("", (outcome as TextOutcome.Invalid).fallbackText)
    }

    /** 边界：上限为 0 时清洗结果为空，truncated 置位。 */
    @Test
    fun zeroLimitYieldsEmptyTruncated() {
        val outcome = TextSanitizer.normalize("abc", maxLength = 0)
        assertTrue(outcome is TextOutcome.Clamped)
        assertEquals("", (outcome as TextOutcome.Clamped).cleaned.text)
        assertTrue((outcome as TextOutcome.Clamped).cleaned.truncated)
    }

    /** 辅助件：折叠后首尾不留空格，中间单空格保留。 */
    @Test
    fun foldTrimsEdges() {
        assertEquals("x y", WhitespaceFolder.foldSpaces("  x   y  "))
    }

    /** 辅助件：不在全角段的字符原样保留，不强行转写。 */
    @Test
    fun outsideFullWidthKeptAsIs() {
        assertEquals("中", WhitespaceFolder.fullWidthToHalf("中"))
    }

    /** 辅助件：剔除结果只数非法码点，合法增补字符不进跳过账。 */
    @Test
    fun illegalCountDoesNotCountValid() {
        val result = WhitespaceFolder.stripIllegal("a\u0007b\uD83D\uDE00")
        assertEquals(1, result.skipped)
        assertEquals("ab\uD83D\uDE00", result.kept)
    }

    /** 对账：清洗条数、跳过码点、截断条数与平均长度逐项对账，空基线归零不除零。 */
    @Test
    fun statsRecordCleanedSkippedTruncatedAndAverage() {
        val recorder = TextCleanStatsRecorder()
        recorder.recordCleaned(5, 1, false)
        recorder.recordCleaned(3, 0, true)
        recorder.recordInvalid()
        val stats = recorder.snapshot()
        assertEquals(3L, stats.inputCount)
        assertEquals(2L, stats.cleanedCount)
        assertEquals(1L, stats.skippedCount)
        assertEquals(1L, stats.truncatedCount)
        assertEquals(4.0, stats.averageLength, 1e-9)

        assertEquals(0L, TextCleanStats.EMPTY.cleanedCount)
        assertEquals(0.0, TextCleanStats.EMPTY.averageLength, 1e-9)
        assertEquals(0.0, TextCleanStatsRecorder().snapshot().averageLength, 1e-9)
    }
}
