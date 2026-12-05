package io.legado.app.core.a2.ellips2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ellips2 三件（Ellips2 / Words2 / EllipsStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：保头保尾比例裁剪；字符 / 词双口径；省略号样式落位；
 * 词口径断点不足回退字符口径记 ASSUMED；零预算夹空记 CLAMPED；空文本 / 负预算 /
 * 比例越界记 INVALID；统计分项对账。
 */
class Ellips2Test {

    // ---- 正例 ----

    /** 正常：预算充足整串保留，不挂省略号，PLAIN。 */
    @Test
    fun fitsNoEllipsis() {
        val r = Ellips2.clip("abc", maxLen = 5)
        assertEquals("abc", r.head)
        assertEquals("", r.tail)
        assertEquals("", r.ellipsis)
        assertEquals(3, r.keptHead)
        assertEquals(0, r.keptTail)
        assertEquals(MarkE2.PLAIN, r.mark)
    }

    /** 正常：字符口径保头二字、保尾二字，成品 `ab…gh`，PLAIN。 */
    @Test
    fun charBothKeepHeadTail() {
        val r = Ellips2.clip("abcdefgh", maxLen = 4)
        assertEquals("ab", r.head)
        assertEquals("gh", r.tail)
        assertEquals("…", r.ellipsis)
        assertEquals(2, r.keptHead)
        assertEquals(2, r.keptTail)
        assertEquals(EllipsMetric2.CHAR, r.metric)
        assertEquals(MarkE2.PLAIN, r.mark)
    }

    /** 正常：只保头，头部三字挂尾省略号，尾部为空。 */
    @Test
    fun charHeadOnly() {
        val r = Ellips2.clip("abcdefgh", maxLen = 3, side = ClipSide2.HEAD_ONLY)
        assertEquals("abc", r.head)
        assertEquals("", r.tail)
        assertEquals("abc…", r.head + r.ellipsis)
        assertEquals(MarkE2.PLAIN, r.mark)
    }

    /** 正常：只保尾，尾部三字挂首省略号，头部为空。 */
    @Test
    fun charTailOnly() {
        val r = Ellips2.clip("abcdefgh", maxLen = 3, side = ClipSide2.TAIL_ONLY)
        assertEquals("", r.head)
        assertEquals("fgh", r.tail)
        assertEquals("…fgh", r.ellipsis + r.tail)
        assertEquals(MarkE2.PLAIN, r.mark)
    }

    /** 正常：词口径保头两词、保尾两词，成品 `the quick…fox jumps`。 */
    @Test
    fun wordBothKeep() {
        val r = Ellips2.clip(
            "the quick brown fox jumps",
            maxLen = 4,
            metric = EllipsMetric2.WORD,
        )
        assertEquals("the quick", r.head)
        assertEquals("fox jumps", r.tail)
        assertEquals(EllipsMetric2.WORD, r.metric)
        assertEquals(2, r.keptHead)
        assertEquals(2, r.keptTail)
        assertEquals(MarkE2.PLAIN, r.mark)
    }

    /** 正常：ASCII 三点样式落位，成品 `ab...gh`。 */
    @Test
    fun styleAscii() {
        val r = Ellips2.clip("abcdefgh", maxLen = 4, style = EllipsStyle2.ASCII)
        assertEquals("...", r.ellipsis)
        assertEquals("ab...gh", r.head + r.ellipsis + r.tail)
    }

    /** 正常：括号包裹样式落位，成品 `ab【…】gh`。 */
    @Test
    fun styleBracket() {
        val r = Ellips2.clip("abcdefgh", maxLen = 4, style = EllipsStyle2.BRACKET)
        assertEquals("【…】", r.ellipsis)
        assertEquals("ab【…】gh", r.head + r.ellipsis + r.tail)
    }

    // ---- 边界 / 推定 / 钳制 ----

    /** 边界：单位数恰等于预算，原样保留不裁剪。 */
    @Test
    fun exactFitNoEllipsis() {
        val r = Ellips2.clip("abcdefgh", maxLen = 8)
        assertEquals("abcdefgh", r.head)
        assertEquals("", r.ellipsis)
        assertEquals(MarkE2.PLAIN, r.mark)
    }

