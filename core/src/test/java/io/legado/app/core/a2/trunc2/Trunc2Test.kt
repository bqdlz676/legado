package io.legado.app.core.a2.trunc2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * trunc2 三件（Truncator2 / Model / TruncStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：按显示宽度截断；省略号宽度预留；词边界优先、无断点回退字边界；
 * 不可截断处标注；负预算 / 空文本 / 省略号超预算判 INVALID；统计分项对账。
 */
class Trunc2Test {

    // ---- 正例 ----

    /** 正常：宽度预算内整串保留，不挂省略号，边界 NONE。 */
    @Test
    fun fitsWithoutTruncation() {
        val r = Truncator2.truncate("abc", maxWidth = 10)
        assertEquals("abc", r.kept)
        assertEquals("", r.ellipsis)
        assertEquals(3, r.totalWidth)
        assertEquals(3, r.keptWidth)
        assertEquals(Boundary2.NONE, r.boundary)
        assertEquals(TruncMark2.PLAIN, r.mark)
        assertFalse(r.nonTruncatable)
    }

    /** 正常：字边界截断，预留省略号宽度，前缀宽 3 挂「…」。 */
    @Test
    fun charBoundaryTruncatesWithEllipsis() {
        val r = Truncator2.truncate("abcdef", maxWidth = 4)
        assertEquals("abc", r.kept)
        assertEquals("…", r.ellipsis)
        assertEquals(3, r.keptWidth)
        assertEquals(Boundary2.CHAR, r.boundary)
        assertEquals(TruncMark2.PLAIN, r.mark)
    }

    /** 正常：CJK 按双宽计，四字八字宽，预算 5（留 1 给省略号）只留两字。 */
    @Test
    fun cjkDoubleWidthCounted() {
        val r = Truncator2.truncate("唐诗宋词", maxWidth = 5)
        assertEquals("唐诗", r.kept)
        assertEquals(4, r.keptWidth)
        assertEquals(8, r.totalWidth)
    }

    /** 正常：词边界落在最后一个空白前，前缀为「the quick」。 */
    @Test
    fun wordBoundaryCutsAtSpace() {
        val r = Truncator2.truncate("the quick brown", maxWidth = 10, boundary = Boundary2.WORD)
        assertEquals("the quick", r.kept)
        assertEquals(Boundary2.WORD, r.boundary)
        assertEquals(TruncMark2.PLAIN, r.mark)
        assertEquals(9, r.keptWidth)
    }

    /** 正常：省略号占位宽度从预算里扣除，前缀只取到宽 2。 */
    @Test
    fun ellipsisWidthIsReserved() {
        val r = Truncator2.truncate("abcdef", maxWidth = 3)
        assertEquals("ab", r.kept)
        assertEquals(2, r.keptWidth)
    }

    // ---- 边界 ----

    /** 边界：原文宽恰等于预算，原样保留不截断。 */
    @Test
    fun exactFitNoEllipsis() {
        val r = Truncator2.truncate("abc", maxWidth = 3)
        assertEquals("abc", r.kept)
        assertEquals("", r.ellipsis)
        assertEquals(Boundary2.NONE, r.boundary)
    }

    /** 边界：词边界模式下词内无空格，回退字边界，记 ASSUMED 并标不可截断。 */
    @Test
    fun wordModeFallsBackToCharAssumed() {
        val r = Truncator2.truncate("supercalifragilistic", maxWidth = 8, boundary = Boundary2.WORD)
        assertEquals("superca", r.kept)
        assertEquals(Boundary2.CHAR, r.boundary)
        assertEquals(TruncMark2.ASSUMED, r.mark)
        assertTrue(r.nonTruncatable)
    }

    /** 边界：零宽组合附加符跟随基字符，不单独占预算。 */
    @Test
    fun combiningMarkFollowsBase() {
        val r = Truncator2.truncate("a\u0300bc", maxWidth = 3)
        assertEquals("àb", r.kept)
        assertEquals(2, r.keptWidth)
    }

    /** 边界：emoji 记双宽，预算 3 只容下 emoji 加一个窄字符。 */
    @Test
    fun emojiWidthTwoCounted() {
        val r = Truncator2.truncate("😀ab", maxWidth = 4)
        assertEquals("😀a", r.kept)
        assertEquals(3, r.keptWidth)
    }

    /** 边界：允许越界时省略号放不下仍挂省略号，记 CLAMPED 并标不可截断。 */
    @Test
    fun allowOverflowClampsWhenEllipsisOversize() {
        val r = Truncator2.truncate("abc", maxWidth = 1, ellipsis = "……", allowOverflow = true)
        assertEquals("", r.kept)
        assertEquals("……", r.ellipsis)
        assertEquals(TruncMark2.CLAMPED, r.mark)
        assertTrue(r.nonTruncatable)
    }

    // ---- 非法 ----

    /** 非法：负预算判 INVALID，前缀为空。 */
    @Test
    fun negativeMaxWidthInvalid() {
        val r = Truncator2.truncate("abc", maxWidth = -1)
        assertEquals("", r.kept)
        assertEquals(TruncMark2.INVALID, r.mark)
        assertTrue(r.nonTruncatable)
    }

    /** 非法：空文本判 INVALID。 */
    @Test
    fun emptyTextInvalid() {
        val r = Truncator2.truncate("", maxWidth = 5)
        assertEquals("", r.kept)
        assertEquals(TruncMark2.INVALID, r.mark)
    }

    /** 非法：省略号本身宽过预算且不允许越界，判 INVALID。 */
    @Test
    fun ellipsisWiderThanBudgetInvalid() {
        val r = Truncator2.truncate("abc", maxWidth = 1, ellipsis = "……", allowOverflow = false)
        assertEquals(TruncMark2.INVALID, r.mark)
        assertTrue(r.nonTruncatable)
    }

    /** 边界 + 对账：空省略号不占宽度，截断后不挂后缀。 */
    @Test
    fun emptyEllipsisTruncatesWithoutSuffix() {
        val r = Truncator2.truncate("abcdef", maxWidth = 3, ellipsis = "")
        assertEquals("abc", r.kept)
        assertEquals("", r.ellipsis)
        assertEquals(3, r.keptWidth)
    }

    /** 非法 + 对账：整串保留 / 推定回退 / 非法三条混录，快照分项落账。 */
    @Test
    fun statsRecorderAccumulatesByMark() {
        val recorder = TruncStats2Recorder()
        recorder.record(Truncator2.truncate("abc", maxWidth = 10))
        recorder.record(Truncator2.truncate("supercalifragilistic", maxWidth = 8, boundary = Boundary2.WORD))
        recorder.record(Truncator2.truncate("", maxWidth = 5))
        val s = recorder.snapshot()
        assertEquals(3, s.rounds)
        assertEquals(1, s.truncatedCount)
        assertEquals(1, s.charFallbackCount)
        assertEquals(2, s.nonTruncatableCount)
        assertEquals(1, s.assumedCount)
        assertEquals(0, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.wordBoundaryCount)
    }
}
