package io.legado.app.core.a2.kwicwin2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * kwicwin2 三件（KwicWin2 / Tokenizer2 / KwicWinStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：词元级左右窗抽取；词缝最近邻回退记 ASSUMED；
 * 边界截断 / 负取词数记 CLAMPED；空文本 / 区间反转 / 越界 / 纯空白记 INVALID；
 * 重叠相接窗合并；统计分项对账。
 */
class KwicWin2Test {

    // ---- 正例 ----

    /** 正常：中心词左右各一词，左 quick、右 fox，字符区间 [4,19)，PLAIN。 */
    @Test
    fun plainCenterWindow() {
        val w = KwicWin2.window("the quick brown fox jumps", 10, 15, 1, 1)
        assertEquals(2, w.center)
        assertEquals(listOf("quick"), w.left.map { it.text })
        assertEquals(listOf("fox"), w.right.map { it.text })
        assertEquals(4, w.start)
        assertEquals(19, w.end)
        assertEquals(MarkW2.PLAIN, w.mark)
        assertEquals(3, w.tokenCount)
    }

    /** 正常：左二右一，左 [the, quick]、右 [fox]，窗口从串首起。 */
    @Test
    fun twoLeftOneRight() {
        val w = KwicWin2.window("the quick brown fox jumps", 10, 15, 2, 1)
        assertEquals(listOf("the", "quick"), w.left.map { it.text })
        assertEquals(listOf("fox"), w.right.map { it.text })
        assertEquals(0, w.start)
        assertEquals(19, w.end)
        assertEquals(MarkW2.PLAIN, w.mark)
    }

    /** 正常：原文切片保留原始空白，不做词元重拼。 */
    @Test
    fun renderKeepsOriginalSeparators() {
        val w = KwicWin2.window("the quick brown fox jumps", 10, 15, 1, 1)
        assertEquals("quick brown fox", KwicWin2.render("the quick brown fox jumps", w))
    }

    /** 正常：CJK 无空白整段成一个词元，左右各一词落位。 */
    @Test
    fun cjkNonWhitespaceRunIsOneToken() {
        val w = KwicWin2.window("唐诗 宋词 元曲", 3, 5, 1, 1)
        assertEquals(listOf("唐诗"), w.left.map { it.text })
        assertEquals(listOf("元曲"), w.right.map { it.text })
        assertEquals(0, w.start)
        assertEquals(8, w.end)
        assertEquals(MarkW2.PLAIN, w.mark)
    }

    /** 正常：左右取词数为 0，窗口只含中心词。 */
    @Test
    fun zeroWordWindowCenterOnly() {
        val w = KwicWin2.window("the quick brown fox jumps", 10, 15, 0, 0)
        assertTrue(w.left.isEmpty())
        assertTrue(w.right.isEmpty())
        assertEquals(10, w.start)
        assertEquals(15, w.end)
        assertEquals(1, w.tokenCount)
        assertEquals(MarkW2.PLAIN, w.mark)
    }

    /** 正常：取词数大于词表余量，整串覆盖且不记截断，PLAIN。 */
    @Test
    fun wholeTextNoCut() {
        val w = KwicWin2.window("the quick brown fox jumps", 10, 15, 99, 99)
        assertEquals(listOf("the", "quick"), w.left.map { it.text })
        assertEquals(listOf("fox", "jumps"), w.right.map { it.text })
        assertEquals(0, w.start)
        assertEquals(25, w.end)
        assertEquals(MarkW2.PLAIN, w.mark)
    }

    // ---- 边界 / 推定 / 钳制 ----

    /** 推定：命中落在词间空白缝，按最近邻回退到左侧 alpha，记 ASSUMED。 */
    @Test
    fun hitInGapSnapsToNearestAssumed() {
        val w = KwicWin2.window("alpha   beta gamma", 6, 6, 1, 1)
        assertEquals(0, w.center)
        assertTrue(w.left.isEmpty())
        assertEquals(listOf("beta"), w.right.map { it.text })
        assertEquals(0, w.start)
        assertEquals(12, w.end)
        assertEquals(MarkW2.ASSUMED, w.mark)
    }

    /** 钳制：中心词左侧尚有语词但左取词数为 0，首侧截断记 CLAMPED。 */
    @Test
    fun headBoundaryClamped() {
        val w = KwicWin2.window("one two three", 4, 7, 0, 0)
        assertTrue(w.left.isEmpty())
        assertTrue(w.right.isEmpty())
        assertEquals(4, w.start)
        assertEquals(7, w.end)
        assertEquals(MarkW2.CLAMPED, w.mark)
    }

