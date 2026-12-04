package io.legado.app.core.a2.bidi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文本方向与混排裁决内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单十一条：LTR 判定、RTL 判定、数字弱 LTR、标点中立、切 run、纯中立整段、RTL 反转、
 * 数字随邻段、深度钳制、空文本、统计计数。每条用例标注「改坏哪条口径会让它红」。
 * 本文件不跑编译、不接渲染层；不读 core/i18n、core/text、legado-b 既有实现。
 */
class BidiKernelTest {

    /** ① LTR 判定：拉丁字母与 CJK 表意均归强左向。 */
    @Test
    fun ltrIsClassifiedLtr() {
        assertEquals(Direction.LTR, DirectionClassifier.directionOf('A'.code))
        assertEquals(Direction.LTR, DirectionClassifier.directionOf('z'.code))
        assertEquals(Direction.LTR, DirectionClassifier.directionOf('文'.code))
    }

    /** ② RTL 判定：阿拉伯字母归强右向。 */
    @Test
    fun rtlIsClassifiedRtl() {
        assertEquals(Direction.RTL, DirectionClassifier.directionOf(0x0627)) // ا
        assertEquals(Direction.RTL, DirectionClassifier.directionOf(0x0628)) // ب
    }

    /** ③ 数字弱 LTR：数字单列 DIGIT，不被吞进 RTL 强方向。 */
    @Test
    fun digitIsWeakLtr() {
        assertEquals(Direction.DIGIT, DirectionClassifier.directionOf('7'.code))
        assertFalse(DirectionClassifier.directionOf('7'.code) == Direction.RTL)
    }

    /** ④ 标点中立：ASCII 标点归 PUNCT，空白归 NEUTRAL，均不自带强方向。 */
    @Test
    fun punctIsNeutral() {
        assertEquals(Direction.PUNCT, DirectionClassifier.directionOf(','.code))
        assertEquals(Direction.PUNCT, DirectionClassifier.directionOf('('.code))
        assertEquals(Direction.NEUTRAL, DirectionClassifier.directionOf(' '.code))
    }

    /** ⑤ 切 run：同向连续段合并，异向分段，起止偏移按码元半开区间记。 */
    @Test
    fun splitRunsByDirection() {
        val runs = BidiRuns.split("ABا")
        assertEquals(2, runs.size)
        assertEquals(Direction.LTR, runs[0].direction)
        assertEquals(0, runs[0].start)
        assertEquals(2, runs[0].endExclusive)
        assertEquals(Direction.RTL, runs[1].direction)
        assertEquals(2, runs[1].start)
        assertEquals(3, runs[1].endExclusive)
    }

    /** ⑥ 纯中立整段：全空格返单一 neutralRun，方向借主方向 LTR。 */
    @Test
    fun pureNeutralBecomesOneNeutralRun() {
        val runs = BidiRuns.split("   ")
        assertEquals(1, runs.size)
        assertTrue(runs[0].neutralRun)
        assertEquals(Direction.LTR, runs[0].direction)
        assertEquals(0, runs[0].start)
        assertEquals(3, runs[0].endExclusive)
    }

    /** ⑦ RTL 反转：右向段在显示序上段内码点反转。 */
    @Test
    fun rtlRunIsReversedInDisplay() {
        // 逻辑序：ا ت ج；显示序应反转为 ج ت ا。
        val reordered = BidiReorder.reorder("اتج")
        val expected = StringBuilder()
            .appendCodePoint(0x062C) // ج
            .appendCodePoint(0x062A) // ت
            .appendCodePoint(0x0627) // ا
            .toString()
        assertEquals(expected, reordered.displayText)
    }

    /** ⑧ 数字随邻段：夹在左向字母间的数字段归属左向，不独立成右向段。 */
    @Test
    fun digitRunInheritsNeighborStrongDirection() {
        val reordered = BidiReorder.reorder("abc123")
        assertEquals(Direction.LTR, reordered.segments.first().direction)
        assertEquals(Direction.LTR, reordered.segments.last().direction)
        assertEquals("abc123", reordered.displayText)
    }

    /** ⑨ 深度钳制：连续 RTL 强字符把层级顶到上限，标记 clamped 且报表层级不越限。 */
    @Test
    fun depthIsClampedAtLimit() {
        val deep = "ا".repeat(17)
        val reordered = BidiReorder.reorder(deep)
        assertTrue(reordered.clamped)
        assertEquals(16, reordered.maxDepth)
    }

    /** ⑩ 空文本：run 序列、显示段、统计全部归零，不崩、不出空段。 */
    @Test
    fun emptyTextYieldsEmptyResult() {
        assertTrue(BidiRuns.split("").isEmpty())
        val reordered = BidiReorder.reorder("")
        assertTrue(reordered.segments.isEmpty())
        assertEquals("", reordered.displayText)
        assertFalse(reordered.clamped)
        assertEquals(BidiStats.EMPTY, BidiStatsSnap.snapshot(""))
    }

    /** ⑪ 统计计数：run 数、各方向字符数、neutralRun / assumed / clamped 与平均段长对账。 */
    @Test
    fun snapshotCountsMatchInput() {
        val stats = BidiStatsSnap.snapshot("A1 ب")
        assertEquals(4, stats.runCount)
        assertEquals(1, stats.ltrChars)
        assertEquals(1, stats.rtlChars)
        assertEquals(1, stats.digitChars)
        assertEquals(1, stats.neutralChars)
        assertEquals(0, stats.punctChars)
        assertEquals(0, stats.neutralRunCount)
        assertEquals(0, stats.assumedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(1.0, stats.avgRunLength, 1e-9)
    }
}
