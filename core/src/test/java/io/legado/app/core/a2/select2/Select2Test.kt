package io.legado.app.core.a2.select2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * select2 三件（Range / Word / SelectStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：区间越界钳回标 clamped、起大于止交换标 swapped；词扩展
 * 按中文连续/标点/空白三态切段，空文本标 emptyInput，超长钳到上限标 capped；统计
 * 计数与平均长度逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Select2Test {

    /** 正常：正序合法区间原样保留，不钳不换。 */
    @Test
    fun normalRangeKeptAsIs() {
        val result = RangeSelector.select(1, 4, 10)
        assertEquals(1, result.start)
        assertEquals(4, result.end)
        assertFalse(result.clamped)
        assertFalse(result.swapped)
        assertEquals(3, result.length)
    }

    /** 边界：起点为负，钳回 0，标 clamped。 */
    @Test
    fun belowZeroStartIsClamped() {
        val result = RangeSelector.select(-3, 5, 10)
        assertEquals(0, result.start)
        assertTrue(result.clamped)
    }

    /** 边界：终点超过文本长度，钳回 length，标 clamped。 */
    @Test
    fun beyondLengthEndIsClamped() {
        val result = RangeSelector.select(2, 99, 10)
        assertEquals(10, result.end)
        assertTrue(result.clamped)
    }

    /** 非法：起点大于终点，交换为正序，标 swapped。 */
    @Test
    fun startGreaterThanEndIsSwapped() {
        val result = RangeSelector.select(8, 3, 10)
        assertEquals(3, result.start)
        assertEquals(8, result.end)
        assertTrue(result.swapped)
    }

    /** 兜底：文本长度为 0，区间退化为空，不拆空串。 */
    @Test
    fun zeroLengthReturnsEmptyRange() {
        val result = RangeSelector.select(2, 5, 0)
        assertTrue(result.empty)
        assertEquals(0, result.length)
    }

    /** 正常：连续中文向两侧吞成一片。 */
    @Test
    fun cjkRunExpandsAsOneWord() {
        val word = WordExpander.extendWord("你好世界", 1)
        assertEquals(0, word.start)
        assertEquals(4, word.end)
        assertEquals(CharKind.WORD, word.kind)
        assertFalse(word.capped)
    }

    /** 正常：遇到标点断开，标点自成一片。 */
    @Test
    fun runSplitsAtPunctuation() {
        val text = "你好，世界"
        val before = WordExpander.extendWord(text, 1)
        assertEquals(0, before.start)
        assertEquals(2, before.end)
        val punct = WordExpander.extendWord(text, 2)
        assertEquals(2, punct.start)
        assertEquals(3, punct.end)
        assertEquals(CharKind.PUNCT, punct.kind)
    }

    /** 正常：遇到空白断开，拉丁字母数字连续成词。 */
    @Test
    fun runSplitsAtWhitespace() {
        val text = "abc def"
        val first = WordExpander.extendWord(text, 1)
        assertEquals(0, first.start)
        assertEquals(3, first.end)
        val second = WordExpander.extendWord(text, 5)
        assertEquals(4, second.start)
        assertEquals(7, second.end)
        assertEquals(CharKind.WORD, second.kind)
    }

    /** 兜底：空文本返空区间，标 emptyInput。 */
    @Test
    fun emptyTextMarkedEmptyInput() {
        val word = WordExpander.extendWord("", 0)
        assertTrue(word.emptyInput)
        assertEquals(0, word.length)
    }

    /** 边界：光标越界钳回末端，不抛越界。 */
    @Test
    fun caretBeyondLengthIsClamped() {
        val word = WordExpander.extendWord("abc", 99)
        assertFalse(word.emptyInput)
        assertEquals(2, word.start)
        assertEquals(3, word.end)
    }

    /** 边界：超长选区钳到 MAX_WORD，标 capped。 */
    @Test
    fun overlongSelectionIsCapped() {
        val text = "木".repeat(40)
        val word = WordExpander.extendWord(text, 0)
        assertTrue(word.capped)
        assertEquals(WordExpander.MAX_WORD, word.length)
    }

    /** 对账：统计器计入选择次数、clamped、swapped、emptyInput 与平均长度。 */
    @Test
    fun statsCountMarksAndAverageLength() {
        val recorder = SelectStatsRecorder()
        recorder.record(RangeSelector.select(-1, 5, 10)) // clamped
        recorder.record(RangeSelector.select(8, 2, 10)) // swapped
        recorder.record(WordExpander.extendWord("", 0)) // emptyInput
        recorder.record(WordExpander.extendWord("你好", 1)) // length 2
        val stats = recorder.snapshot()
        assertEquals(4L, stats.selectCount)
        assertEquals(1L, stats.clampedCount)
        assertEquals(1L, stats.swappedCount)
        assertEquals(1L, stats.emptyInputCount)
        // 长度：钳位区间 5 + 交换区间 6 + 空 0 + 词 2 = 13，摊 4 次。
        assertEquals(13.0 / 4.0, stats.avgLength, 1e-9)
    }

    /** 兜底：无记录时平均长度返 0，不除零。 */
    @Test
    fun emptyRecorderAverageIsZero() {
        val stats = SelectStatsRecorder().snapshot()
        assertEquals(0.0, stats.avgLength, 1e-9)
        assertEquals(SelectStats.Empty, stats)
    }
}
