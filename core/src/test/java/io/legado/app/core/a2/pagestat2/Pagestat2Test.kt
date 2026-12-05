package io.legado.app.core.a2.pagestat2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pagestat2 三件（PageCapacityCalc2 / Model / PageStatStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：可用高扣双边距；行数 floor(可用高 / 行距) 后钳进上下限；
 * 行距缺省按字号 1.5 倍推定；单行溢出沿用容量策略，多行推下一页；非法维度兜底 0。
 */
class Pagestat2Test {

    private fun metrics(
        fontSize: Float = 16f,
        lineHeight: Float = 24f,
        top: Float = 0f,
        bottom: Float = 0f,
        min: Int = 1,
        max: Int = 40,
    ) = PageMetrics2(fontSize, lineHeight, top, bottom, min, max)

    /** 正例：可用高除以行距向下取整得每页容量。 */
    @Test
    fun basicCapacityFloorDivision() {
        val cap = PageCapacityCalc2.capacity(metrics(), 480f)
        assertEquals(480f, cap.usableHeightPx, 0f)
        assertEquals(20, cap.linesPerPage)
        assertEquals(24f, cap.lineHeightPx, 0f)
        assertEquals(PageMark2.PLAIN, cap.mark)
    }

    /** 正例：上下边距从可用高中扣除。 */
    @Test
    fun marginsSubtractedFromUsable() {
        val cap = PageCapacityCalc2.capacity(metrics(top = 40f, bottom = 20f), 480f)
        assertEquals(420f, cap.usableHeightPx, 0f)
        assertEquals(17, cap.linesPerPage)
    }

    /** 边界：行数超上限钳到 maxLines，标 CLAMPED。 */
    @Test
    fun linesClampedToMax() {
        val cap = PageCapacityCalc2.capacity(metrics(max = 10), 480f)
        assertEquals(10, cap.linesPerPage)
        assertEquals(PageMark2.CLAMPED, cap.mark)
    }

    /** 边界：行数低于下限钳到 minLines，标 CLAMPED。 */
    @Test
    fun linesClampedToMin() {
        val cap = PageCapacityCalc2.capacity(metrics(min = 12), 120f)
        assertEquals(12, cap.linesPerPage)
        assertEquals(PageMark2.CLAMPED, cap.mark)
    }

    /** 正例：期望行数在容量内，动作 FIT、无溢出。 */
    @Test
    fun fitWithinCapacityActionFit() {
        val cap = PageCapacityCalc2.capacity(metrics(), 480f)
        val decision = PageCapacityCalc2.fit(17, cap)
        assertEquals(0, decision.overflowLines)
        assertEquals(OverflowPolicy2.FIT, decision.action)
        assertEquals(PageMark2.PLAIN, decision.mark)
    }

    /** 边界：单行溢出沿用容量策略（顶到上限时为 PUSH_NEXT）。 */
    @Test
    fun oneLineOverflowUsesCapacityPolicy() {
        val cap = PageCapacityCalc2.capacity(metrics(max = 20), 480f)
        assertEquals(OverflowPolicy2.PUSH_NEXT, cap.overflowPolicy)
        val decision = PageCapacityCalc2.fit(21, cap)
        assertEquals(1, decision.overflowLines)
        assertEquals(OverflowPolicy2.PUSH_NEXT, decision.action)
        assertEquals(PageMark2.ASSUMED, decision.mark)
    }

    /** 边界：多行溢出一律推下一页，不在本页硬塞。 */
    @Test
    fun manyLinesOverflowPushedNext() {
        val cap = PageCapacityCalc2.capacity(metrics(), 480f)
        val decision = PageCapacityCalc2.fit(25, cap)
        assertEquals(5, decision.overflowLines)
        assertEquals(OverflowPolicy2.PUSH_NEXT, decision.action)
    }

    /** 正例：行距缺省按字号 1.5 倍推定，标 ASSUMED。 */
    @Test
    fun assumedLineHeightFromFontRatio() {
        val cap = PageCapacityCalc2.capacity(metrics(lineHeight = 0f, fontSize = 16f), 480f)
        assertEquals(24f, cap.lineHeightPx, 0f)
        assertEquals(20, cap.linesPerPage)
        assertEquals(PageMark2.ASSUMED, cap.mark)
    }

    /** 边界：负边距钳到 0，可用高不被负边距顶高，标 CLAMPED。 */
    @Test
    fun negativeMarginsClampedToZero() {
        val cap = PageCapacityCalc2.capacity(metrics(top = -10f, bottom = -5f), 480f)
        assertEquals(480f, cap.usableHeightPx, 0f)
        assertEquals(PageMark2.CLAMPED, cap.mark)
    }

    /** 边界：可用高差一行时容量差 1；479px 排 19 行，480px 排 20 行。 */
    @Test
    fun usableHeightExactLineBoundary() {
        val short = PageCapacityCalc2.capacity(metrics(), 479f)
        val exact = PageCapacityCalc2.capacity(metrics(), 480f)
        assertEquals(19, short.linesPerPage)
        assertEquals(20, exact.linesPerPage)
    }

    /** 边界：零期望行数直接排下，无溢出。 */
    @Test
    fun zeroDesiredLinesFits() {
        val cap = PageCapacityCalc2.capacity(metrics(), 480f)
        val decision = PageCapacityCalc2.fit(0, cap)
        assertEquals(0, decision.overflowLines)
        assertEquals(OverflowPolicy2.FIT, decision.action)
    }

    /** 正例：字号到行距的比例助手按给定 ratio 计算。 */
    @Test
    fun ratioHelperComputesLineHeight() {
        assertEquals(24f, PageCapacityCalc2.lineHeightFromFont(16f, 1.5f), 0f)
        assertEquals(19.2f, PageCapacityCalc2.lineHeightFromFont(16f, 1.2f), 0f)
    }

    /** 非法收口：页高非正判 INVALID，容量兜底 0。 */
    @Test
    fun nonPositivePageHeightInvalid() {
        val cap = PageCapacityCalc2.capacity(metrics(), 0f)
        assertEquals(0, cap.linesPerPage)
        assertEquals(PageMark2.INVALID, cap.mark)
    }

    /** 非法收口：字号非正判 INVALID。 */
    @Test
    fun nonPositiveFontSizeInvalid() {
        val cap = PageCapacityCalc2.capacity(metrics(fontSize = 0f), 480f)
        assertEquals(0, cap.linesPerPage)
        assertEquals(PageMark2.INVALID, cap.mark)
    }

    /** 非法收口：负期望行数判 INVALID；统计快照容量 / 落版分轮对账。 */
    @Test
    fun negativeDesiredLinesInvalidAndStatsRecorded() {
        val cap = PageCapacityCalc2.capacity(metrics(), 480f)
        val decision = PageCapacityCalc2.fit(-3, cap)
        assertEquals(PageMark2.INVALID, decision.mark)
        assertEquals(OverflowPolicy2.PUSH_NEXT, decision.action)

        val recorder = PageStatStats2Recorder()
        recorder.recordCapacity(cap)
        recorder.recordFit(decision)
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.capacityCount)
        assertEquals(1, snap.fitCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.overflowManyCount)
        assertTrue(PageStatStats2.Empty.invalidCount == 0)
    }
}
