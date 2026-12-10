package io.legado.app.core.a2.width2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * width2 三件（CharWidth2 / Model / WidthStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：CJK / 全角宽 2，ASCII / 窄体宽 1，组合符零宽，
 * 代理对计 1 码点；预算截断在码点边界落刀；表外 / 私用码点兜底 ASSUMED；
 * 空串与负预算记 INVALID；统计分项对账。
 */
class Width2Test {

    /** 正常：ASCII 三个窄体，宽度 3，码点序列回源断言。 */
    @Test
    fun asciiNarrowWidthAndCodepoints() {
        assertEquals(3, CharWidth2.displayWidth("abc"))
        assertEquals(listOf(97, 98, 99), CharWidth2.codepoints("abc"))
        assertEquals(WidthKind2.NARROW, CharWidth2.widthOf(97).kind)
    }

    /** 正常：CJK 两字各宽 2，累计 4；码点级断言 U+4E2D / U+6587。 */
    @Test
    fun cjkDoubleWidth() {
        assertEquals(4, CharWidth2.displayWidth("中文"))
        assertEquals(listOf(0x4E2D, 0x6587), CharWidth2.codepoints("中文"))
        assertEquals(WidthKind2.WIDE, CharWidth2.widthOf(0x4E2D).kind)
    }

    /** 正常：全角数字 １（U+FF11）宽 2。 */
    @Test
    fun fullwidthDigitWide() {
        val g = CharWidth2.widthOf(0xFF11)
        assertEquals(WidthKind2.WIDE, g.kind)
        assertEquals(2, g.width)
        assertEquals(2, CharWidth2.displayWidth("１"))
    }

    /** 正常：半角数字 1 宽 1。 */
    @Test
    fun halfwidthDigitNarrow() {
        assertEquals(WidthKind2.NARROW, CharWidth2.widthOf('1'.code).kind)
        assertEquals(1, CharWidth2.displayWidth("1"))
    }

    /** 边界：组合附加符 U+0301 零宽，a + ́ 累计宽仍为 1，组合符计数 1。 */
    @Test
    fun combiningMarkZeroWidth() {
        val text = "a\u0301"
        assertEquals(1, CharWidth2.displayWidth(text))
        assertEquals(1, CharWidth2.combiningCount(text))
        assertEquals(WidthKind2.COMBINING, CharWidth2.widthOf(0x0301).kind)
        assertEquals(0, CharWidth2.widthOf(0x0301).width)
    }

    /** 正常：😀（U+1F600）代理对计 1 码点、1 对代理，宽 2，归 EMOJI。 */
    @Test
    fun emojiSurrogatePairWidth() {
        val text = "\uD83D\uDE00"
        assertEquals(1, CharWidth2.codepoints(text).size)
        assertEquals(0x1F600, CharWidth2.codepoints(text)[0])
        assertEquals(1, CharWidth2.surrogatePairCount(text))
        assertEquals(2, CharWidth2.displayWidth(text))
        assertEquals(WidthKind2.EMOJI, CharWidth2.widthOf(0x1F600).kind)
    }

    /** 正常：区域指示符国旗 🇨🇳 两个 RI，各宽 2，累计 4。 */
    @Test
    fun regionalIndicatorPairWidth() {
        val text = "\uD83C\uDDE8\uD83C\uDDF3"
        assertEquals(listOf(0x1F1E8, 0x1F1F3), CharWidth2.codepoints(text))
        assertEquals(4, CharWidth2.displayWidth(text))
        assertEquals(2, CharWidth2.analyze(text).emojiCount)
    }

    /** 边界：串长 3 个 UTF-16 单元、2 个码点、1 个代理对。 */
    @Test
    fun codepointDiffersFromCharLength() {
        val text = "\uD83D\uDE00a"
        assertEquals(3, text.length)
        assertEquals(2, CharWidth2.codepoints(text).size)
        assertEquals(1, CharWidth2.surrogatePairCount(text))
    }

    /** 正常：中 a 文混排，宽 2+1+2=5。 */
    @Test
    fun mixedRunWidth() {
        assertEquals(5, CharWidth2.displayWidth("中a文"))
    }

    /** 正常：预算 6 恰好容下「中文ab」，整串保留，记 PLAIN。 */
    @Test
    fun breakFitsPlain() {
        val run = CharWidth2.breakByWidth("中文ab", 6)
        assertEquals("中文ab", run.prefix)
        assertEquals(6, run.prefixWidth)
        assertEquals(WidthMark2.PLAIN, run.mark)
    }

    /** 边界：预算 4 截断「中文中文」，前缀落第二个码点边界，记 CLAMPED。 */
    @Test
    fun breakClampedAtBoundary() {
        val run = CharWidth2.breakByWidth("中文中文", 4)
        assertEquals("中文", run.prefix)
        assertEquals(4, run.prefixWidth)
        assertEquals(8, run.totalWidth)
        assertEquals(WidthMark2.CLAMPED, run.mark)
    }

    /** 非法：负预算无法进入测算，回执记 INVALID，前缀为空。 */
    @Test
    fun breakNegativeBudgetInvalid() {
        val run = CharWidth2.breakByWidth("abc", -1)
        assertTrue(run.prefix.isEmpty())
        assertEquals(WidthMark2.INVALID, run.mark)
    }

    /** 非法：空串入算，回执记 INVALID。 */
    @Test
    fun emptyInputInvalid() {
        val run = CharWidth2.analyze("")
        assertEquals(WidthMark2.INVALID, run.mark)
        assertEquals(0, run.codepointCount)
    }

    /** 边界：私用区 U+E000 落在静态表外，兜底窄宽 1，体例 UNKNOWN，记 ASSUMED。 */
    @Test
    fun privateUseAssumed() {
        val g = CharWidth2.widthOf(0xE000)
        assertEquals(WidthKind2.UNKNOWN, g.kind)
        assertEquals(1, g.width)
        assertEquals(WidthMark2.ASSUMED, g.mark)
        val run = CharWidth2.analyze("\uE000")
        assertEquals(WidthMark2.ASSUMED, run.mark)
    }

    /** 边界：累加器对账码点 / 代理对 / 组合符 / 表情 / 宽体 / 三态分桶；Empty 基线等值。 */
    @Test
    fun snapshotRecorderAndEmpty() {
        val recorder = WidthStats2Recorder()
        recorder.recordRun(CharWidth2.analyze("中文"))
        recorder.recordRun(CharWidth2.breakByWidth("x", -1))
        recorder.recordRun(CharWidth2.analyze("\uE000"))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(4, stats.codepointCount)
        assertEquals(2, stats.wideCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(WidthStats2.Empty, WidthStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0))
    }
}
