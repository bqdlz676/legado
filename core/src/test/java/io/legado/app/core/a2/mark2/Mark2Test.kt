package io.legado.app.core.a2.mark2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * mark2 三件（MarkModel / MarkParser2 / MarkStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：行首等级标题分级；无序 / 有序列表与引用块识别；反斜杠转义留形；
 * 全角字形推定归并；七级标题钳到六级；标记后缺空格判非法；块级汇总三态；统计对账。
 */
class Mark2Test {

    /** 正常：一级标题识别，剥离 # 后回留正文。 */
    @Test
    fun headingLevelOneRecognized() {
        val line = MarkParser2.parseLine("# 标题")
        assertEquals(LineKind2.HEADING, line.kind)
        assertEquals(1, line.level)
        assertEquals("标题", line.text)
        assertEquals(MarkMark2.PLAIN, line.mark)
        assertFalse(line.escaped)
    }

    /** 正常：三级标题等级留痕。 */
    @Test
    fun headingLevelThreeRecognized() {
        val line = MarkParser2.parseLine("### 三")
        assertEquals(LineKind2.HEADING, line.kind)
        assertEquals(3, line.level)
        assertEquals("三", line.text)
    }

    /** 正常：半角短横无序列表项识别。 */
    @Test
    fun unorderedDashItem() {
        val line = MarkParser2.parseLine("- 项")
        assertEquals(LineKind2.UL_ITEM, line.kind)
        assertEquals("项", line.text)
        assertNull(line.orderedIndex)
    }

    /** 正常：星号 / 加号 / 圆点无序列表标记均识别。 */
    @Test
    fun unorderedOtherMarksRecognized() {
        assertEquals(LineKind2.UL_ITEM, MarkParser2.parseLine("* 项").kind)
        assertEquals(LineKind2.UL_ITEM, MarkParser2.parseLine("+ 项").kind)
        assertEquals(LineKind2.UL_ITEM, MarkParser2.parseLine("• 项").kind)
    }

    /** 正常：点号有序列表项，序号留痕。 */
    @Test
    fun orderedDotItem() {
        val line = MarkParser2.parseLine("1. 项")
        assertEquals(LineKind2.OL_ITEM, line.kind)
        assertEquals(1, line.orderedIndex)
        assertEquals("项", line.text)
    }

    /** 正常：括号有序列表项，序号留痕。 */
    @Test
    fun orderedParenItem() {
        val line = MarkParser2.parseLine("2) 项")
        assertEquals(LineKind2.OL_ITEM, line.kind)
        assertEquals(2, line.orderedIndex)
        assertEquals("项", line.text)
    }

    /** 正常：半角大于号引用块识别。 */
    @Test
    fun quoteLineRecognized() {
        val line = MarkParser2.parseLine("> 引")
        assertEquals(LineKind2.QUOTE, line.kind)
        assertEquals("引", line.text)
    }

    /** 边界：反斜杠转义的井号按普通文本留形，不判标题。 */
    @Test
    fun escapedHashIsPlain() {
        val line = MarkParser2.parseLine("\\# 不是标题")
        assertEquals(LineKind2.ESCAPED, line.kind)
        assertTrue(line.escaped)
        assertEquals("# 不是标题", line.text)
        assertEquals(MarkMark2.PLAIN, line.mark)
    }

    /** 推定：全角＃标题按半角井号归并，标记 ASSUMED。 */
    @Test
    fun fullWidthHeadingAssumed() {
        val line = MarkParser2.parseLine("＃ 全角标题")
        assertEquals(LineKind2.HEADING, line.kind)
        assertEquals(1, line.level)
        assertEquals("全角标题", line.text)
        assertEquals(MarkMark2.ASSUMED, line.mark)
    }

    /** 推定：全角＞引用块按半角大于号归并。 */
    @Test
    fun fullWidthQuoteAssumed() {
        val line = MarkParser2.parseLine("＞ 全角引")
        assertEquals(LineKind2.QUOTE, line.kind)
        assertEquals("全角引", line.text)
        assertEquals(MarkMark2.ASSUMED, line.mark)
    }

    /** 钳制：七级标题等级钳到六级，标记 CLAMPED。 */
    @Test
    fun headingLevelOverSixClamped() {
        val line = MarkParser2.parseLine("####### 七")
        assertEquals(LineKind2.HEADING, line.kind)
        assertEquals(6, line.level)
        assertEquals(MarkMark2.CLAMPED, line.mark)
    }

    /** 非法：标题标记后缺空格，判残缺非法标记。 */
    @Test
    fun headingMissingSpaceIsInvalid() {
        val line = MarkParser2.parseLine("#标题")
        assertEquals(MarkMark2.INVALID, line.mark)
        assertEquals("#标题", line.text)
    }

    /** 边界：无标记的普通正文原样通过。 */
    @Test
    fun plainLinePassesThrough() {
        val line = MarkParser2.parseLine("普通一行")
        assertEquals(LineKind2.PLAIN, line.kind)
        assertEquals("普通一行", line.text)
        assertEquals(MarkMark2.PLAIN, line.mark)
    }

    /** 块级：混合行逐行归类，任一非法则整块判 INVALID。 */
    @Test
    fun blockAggregatesKindsAndInvalid() {
        val block = MarkParser2.parseBlock(listOf("# 头", "- 甲", "1. 乙", "> 丙", "#坏"))
        assertEquals(5, block.lines.size)
        assertEquals(1, block.invalidCount)
        assertEquals(MarkMark2.INVALID, block.mark)
        assertEquals(LineKind2.HEADING, block.lines[0].kind)
        assertEquals(LineKind2.UL_ITEM, block.lines[1].kind)
        assertEquals(LineKind2.OL_ITEM, block.lines[2].kind)
        assertEquals(LineKind2.QUOTE, block.lines[3].kind)
    }

    /** 统计：各标记种类与三态分项累计对账，空基线各项归零。 */
    @Test
    fun recorderAccumulatesAndEmptySnapshot() {
        val recorder = MarkStats2Recorder()
        recorder.record(MarkParser2.parseLine("# 头"))
        recorder.record(MarkParser2.parseLine("- 甲"))
        recorder.record(MarkParser2.parseLine("1. 乙"))
        recorder.record(MarkParser2.parseLine("> 丙"))
        recorder.record(MarkParser2.parseLine("\\# 转义"))
        val stats = recorder.snapshot()
        assertEquals(5, stats.rounds)
        assertEquals(1, stats.headingCount)
        assertEquals(1, stats.ulCount)
        assertEquals(1, stats.olCount)
        assertEquals(1, stats.quoteCount)
        assertEquals(1, stats.escapedCount)
        val empty = MarkStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.headingCount)
        assertEquals(0, empty.invalidCount)
    }
}
