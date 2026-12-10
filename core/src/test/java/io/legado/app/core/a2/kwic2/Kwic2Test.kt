package io.legado.app.core.a2.kwic2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * kwic2 三件（Kwic2 / Model / KwicStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：前后各取 n 字；首 / 尾侧截断留痕并标 CLAMPED；省略号
 * 只定插入位不写入原文段；重叠 / 相接窗口合并，INVALID 与零长段剔除；统计快照三态对账。
 */
class Kwic2Test {

    /** 正例：中段命中，左右各取 2 字，双侧不截断，PLAIN。 */
    @Test
    fun renderPlainMiddle() {
        val hit = Kwic2.render("abcdefghij", 3, 6, 2, 2)
        assertEquals("bc", hit.left)
        assertEquals("def", hit.match)
        assertEquals("gh", hit.right)
        assertFalse(hit.headTrim)
        assertFalse(hit.tailTrim)
        assertEquals(Mark2.PLAIN, hit.mark)
    }

    /** 边界：前侧可用字少于请求值，首侧截断留痕，前段补省略号位。 */
    @Test
    fun renderLeftBoundaryClamped() {
        val hit = Kwic2.render("abcdef", 2, 4, 5, 1)
        assertTrue(hit.headTrim)
        assertFalse(hit.tailTrim)
        assertEquals("ab", hit.left)
        assertEquals("e", hit.right)
        assertEquals(Mark2.CLAMPED, hit.mark)
        assertEquals("…ab", Kwic2.displayLeft(hit))
    }

    /** 边界：后侧可用字少于请求值，尾侧截断留痕，后段补省略号位。 */
    @Test
    fun renderRightBoundaryClamped() {
        val hit = Kwic2.render("abcdef", 3, 5, 1, 5)
        assertFalse(hit.headTrim)
        assertTrue(hit.tailTrim)
        // 依同件 plain-middle 兄弟口径：左窗区间 [start-leftN, start)，不含命中首字符；text[2]=c。
        assertEquals("c", hit.left)
        assertEquals("f", hit.right)
        assertEquals(Mark2.CLAMPED, hit.mark)
        assertEquals("f…", Kwic2.displayRight(hit))
    }

    /** 正例：命中段原样取自文本。 */
    @Test
    fun renderMatchExtracted() {
        val hit = Kwic2.render("abcdefghij", 3, 6, 0, 0)
        assertEquals("def", hit.match)
    }

    /** 边界：左右字数均为 0，窗口只含命中本身。 */
    @Test
    fun zeroRadiusWindowOnlyMatch() {
        val hit = Kwic2.render("abcdefghij", 3, 6, 0, 0)
        assertEquals("", hit.left)
        assertEquals("", hit.right)
        assertEquals(3, hit.windowStart)
        assertEquals(6, hit.windowEnd)
    }

    /** 非法收口：负字数钳为 0，标 CLAMPED。 */
    @Test
    fun negativeRadiusClamped() {
        val win = Kwic2.window("abcdefghij", 3, 6, -3, 2)
        assertEquals(Mark2.CLAMPED, win.mark)
        assertEquals(3, win.start)
        assertEquals(8, win.end)
    }

    /** 非法收口：命中起点为负，零长窗口标 INVALID。 */
    @Test
    fun matchStartNegativeInvalid() {
        val win = Kwic2.window("abcdef", -1, 3, 2, 2)
        assertEquals(0, win.length)
        assertEquals(Mark2.INVALID, win.mark)
    }

    /** 非法收口：命中终点超长，零长窗口标 INVALID。 */
    @Test
    fun matchEndBeyondLengthInvalid() {
        val win = Kwic2.window("abcdef", 2, 11, 2, 2)
        assertEquals(Mark2.INVALID, win.mark)
    }

    /** 非法收口：起点晚于终点，零长窗口标 INVALID。 */
    @Test
    fun matchStartAfterEndInvalid() {
        val win = Kwic2.window("abcdef", 5, 3, 2, 2)
        assertEquals(Mark2.INVALID, win.mark)
    }

    /** 非法收口：空文本切窗标 INVALID。 */
    @Test
    fun emptyTextInvalid() {
        val hit = Kwic2.render("", 0, 0, 2, 2)
        assertEquals(Mark2.INVALID, hit.mark)
        assertEquals("", hit.match)
    }

    /** 正例：两段重叠窗口合并为一段。 */
    @Test
    fun mergeOverlapping() {
        val merged = Kwic2.mergeWindows(
            listOf(
                KwicWindow2(0, 5, Mark2.PLAIN),
                KwicWindow2(3, 8, Mark2.PLAIN),
            ),
        )
        assertEquals(1, merged.size)
        assertEquals(0, merged[0].start)
        assertEquals(8, merged[0].end)
    }

    /** 边界：端点相接允许合并为一段。 */
    @Test
    fun mergeTouching() {
        val merged = Kwic2.mergeWindows(
            listOf(
                KwicWindow2(0, 3, Mark2.PLAIN),
                KwicWindow2(3, 7, Mark2.PLAIN),
            ),
        )
        assertEquals(1, merged.size)
        assertEquals(0, merged[0].start)
        assertEquals(7, merged[0].end)
    }

    /** 非法收口：相离两段不强行合并，保留两段。 */
    @Test
    fun mergeDisjointKeptSeparate() {
        val merged = Kwic2.mergeWindows(
            listOf(
                KwicWindow2(0, 2, Mark2.PLAIN),
                KwicWindow2(5, 7, Mark2.PLAIN),
            ),
        )
        assertEquals(2, merged.size)
    }

    /** 非法收口：INVALID 与零长段剔除，合法段保留。 */
    @Test
    fun mergeDropsInvalid() {
        val merged = Kwic2.mergeWindows(
            listOf(
                KwicWindow2(0, 0, Mark2.INVALID),
                KwicWindow2(1, 4, Mark2.PLAIN),
            ),
        )
        assertEquals(1, merged.size)
        assertEquals(1, merged[0].start)
        assertEquals(4, merged[0].end)
    }

    /** 边界：代理对（emoji）不被切开；统计快照三态分桶对账。 */
    @Test
    fun surrogatePairNotSplitAndSnapshot() {
        val hit = Kwic2.render("X😀Y", 1, 3, 1, 1)
        assertEquals("😀", hit.match)
        assertEquals("X", hit.left)
        assertEquals("Y", hit.right)

        val recorder = KwicStats2Recorder()
        recorder.recordHit(hit)
        recorder.recordWindow(Kwic2.window("abcdef", 3, 5, 1, 5))
        recorder.recordMerge(Kwic2.mergeWindows(listOf(KwicWindow2(0, 3, Mark2.PLAIN))))
        val snap = recorder.snapshot()
        assertEquals(1, snap.hitCount)
        assertEquals(1, snap.windowCount)
        assertEquals(1, snap.mergeCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(KwicStats2.Empty.clampedCount, 0)
    }
}
