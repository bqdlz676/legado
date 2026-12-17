package io.legado.app.core.a2.caption2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * caption2 三件（CaptionPlanner / CaptionWrapper / CaptionStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：注文与图号分离、按起点连续编号；空输入落 invalid 空兜底表；
 * 起点号非正与空注落 clamped 留痕；超长注文按行宽切片、续行标溢出；行宽非法回退单行；
 * 缺号按区间补洞；统计条目数、折行数、缺号数与平均长度逐项对账。
 */
class Caption2BatchTest {

    /** 正常：两条注文连续编号，图号前缀与注文分离保留。 */
    @Test
    fun arrangeNumbersConsecutively() {
        val outcome = CaptionPlanner.arrange(
            notes = listOf("图1 山景", "图2 水景"),
            startNo = 1,
            prefix = "图",
        )
        assertTrue(outcome is CaptionOutcome.Assumed)
        val entries = (outcome as CaptionOutcome.Assumed).entries
        assertEquals(2, entries.size)
        assertEquals(1, entries[0].seqNo)
        assertEquals("山景", entries[0].note)
        assertEquals(2, entries[1].seqNo)
        assertEquals("水景", entries[1].note)
    }

    /** 正常：中文前缀加数字的单条切分，前缀、编号、注文三段分离。 */
    @Test
    fun splitChinesePrefixNumber() {
        val entry = CaptionPlanner.split("图3 山水", fallbackNo = 9)
        assertEquals(3, entry.seqNo)
        assertEquals("图", entry.prefix)
        assertEquals("山水", entry.note)
        assertTrue(entry.numbered)
    }

    /** 正常：英文前缀加点号分隔，编号与注文正确剥离。 */
    @Test
    fun splitEnglishPrefixNumber() {
        val entry = CaptionPlanner.split("Figure 12. 标题内容", fallbackNo = 9)
        assertEquals(12, entry.seqNo)
        assertEquals("Figure", entry.prefix)
        assertEquals("标题内容", entry.note)
        assertTrue(entry.numbered)
    }

    /** 边界：原文无编号，取兜底号并标 numbered=false，注文整段保留。 */
    @Test
    fun missingNumberUsesFallback() {
        val entry = CaptionPlanner.split("无号注文", fallbackNo = 7)
        assertEquals(7, entry.seqNo)
        assertFalse(entry.numbered)
        assertEquals("无号注文", entry.note)
    }

    /** 非法：注文序列为空落 Invalid，兜底条目表为空，不抛异常、不返 null。 */
    @Test
    fun emptyNoteListIsInvalid() {
        val outcome = CaptionPlanner.arrange(emptyList(), startNo = 1, prefix = "图")
        assertTrue(outcome is CaptionOutcome.Invalid)
        val invalid = outcome as CaptionOutcome.Invalid
        assertTrue(invalid.reason.isNotEmpty())
        assertTrue(invalid.fallbackEntries.isEmpty())
    }

    /** 边界：起点号非正落 Clamped，起点夹到 1，条目仍按 1 起连号。 */
    @Test
    fun nonPositiveStartClampsToOne() {
        val outcome = CaptionPlanner.arrange(
            notes = listOf("甲注", "乙注"),
            startNo = -3,
            prefix = "图",
        )
        assertTrue(outcome is CaptionOutcome.Clamped)
        val clamped = outcome as CaptionOutcome.Clamped
        assertTrue(clamped.reason.contains("起点号"))
        assertEquals(1, clamped.entries[0].seqNo)
        assertEquals(2, clamped.entries[1].seqNo)
    }

    /** 边界：含空注落 Clamped 留痕，空条目仍保留待补文本。 */
    @Test
    fun blankNoteKeptAndClamped() {
        val outcome = CaptionPlanner.arrange(
            notes = listOf("图1 正常注文", "   "),
            startNo = 1,
            prefix = "图",
        )
        assertTrue(outcome is CaptionOutcome.Clamped)
        val entries = (outcome as CaptionOutcome.Clamped).entries
        assertEquals(2, entries.size)
        assertEquals("", entries[1].note)
    }

