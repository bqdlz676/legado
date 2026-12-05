package io.legado.app.core.a2.bracket2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bracket2 三件（BracketModel / BracketPairer / BracketStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：中英括号引号成配对栈归位；嵌套深度分层；未闭合开形留残段；
 * 异类 / 游离闭形落 mismatch；跨行续接按行号差判定；直引号交替定向记推定；空串判非法；统计对账。
 */
class Bracket2Test {

    /** 正常：半角圆括号成对配平，深度 1、不跨行。 */
    @Test
    fun halfWidthRoundPairBalanced() {
        val report = BracketPairer.pair("(abc)")
        assertEquals(1, report.pairs.size)
        val pair = report.pairs.first()
        assertEquals(BracketKind2.ROUND, pair.kind)
        assertEquals(0, pair.openIndex)
        assertEquals(4, pair.closeIndex)
        assertEquals(1, pair.depth)
        assertFalse(pair.crossesLines)
        assertEquals(1, report.maxDepth)
        assertEquals(0, report.balance)
        assertEquals(BracketMark2.PLAIN, report.mark)
        assertFalse(report.invalid)
    }

    /** 正常：多层嵌套，内层深度 2，最大深度留痕。 */
    @Test
    fun nestedBracketsTrackDepth() {
        val report = BracketPairer.pair("((a)[b]{c})")
        assertEquals(4, report.pairs.size)
        assertEquals(2, report.maxDepth)
        val innerRound = report.pairs.first { it.kind == BracketKind2.ROUND && it.depth == 2 }
        assertEquals(1, innerRound.openIndex)
        assertEquals(3, innerRound.closeIndex)
        assertEquals(0, report.balance)
    }

    /** 正常：全角圆括号成对识别。 */
    @Test
    fun fullWidthRoundPairRecognized() {
        val report = BracketPairer.pair("（甲乙）")
        assertEquals(1, report.pairs.size)
        assertEquals(BracketKind2.FULL_ROUND, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(3, report.pairs.first().closeIndex)
    }

    /** 正常：直角引号与全角弯引号各自成对。 */
    @Test
    fun cornerAndCurlyQuotesPair() {
        val corner = BracketPairer.pair("「行」")
        assertEquals(BracketKind2.CORNER, corner.pairs.first().kind)
        assertEquals(0, corner.pairs.first().openIndex)
        assertEquals(2, corner.pairs.first().closeIndex)

        val curly = BracketPairer.pair("“好”")
        assertEquals(BracketKind2.DOUBLE_QUOTE, curly.pairs.first().kind)
        assertEquals(BracketMark2.PLAIN, curly.mark)
    }

    /** 正常：方头括号与书名号并列成对。 */
    @Test
    fun boxAndBookTitlesPair() {
        val report = BracketPairer.pair("【注】《书》")
        assertEquals(2, report.pairs.size)
        assertEquals(BracketKind2.BOX, report.pairs[0].kind)
        assertEquals(BracketKind2.BOOK, report.pairs[1].kind)
        assertEquals(2, report.pairs[0].closeIndex)
        assertEquals(5, report.pairs[1].closeIndex)
    }

    /** 推定：半角直双引号按先开后闭交替定向，记 ASSUMED。 */
    @Test
    fun straightDoubleQuoteAlternationAssumed() {
        val report = BracketPairer.pair("他说\"好吧\"")
        assertEquals(1, report.pairs.size)
        assertEquals(BracketKind2.DOUBLE_QUOTE, report.pairs.first().kind)
        assertEquals(2, report.pairs.first().openIndex)
        assertEquals(5, report.pairs.first().closeIndex)
        assertEquals(BracketMark2.ASSUMED, report.mark)
    }

    /** 边界：开形与闭形分处两行，跨行续接标记为 true。 */
    @Test
    fun pairSpanningNewLineContinues() {
        val report = BracketPairer.pair("（第一行\n续接）")
        assertEquals(1, report.pairs.size)
        assertTrue(report.pairs.first().crossesLines)
        assertEquals(0, report.balance)
    }

    /** 非法：空串判非法，回执各项归零。 */
    @Test
    fun blankStringIsInvalid() {
        val report = BracketPairer.pair("")
        assertTrue(report.invalid)
        assertEquals(BracketMark2.INVALID, report.mark)
        assertTrue(report.pairs.isEmpty())
        assertEquals(0, report.maxDepth)
        assertEquals(0, report.balance)
    }

    /** 非法：纯空白串按空串口径判非法。 */
    @Test
    fun whitespaceOnlyIsInvalid() {
        val report = BracketPairer.pair(" 　\t")
        assertTrue(report.invalid)
        assertEquals(BracketMark2.INVALID, report.mark)
        assertTrue(report.unclosed.isEmpty())
    }

    /** 边界：无任何括号引号的正文原样通过，标记 PLAIN。 */
    @Test
    fun plainTextHasNoBrackets() {
        val report = BracketPairer.pair("正文一段")
        assertEquals(BracketMark2.PLAIN, report.mark)
        assertTrue(report.pairs.isEmpty())
        assertEquals(0, report.maxDepth)
        assertEquals(0, report.balance)
        assertFalse(report.invalid)
    }

    /** 边界：文末未闭合的开形入 unclosed，残段回留。 */
    @Test
    fun unclosedOpenerReported() {
        val report = BracketPairer.pair("(abc")
        assertEquals(1, report.unclosed.size)
        assertEquals(BracketKind2.ROUND, report.unclosed.first().kind)
        assertEquals("abc", report.unclosed.first().partial)
        assertEquals(1, report.balance)
        assertTrue(report.pairs.isEmpty())
    }

    /** 钳制：栈空时的游离闭形落 mismatch，净值为负。 */
    @Test
    fun strayCloserClamped() {
        val report = BracketPairer.pair("abc)")
        assertEquals(1, report.mismatches.size)
        assertEquals(')', report.mismatches.first().actual)
        assertEquals(null, report.mismatches.first().expected)
        assertEquals(BracketMark2.CLAMPED, report.mark)
        assertEquals(-1, report.balance)
    }

    /** 边界：异类闭形（] 配 (）记 mismatch，原开形仍悬留。 */
    @Test
    fun mismatchedKindLeavesOpenerUnclosed() {
        val report = BracketPairer.pair("(]")
        assertEquals(1, report.mismatches.size)
        assertEquals(BracketKind2.ROUND, report.mismatches.first().expected)
        assertEquals(1, report.unclosed.size)
        assertEquals(0, report.balance)
    }

    /** 边界：兄弟并列两对，最大深度仍为 1。 */
    @Test
    fun siblingPairsDepthOne() {
        val report = BracketPairer.pair("[a][b]")
        assertEquals(2, report.pairs.size)
        assertEquals(1, report.maxDepth)
        assertEquals(0, report.balance)
    }

    /** 统计：累加器跨三份回执分项对账，空基线各项归零。 */
    @Test
    fun recorderAccumulatesAndEmptySnapshot() {
        val recorder = BracketStats2Recorder()
        recorder.record(BracketPairer.pair("(a)"))
        recorder.record(BracketPairer.pair("(b"))
        recorder.record(BracketPairer.pair("   "))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(1, stats.pairedPairs)
        assertEquals(1, stats.unclosedOpeners)
        assertEquals(0, stats.mismatchedClosers)
        assertEquals(1, stats.invalidCount)
        val empty = BracketStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.pairedPairs)
        assertEquals(0, empty.unclosedOpeners)
    }
}