    /** 推定：单词串无头尾断点，词口径回退字符口径，记 ASSUMED。 */
    @Test
    fun wordFallbackToCharAssumed() {
        val r = Ellips2.clip(
            "supercalifragilistic",
            maxLen = 6,
            metric = EllipsMetric2.WORD,
        )
        assertEquals("sup", r.head)
        assertEquals("tic", r.tail)
        assertEquals(EllipsMetric2.CHAR, r.metric)
        assertEquals(MarkE2.ASSUMED, r.mark)
    }

    /** 边界：词口径只保尾，尾部两词落位。 */
    @Test
    fun wordTailOnly() {
        val r = Ellips2.clip(
            "the quick brown fox jumps",
            maxLen = 2,
            metric = EllipsMetric2.WORD,
            side = ClipSide2.TAIL_ONLY,
        )
        assertEquals("", r.head)
        assertEquals("fox jumps", r.tail)
        assertEquals(EllipsMetric2.WORD, r.metric)
    }

    /** 边界：头重比例分配，头部三词 / 尾一字，成品 `abc…h`。 */
    @Test
    fun headHeavyRatioSplit() {
        val r = Ellips2.clip(
            "abcdefgh",
            maxLen = 4,
            headRatio = 0.75,
            tailRatio = 0.25,
        )
        assertEquals("abc", r.head)
        assertEquals("h", r.tail)
        assertEquals("abc…h", r.head + r.ellipsis + r.tail)
    }

    /** 钳制：预算为 0，双侧保留被夹空，回执记 CLAMPED。 */
    @Test
    fun zeroBudgetClamped() {
        val r = Ellips2.clip("abc", maxLen = 0)
        assertEquals("", r.head)
        assertEquals("", r.tail)
        assertEquals("…", r.ellipsis)
        assertEquals(0, r.keptHead)
        assertEquals(0, r.keptTail)
        assertEquals(MarkE2.CLAMPED, r.mark)
    }

    // ---- 非法 ----

    /** 非法：空文本判 INVALID。 */
    @Test
    fun emptyTextInvalid() {
        val r = Ellips2.clip("", maxLen = 5)
        assertEquals("", r.head)
        assertEquals(MarkE2.INVALID, r.mark)
    }

    /** 非法：负预算与比例越界均判 INVALID。 */
    @Test
    fun negativeMaxLenAndBadRatioInvalid() {
        assertTrue(Ellips2.clip("abc", maxLen = -1).mark == MarkE2.INVALID)
        assertTrue(Ellips2.clip("abc", maxLen = 4, headRatio = 1.5).mark == MarkE2.INVALID)
        assertTrue(Ellips2.clip("abc", maxLen = 4, tailRatio = -0.2).mark == MarkE2.INVALID)
    }

    /** 计数：累加器对账裁剪 1 / 字符口径 3 / 词口径 0 / 回退 1 / 推定 1 / 非法 1；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = EllipsStats2Recorder()
        recorder.record(Ellips2.clip("abc", maxLen = 5))
        recorder.record(Ellips2.clip("abcdefgh", maxLen = 4))
        recorder.record(Ellips2.clip("supercalifragilistic", maxLen = 6, metric = EllipsMetric2.WORD))
        recorder.record(Ellips2.clip("", maxLen = 5))

        val s = recorder.snapshot()
        assertEquals(4, s.rounds)
        assertEquals(1, s.clippedCount)
        assertEquals(3, s.charMetricCount)
        assertEquals(0, s.wordMetricCount)
        assertEquals(1, s.fallbackCount)
        assertEquals(1, s.assumedCount)
        assertEquals(0, s.clampedCount)
        assertEquals(1, s.invalidCount)

        val empty = EllipsStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.clippedCount)
        assertEquals(0, empty.charMetricCount)
        assertEquals(0, empty.wordMetricCount)
    }
}