    /** 正常：短注文一行放下，不标溢出。 */
    @Test
    fun shortNoteWrapsSingleLine() {
        val lines = CaptionWrapper.wrap("简短注文", maxChars = 10)
        assertEquals(1, lines.size)
        assertFalse(lines[0].overflow)
        assertEquals("简短注文", lines[0].text)
    }

    /** 正常：超长注文按行宽切片，续行标溢出。 */
    @Test
    fun longNoteSplitsIntoOverflowLines() {
        // 注文 9 字：按 4 字切片得 4 / 4 / 1 三行（与续行文本「六七八九」「十」自洽）。
        val lines = CaptionWrapper.wrap("一二三四六七八九十", maxChars = 4)
        assertEquals(3, lines.size)
        assertFalse(lines[0].overflow)
        assertTrue(lines[1].overflow)
        assertTrue(lines[2].overflow)
        assertEquals("一二三四", lines[0].text)
        assertEquals("六七八九", lines[1].text)
        assertEquals("十", lines[2].text)
    }

    /** 非法：行宽 ≤0 回退单行占位，标溢出，不抛异常。 */
    @Test
    fun invalidLineWidthFallsBackToPlaceholder() {
        val lines = CaptionWrapper.wrap("任意注文", maxChars = 0)
        assertEquals(1, lines.size)
        assertTrue(lines[0].overflow)
        assertEquals("任意注文", lines[0].text)
    }

    /** 边界：空注文折出一行空文本，不标溢出、不崩。 */
    @Test
    fun emptyNoteWrapsEmptyLine() {
        val lines = CaptionWrapper.wrap("   ", maxChars = 5)
        assertEquals(1, lines.size)
        assertEquals("", lines[0].text)
        assertFalse(lines[0].overflow)
    }

    /** 正常：区间内未申报的号作为缺号升序补齐。 */
    @Test
    fun fillGapsReturnsMissingNumbers() {
        val gaps = CaptionWrapper.fillGaps(declared = listOf(1, 3), startNo = 1, endNo = 4)
        assertEquals(listOf(2, 4), gaps)
    }

    /** 边界：起点大于终点返回空表；重复申报号不重复补洞。 */
    @Test
    fun reversedRangeAndDuplicatesAreEmpty() {
        assertTrue(CaptionWrapper.fillGaps(listOf(2), startNo = 5, endNo = 1).isEmpty())
        assertEquals(listOf(1), CaptionWrapper.fillGaps(listOf(2, 2), 1, 2))
    }

    /** 边界：按期望条数补齐连续序列；期望条数非正返回空表，越界号不混入。 */
    @Test
    fun completeSequenceFillsConsecutiveRange() {
        assertEquals(listOf(1, 2, 3, 4), CaptionWrapper.completeSequence(listOf(1, 5), 4))
        assertTrue(CaptionWrapper.completeSequence(listOf(1), 0).isEmpty())
        assertTrue(CaptionWrapper.completeSequence(listOf(-2), 3).size == 3)
    }

    /** 对账：条目、折行、缺号、非法计数与平均注长逐项对账，空基线归零不除零。 */
    @Test
    fun statsRecordEntriesWrapGapsInvalidAndAverage() {
        val recorder = CaptionStatsRecorder()
        recorder.recordEntry(4)
        recorder.recordEntry(6)
        recorder.recordWrapped(3)
        recorder.recordMissing(2)
        recorder.recordInvalid()
        val stats = recorder.snapshot()
        assertEquals(2L, stats.entryCount)
        assertEquals(3L, stats.wrappedLineCount)
        assertEquals(2L, stats.missingCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(5.0, stats.averageNoteLen, 1e-9)

        assertEquals(0L, CaptionStats.EMPTY.entryCount)
        assertEquals(0.0, CaptionStats.EMPTY.averageNoteLen, 1e-9)
        assertEquals(0.0, CaptionStatsRecorder().snapshot().averageNoteLen, 1e-9)
    }
}