    /** 钳制：中心词在串首，右取词数为 0，尾侧截断记 CLAMPED。 */
    @Test
    fun tailBoundaryClamped() {
        val w = KwicWin2.window("one two three", 0, 3, 0, 0)
        assertEquals(0, w.start)
        assertEquals(3, w.end)
        assertEquals(MarkW2.CLAMPED, w.mark)
    }

    /** 钳制：负取词数钳为 0，回执记 CLAMPED。 */
    @Test
    fun negativeWordCountsClamped() {
        val w = KwicWin2.window("one two three", 4, 7, -1, -1)
        assertTrue(w.left.isEmpty())
        assertTrue(w.right.isEmpty())
        assertEquals(MarkW2.CLAMPED, w.mark)
    }

    /** 边界：两个重叠窗合并为一段，并集词元 a b c d e。 */
    @Test
    fun overlappingWindowsMerged() {
        val w1 = KwicWin2.window("a b c d e f", 2, 3, 1, 1)
        val w2 = KwicWin2.window("a b c d e f", 6, 7, 1, 1)
        val merged = KwicWin2.mergeWindows(listOf(w1, w2))
        assertEquals(1, merged.size)
        assertEquals(0, merged[0].start)
        assertEquals(9, merged[0].end)
        assertEquals(listOf("a", "b", "c", "d", "e"), merged[0].left.map { it.text } +
            merged[0].right.map { it.text })
    }

    /** 边界：端点相接的两个窗合并为一段。 */
    @Test
    fun adjacentWindowsMerged() {
        val tokens = Tokenizer2.splitWords("a b c")
        val w1 = WinWindow2(0, tokens[0], emptyList(), listOf(tokens[1]), 0, 3, 0, 1, MarkW2.PLAIN)
        val w2 = WinWindow2(2, tokens[2], emptyList(), emptyList(), 3, 5, 4, 5, MarkW2.PLAIN)
        val merged = KwicWin2.mergeWindows(listOf(w1, w2))
        assertEquals(1, merged.size)
        assertEquals(0, merged[0].start)
        assertEquals(5, merged[0].end)
    }

    /** 边界：emoji 代理对整体成词元，不在高低代理中间切开。 */
    @Test
    fun surrogatePairKeptWhole() {
        val w = KwicWin2.window("a 😀 b", 2, 4, 0, 0)
        assertEquals("😀", KwicWin2.render("a 😀 b", w))
        assertEquals(2, w.start)
        assertEquals(4, w.end)
        assertEquals(MarkW2.PLAIN, w.mark)
    }

    // ---- 非法 ----

    /** 非法：空文本、区间反转、终点超长、纯空白四种口径均判 INVALID。 */
    @Test
    fun invalidInputsReturnInvalid() {
        assertTrue(KwicWin2.window("", 0, 0, 1, 1).mark == MarkW2.INVALID)
        assertTrue(KwicWin2.window("abc", 2, 1, 1, 1).mark == MarkW2.INVALID)
        assertTrue(KwicWin2.window("abc", 0, 4, 1, 1).mark == MarkW2.INVALID)
        assertTrue(KwicWin2.window("   ", 1, 2, 1, 1).mark == MarkW2.INVALID)
    }

    /** 计数：累加器对账窗口 3 / 合并段 2 / 词元 4 / 钳制 1 / 非法 1；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = KwicWinStats2Recorder()
        recorder.recordWindow(KwicWin2.window("the quick brown fox jumps", 10, 15, 1, 1))
        recorder.recordWindow(KwicWin2.window("one two three", 4, 7, 0, 0))
        recorder.recordWindow(KwicWin2.window("", 0, 0, 1, 1))
        val w1 = KwicWin2.window("a b c d e f", 2, 3, 1, 1)
        val w2 = KwicWin2.window("a b c d e f", 6, 7, 1, 1)
        recorder.recordMerge(KwicWin2.mergeWindows(listOf(w1, w2)))

        val s = recorder.snapshot()
        assertEquals(4, s.rounds)
        assertEquals(3, s.windowCount)
        assertEquals(1, s.mergedCount)
        assertEquals(4, s.tokenCount)
        assertEquals(0, s.assumedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.invalidCount)

        val empty = KwicWinStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.windowCount)
        assertEquals(0, empty.mergedCount)
        assertEquals(0, empty.tokenCount)
    }
}
