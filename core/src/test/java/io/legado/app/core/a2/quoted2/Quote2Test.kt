package io.legado.app.core.a2.quoted2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * quoted2 四件（QuoteModel2 / QuoteGlyph2 / QuotePairer2 / QuoteStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：中英弯引号 / 直角引号成配对栈归位；嵌套层级分层；
 * 直引号交替定向转全角记推定；未闭合开形留残段；异类 / 游离闭形落 misordered；
 * 跨行续接按行号差判定；空串判非法；统计对账。
 */
class Quote2Test {

    /** 正例：弯双引号成对配平，深度 1、不跨行、未转写。 */
    @Test
    fun curlyDoublePairBalanced() {
        val report = QuotePairer2.pair("“好”")
        assertEquals(1, report.pairs.size)
        val pair = report.pairs.first()
        assertEquals(QuoteKind2.DOUBLE_CURLY, pair.kind)
        assertEquals(0, pair.openIndex)
        assertEquals(2, pair.closeIndex)
        assertEquals(1, pair.depth)
        assertFalse(pair.converted)
        assertFalse(pair.crossesLines)
        assertEquals(1, report.maxDepth)
        assertEquals(QuoteMark2.PLAIN, report.mark)
        assertFalse(report.invalid)
    }

    /** 正例：弯单引号成对识别。 */
    @Test
    fun curlySinglePairRecognized() {
        val report = QuotePairer2.pair("‘书’")
        assertEquals(1, report.pairs.size)
        assertEquals(QuoteKind2.SINGLE_CURLY, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：直角引号成对识别。 */
    @Test
    fun cornerPairRecognized() {
        val report = QuotePairer2.pair("「行」")
        assertEquals(1, report.pairs.size)
        assertEquals(QuoteKind2.CORNER, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：白直角引号成对识别。 */
    @Test
    fun whiteCornerPairRecognized() {
        val report = QuotePairer2.pair("『梦』")
        assertEquals(1, report.pairs.size)
        assertEquals(QuoteKind2.WHITE_CORNER, report.pairs.first().kind)
        assertEquals(0, report.pairs.first().openIndex)
        assertEquals(2, report.pairs.first().closeIndex)
    }

    /** 正例：双包单嵌套，内层深度 2，外层深度 1。 */
    @Test
    fun nestedDoubleAroundSingle() {
        val report = QuotePairer2.pair("“‘好’”")
        assertEquals(2, report.pairs.size)
        assertEquals(2, report.maxDepth)
        val inner = report.pairs.first { it.kind == QuoteKind2.SINGLE_CURLY }
        assertEquals(1, inner.openIndex)
        assertEquals(3, inner.closeIndex)
        assertEquals(2, inner.depth)
        val outer = report.pairs.first { it.kind == QuoteKind2.DOUBLE_CURLY }
        assertEquals(0, outer.openIndex)
        assertEquals(4, outer.closeIndex)
        assertEquals(1, outer.depth)
    }

    /** 正例：兄弟并列两对，最大深度仍为 1。 */
    @Test
    fun siblingPairsDepthOne() {
        val report = QuotePairer2.pair("“a”“b”")
        assertEquals(2, report.pairs.size)
        assertEquals(1, report.maxDepth)
        assertEquals(0, report.openCount - report.closeCount)
    }

    /** 推定：直双引号交替定向转全角弯双引号，成品串精确对账。 */
    @Test
    fun straightDoubleConvertedAssumed() {
        val report = QuotePairer2.pair("他说\"好吧\"")
        assertEquals(1, report.pairs.size)
        val pair = report.pairs.first()
        assertEquals(QuoteKind2.STRAIGHT_DOUBLE, pair.kind)
        assertEquals(2, pair.openIndex)
        assertEquals(5, pair.closeIndex)
        assertTrue(pair.converted)
        assertEquals("他说“好吧”", report.normalized)
        assertEquals(QuoteMark2.ASSUMED, report.mark)
    }

    /** 推定：直单引号交替定向转全角弯单引号。 */
    @Test
    fun straightSingleConvertedAssumed() {
        val report = QuotePairer2.pair("他'行'")
        assertEquals(1, report.pairs.size)
        assertEquals(QuoteKind2.STRAIGHT_SINGLE, report.pairs.first().kind)
        assertEquals(1, report.pairs.first().openIndex)
        assertEquals(3, report.pairs.first().closeIndex)
        assertEquals("他‘行’", report.normalized)
        assertEquals(QuoteMark2.ASSUMED, report.mark)
    }

    /** 边界：嵌套层级最大深度留痕，外层弯双引号归位。 */
    @Test
    fun nestedDepthTracked() {
        val report = QuotePairer2.pair("“a‘b’c”")
        assertEquals(2, report.pairs.size)
        assertEquals(2, report.maxDepth)
        val outer = report.pairs.first { it.kind == QuoteKind2.DOUBLE_CURLY }
        assertEquals(0, outer.openIndex)
        assertEquals(6, outer.closeIndex)
    }

    /** 边界：开形与闭形分处两行，跨行续接标记为 true。 */
    @Test
    fun pairSpanningNewLineContinues() {
        val report = QuotePairer2.pair("“第一行\n续接”")
        assertEquals(1, report.pairs.size)
        assertTrue(report.pairs.first().crossesLines)
        assertEquals(0, report.openCount - report.closeCount)
    }

    /** 边界：文末未闭合的开形入 unmatched，残段回留。 */
    @Test
    fun unmatchedOpenReported() {
        val report = QuotePairer2.pair("“abc")
        assertEquals(1, report.unmatchedOpens.size)
        assertEquals(QuoteKind2.DOUBLE_CURLY, report.unmatchedOpens.first().kind)
        assertEquals("abc", report.unmatchedOpens.first().partial)
        assertEquals(1, report.openCount)
        assertEquals(0, report.closeCount)
        assertTrue(report.pairs.isEmpty())
    }

    /** 钳制：栈空时的游离闭形落 misordered，闭形数多于开形。 */
    @Test
    fun strayCloserClamped() {
        val report = QuotePairer2.pair("abc”")
        assertEquals(1, report.misordered.size)
        assertEquals('”', report.misordered.first().actual)
        assertEquals(null, report.misordered.first().expected)
        assertEquals(QuoteMark2.CLAMPED, report.mark)
        assertEquals(-1, report.openCount - report.closeCount)
    }

    /** 错序：异类闭合（’ 配 “）记 misordered，原开形仍悬空。 */
    @Test
    fun misorderedKindLeavesOpenerUnmatched() {
        val report = QuotePairer2.pair("“’")
        assertEquals(1, report.misordered.size)
        assertEquals(QuoteKind2.DOUBLE_CURLY, report.misordered.first().expected)
        assertEquals(1, report.unmatchedOpens.size)
        assertEquals(0, report.openCount - report.closeCount)
    }

    /** 非法：空串与纯空白串判非法，回执各项归零。 */
    @Test
    fun blankStringIsInvalid() {
        val empty = QuotePairer2.pair("")
        assertTrue(empty.invalid)
        assertEquals(QuoteMark2.INVALID, empty.mark)
        assertTrue(empty.pairs.isEmpty())
        assertEquals("", empty.normalized)
        val whitespace = QuotePairer2.pair(" 　\t")
        assertTrue(whitespace.invalid)
        assertEquals(QuoteMark2.INVALID, whitespace.mark)
        assertTrue(whitespace.unmatchedOpens.isEmpty())
    }

    /** 统计：累加器跨三份回执分项对账，空基线各项归零。 */
    @Test
    fun recorderAccumulatesAndEmptySnapshot() {
        val recorder = QuoteStats2Recorder()
        recorder.record(QuotePairer2.pair("“a”"))
        recorder.record(QuotePairer2.pair("\"b\""))
        recorder.record(QuotePairer2.pair("   "))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(2, stats.pairedPairs)
        assertEquals(1, stats.convertedPairs)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
        val empty = QuoteStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.pairedPairs)
        assertEquals(0, empty.unmatchedOpeners)
    }
}
