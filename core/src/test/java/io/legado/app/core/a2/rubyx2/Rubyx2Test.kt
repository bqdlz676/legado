package io.legado.app.core.a2.rubyx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rubyx2 三件（Layout / Align / RubyStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：注音宽过本字列标 overflow 收窄；无注音标 plain；缺注音
 * 对齐位补空标 gap；逐列居中；统计注音条数、overflow/plain/gap 与平均注音宽度逐项
 * 对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Rubyx2Test {

    /** 正常：带注音槽位保留正文与注音，非 plain。 */
    @Test
    fun rubySlotKeepsBaseAndRuby() {
        val result = RubyLayout.compose(listOf(RubySlot('大', "da")))
        val row = result.rows.single()
        assertEquals('大', row.base)
        assertEquals("da", row.ruby)
        assertFalse(row.plain)
    }

    /** 违例：注音码元宽过本字列，标 overflow 交上层收窄。 */
    @Test
    fun wideRubyMarkedOverflow() {
        val result = RubyLayout.compose(listOf(RubySlot('山', "shan")))
        assertTrue(result.rows.single().overflow)
        assertEquals(1, result.overflowCount)
    }

    /** 边界：注音宽未超本字列，不标 overflow。 */
    @Test
    fun narrowRubyIsNotOverflow() {
        val result = RubyLayout.compose(listOf(RubySlot('阿', "e")))
        assertFalse(result.rows.single().overflow)
    }

    /** 正常：ruby 为 null 的槽位标 plain，注音位留空。 */
    @Test
    fun missingRubyMarkedPlain() {
        val result = RubyLayout.compose(listOf(RubySlot('龘', null)))
        val row = result.rows.single()
        assertTrue(row.plain)
        assertEquals("", row.ruby)
        assertEquals(1, result.plainCount)
    }

    /** 边界：空串注音按无注音处理，同样标 plain。 */
    @Test
    fun blankRubyTreatedAsPlain() {
        val result = RubyLayout.compose(listOf(RubySlot('花', "  ")))
        assertTrue(result.rows.single().plain)
    }

    /** 正常：正文行按原字序拼出，不被注音改写。 */
    @Test
    fun baseLinePreservesOrder() {
        val result = RubyLayout.compose(
            listOf(RubySlot('大', "da"), RubySlot('山', "shan"), RubySlot('花', null)),
        )
        assertEquals("大山花", result.baseLine)
    }

    /** 正常：注音行逐位拼出，plain 位留空占位。 */
    @Test
    fun rubyLineJoinsReadings() {
        val result = RubyLayout.compose(
            listOf(RubySlot('大', "da"), RubySlot('花', null)),
        )
        assertEquals("da ", result.rubyLine)
    }

    /** 兜底：空入参返空结果，不产占位行。 */
    @Test
    fun emptyInputReturnsEmptyResult() {
        val result = RubyLayout.compose(emptyList())
        assertTrue(result.rows.isEmpty())
        assertEquals("", result.baseLine)
        assertEquals("", result.rubyLine)
        assertEquals(0, result.overflowCount)
        assertEquals(0, result.plainCount)
    }

    /** 正常：有注音列对齐后 gap 为 false，注音原样保留。 */
    @Test
    fun alignedRubyKeepsReading() {
        val aligned = RubyAlign.align(listOf(RubySlot('大', "da")))
        val entry = aligned.single()
        assertEquals('大', entry.base)
        assertEquals("da", entry.ruby)
        assertFalse(entry.gap)
    }

    /** 违例：缺注音列补空并标 gap，列序不前移。 */
    @Test
    fun missingReadingMarkedGap() {
        val aligned = RubyAlign.align(listOf(RubySlot('山', null), RubySlot('花', "hua")))
        assertTrue(aligned[0].gap)
        assertEquals("", aligned[0].ruby)
        assertFalse(aligned[1].gap)
    }

    /** 正常：两行串按同一列宽产出，短注音在列内居中补空。 */
    @Test
    fun linesAreCenteredWithinColumn() {
        val aligned = RubyAlign.align(listOf(RubySlot('山', "shan")))
        val (baseLine, rubyLine) = RubyAlign.lines(aligned)
        assertEquals("shan", rubyLine.trim())
        assertEquals(4, rubyLine.length)
        assertEquals(4, baseLine.length)
        assertEquals(" 山  ", baseLine)
    }

    /** 对账：排版支路 ruby/overflow/plain 与对齐支路 gap 分别累加，平均宽度按注音数摊。 */
    @Test
    fun statsCountEachBreakdown() {
        val recorder = RubyStatsRecorder()
        val layout = RubyLayout.compose(
            listOf(RubySlot('大', "da"), RubySlot('阿', "e"), RubySlot('龘', null)),
        )
        recorder.recordLayout(layout)
        recorder.recordAlign(RubyAlign.align(listOf(RubySlot('山', null), RubySlot('花', "hua"))))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.rubyCount)
        assertEquals(1L, stats.overflowCount)
        assertEquals(1L, stats.plainCount)
        assertEquals(1L, stats.gapCount)
        assertEquals(3L, stats.totalRubyWidth)
        assertEquals(1.5, stats.avgRubyWidth, 1e-9)
    }

    /** 兜底：空基线各项归零、均值为 0。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = RubyStatsRecorder().snapshot()
        assertEquals(RubyStats.Empty, stats)
        assertEquals(0.0, stats.avgRubyWidth, 1e-9)
    }
}
