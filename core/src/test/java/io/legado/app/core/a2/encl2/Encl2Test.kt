package io.legado.app.core.a2.encl2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * encl2 四件（EnclModel2 / EnclGlyph2 / EnclPairer2 / EnclStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：六族括号同族栈归位；半全角混配留 widthMixed 痕；
 * 嵌套分层；深度上限截留超深开形；跨行容错只留 crossesLines 痕；异类 / 游离闭形落 mismatch；
 * 未闭合开形留残段；空串判非法；统计对账。
 */
class Encl2Test {

    /** 正例：半角圆括号成对配平，深度 1、不跨行、非混宽。 */
    @Test
    fun halfRoundPairBalanced() {
        val report = EnclPairer2.pair("(abc)")
        assertEquals(1, report.pairs.size)
        val pair = report.pairs.first()
        assertEquals(EnclKind2.ROUND, pair.kind)
        assertEquals(0, pair.openIndex)
        assertEquals(4, pair.closeIndex)
        assertEquals(1, pair.depth)
        assertFalse(pair.crossesLines)
        assertFalse(pair.widthMixed)
        assertEquals(EnclMark2.PLAIN, report.mark)
        assertFalse(report.invalid)
    }

    /** 正例：全角圆括号成对识别。 */
    @Test
    fun fullRoundPairRecognized() {
        val report = EnclPairer2.pair("（甲乙）")
        assertEquals(1, report.pairs.size)
        assertEquals(EnclKind2.ROUND, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(3, report.pairs.first().closeIndex)
    }

    /** 边界：半角开形配全角闭形，同族混配成功并留 widthMixed 痕。 */
    @Test
    fun widthMixedRoundPair() {
        val report = EnclPairer2.pair("(甲）")
        assertEquals(1, report.pairs.size)
        assertEquals(EnclKind2.ROUND, report.pairs.first().kind)
        assertTrue(report.pairs.first().widthMixed)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：方括号成对识别。 */
    @Test
    fun squarePairRecognized() {
        val report = EnclPairer2.pair("[a]")
        assertEquals(1, report.pairs.size)
        assertEquals(EnclKind2.SQUARE, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：方头括号成对识别。 */
    @Test
    fun boxPairRecognized() {
        val report = EnclPairer2.pair("【注】")
        assertEquals(1, report.pairs.size)
        assertEquals(EnclKind2.BOX, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：花括号成对识别。 */
    @Test
    fun curlyPairRecognized() {
        val report = EnclPairer2.pair("{x}")
        assertEquals(1, report.pairs.size)
        assertEquals(EnclKind2.CURLY, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：书名号成对识别。 */
    @Test
    fun bookPairRecognized() {
        val report = EnclPairer2.pair("《书》")
        assertEquals(1, report.pairs.size)
        assertEquals(EnclKind2.BOOK, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：尖括号成对识别。 */
    @Test
    fun anglePairRecognized() {
        val report = EnclPairer2.pair("<x>")
        assertEquals(1, report.pairs.size)
        assertEquals(EnclKind2.ANGLE, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：两层嵌套，内层深度 2，最大深度留痕。 */
    @Test
    fun nestedBracketsTrackDepth() {
        val report = EnclPairer2.pair("([a])")
        assertEquals(2, report.pairs.size)
        assertEquals(2, report.maxDepth)
        val inner = report.pairs.first { it.kind == EnclKind2.SQUARE }
        assertEquals(1, inner.openIndex)
        assertEquals(3, inner.closeIndex)
        assertEquals(2, inner.depth)
        val outer = report.pairs.first { it.kind == EnclKind2.ROUND }
        assertEquals(0, outer.openIndex)
        assertEquals(4, outer.closeIndex)
    }

    /** 钳制：深度上限 1，第二层开形被截留入 overflow，记 CLAMPED。 */
    @Test
    fun depthCapOverflowsSecondOpener() {
        val report = EnclPairer2.pair("((a))", maxDepth = 1)
        assertEquals(1, report.pairs.size)
        assertEquals(1, report.overflows.size)
        assertEquals(1, report.mismatches.size)
        assertEquals(1, report.overflows.first().index)
        assertEquals(EnclKind2.ROUND, report.overflows.first().kind)
        assertEquals(1, report.overflows.first().depthCap)
        assertEquals(EnclMark2.CLAMPED, report.mark)
    }

    /** 边界：开形与闭形分处两行，跨行容错不拒配，留 crossesLines 痕。 */
    @Test
    fun pairSpanningNewLineTolerated() {
        val report = EnclPairer2.pair("(第一行\n续接)")
        assertEquals(1, report.pairs.size)
        assertTrue(report.pairs.first().crossesLines)
        assertEquals(0, report.balance)
    }

    /** 错配：异类闭合（] 配 (）记 mismatch，原开形仍悬空。 */
    @Test
    fun mismatchedKindLeavesOpenerUnclosed() {
        val report = EnclPairer2.pair("(]")
        assertEquals(1, report.mismatches.size)
        assertEquals(EnclKind2.ROUND, report.mismatches.first().expected)
        assertEquals(1, report.unclosed.size)
        assertEquals(0, report.balance)
    }

    /** 钳制：栈空时的游离闭形落 mismatch，闭形数多于开形。 */
    @Test
    fun strayCloserClamped() {
        val report = EnclPairer2.pair("abc)")
        assertEquals(1, report.mismatches.size)
        assertEquals(')', report.mismatches.first().actual)
        assertEquals(null, report.mismatches.first().expected)
        assertEquals(EnclMark2.CLAMPED, report.mark)
        assertEquals(-1, report.balance)
    }

    /** 非法：空串与纯空白串判非法，回执各项归零。 */
    @Test
    fun blankStringIsInvalid() {
        val empty = EnclPairer2.pair("")
        assertTrue(empty.invalid)
        assertEquals(EnclMark2.INVALID, empty.mark)
        assertTrue(empty.pairs.isEmpty())
        assertEquals(0, empty.maxDepth)
        val whitespace = EnclPairer2.pair(" 　\t")
        assertTrue(whitespace.invalid)
        assertEquals(EnclMark2.INVALID, whitespace.mark)
        assertTrue(whitespace.unclosed.isEmpty())
    }

    /** 统计：累加器跨三份回执分项对账，空基线各项归零。 */
    @Test
    fun recorderAccumulatesAndEmptySnapshot() {
        val recorder = EnclStats2Recorder()
        recorder.record(EnclPairer2.pair("(a)"))
        recorder.record(EnclPairer2.pair("(b"))
        recorder.record(EnclPairer2.pair("   "))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(1, stats.pairedPairs)
        assertEquals(1, stats.unclosedOpeners)
        assertEquals(1, stats.invalidCount)
        val empty = EnclStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.pairedPairs)
        assertEquals(0, empty.overflowOpeners)
    }
}
