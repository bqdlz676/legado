package io.legado.app.core.a2.schedule2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * schedule2 三包件（SlotWindow / Repeat / ScheduleProfiler）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：半开区间长度、零长标 zeroLen、倒置归一；空掩码返空标
 * emptyMask；画像平均长度只取合法非零窗口，分母不除零。
 */
class Schedule2Test {

    /** 正常：合法窗口按半开区间算长度。 */
    @Test
    fun validWindowLength() {
        val result = SlotWindow.of(9 * 60, 12 * 60)
        assertEquals(SlotStatus.VALID, result.status)
        assertEquals(180, result.slot!!.lengthMinutes)
    }

    /** 边界：起止相等标 zeroLen，长度为 0。 */
    @Test
    fun zeroLengthWindow() {
        val result = SlotWindow.of(30, 30)
        assertEquals(SlotStatus.ZERO_LEN, result.status)
        assertTrue(result.slot!!.zeroLen)
        assertEquals(0, result.slot!!.lengthMinutes)
    }

    /** 边界：倒置起止交换归一，inverted 留痕，长度保持不变。 */
    @Test
    fun invertedWindowNormalized() {
        val result = SlotWindow.of(13 * 60, 8 * 60)
        assertEquals(SlotStatus.VALID, result.status)
        assertTrue(result.slot!!.inverted)
        assertEquals(8 * 60, result.slot!!.startMin)
        assertEquals(13 * 60, result.slot!!.endMin)
        assertEquals(300, result.slot!!.lengthMinutes)
    }

    /** 非法：起点越界判 invalid。 */
    @Test
    fun startOutOfRangeInvalid() {
        val result = SlotWindow.of(-1, 60)
        assertEquals(SlotStatus.INVALID, result.status)
        assertNull(result.slot)
    }

    /** 非法：终点越界判 invalid。 */
    @Test
    fun endOutOfRangeInvalid() {
        val result = SlotWindow.of(60, 1440)
        assertEquals(SlotStatus.INVALID, result.status)
        assertNull(result.slot)
    }

    /** 边界：一日两端 0 与 1439 均合法。 */
    @Test
    fun dayBoundariesValid() {
        val dawn = SlotWindow.of(0, 30)
        val night = SlotWindow.of(1400, 1439)
        assertEquals(SlotStatus.VALID, dawn.status)
        assertEquals(SlotStatus.VALID, night.status)
    }

    /** 正常：每日重复展开为单元素序数清单。 */
    @Test
    fun dailyExpandsSingle() {
        val result = Repeat.expand(RepeatRule(RepeatKind.DAILY))
        assertEquals(RepeatStatus.OK, result.status)
        assertEquals(listOf(0), result.ordinals)
    }

    /** 正常：周掩码按位展开，序数升序排列。 */
    @Test
    fun weeklyMaskExpandedAscending() {
        val mask = (1 shl 0) or (1 shl 2) or (1 shl 5)
        val result = Repeat.expand(RepeatRule(RepeatKind.WEEKLY, weekdayMask = mask))
        assertEquals(RepeatStatus.OK, result.status)
        assertEquals(listOf(0, 2, 5), result.ordinals)
    }

    /** 边界：周掩码为空标 emptyMask，返空清单。 */
    @Test
    fun weeklyEmptyMaskReturnsEmpty() {
        val result = Repeat.expand(RepeatRule(RepeatKind.WEEKLY, weekdayMask = 0))
        assertEquals(RepeatStatus.EMPTY_MASK, result.status)
        assertTrue(result.ordinals.isEmpty())
    }

    /** 正常：月重复日序去重并升序排列。 */
    @Test
    fun monthlyDaysSortedDistinct() {
        val result = Repeat.expand(
            RepeatRule(RepeatKind.MONTHLY, monthDays = listOf(20, 5, 5, 12)),
        )
        assertEquals(RepeatStatus.OK, result.status)
        assertEquals(listOf(5, 12, 20), result.ordinals)
    }

    /** 边界：月日序为空标 emptyMask，返空清单。 */
    @Test
    fun monthlyEmptyReturnsEmptyMask() {
        val result = Repeat.expand(RepeatRule(RepeatKind.MONTHLY, monthDays = emptyList()))
        assertEquals(RepeatStatus.EMPTY_MASK, result.status)
        assertTrue(result.ordinals.isEmpty())
    }

    /** 非法：月日序超出 1..31 判 invalid。 */
    @Test
    fun monthlyDayOutOfRangeInvalid() {
        val result = Repeat.expand(
            RepeatRule(RepeatKind.MONTHLY, monthDays = listOf(1, 32)),
        )
        assertEquals(RepeatStatus.INVALID, result.status)
        assertTrue(result.ordinals.isEmpty())
    }

    /** 统计：窗口与重复事件分别归账，合法窗口时长累计进总分钟。 */
    @Test
    fun profilerSeparatesAccounts() {
        val profiler = ScheduleProfiler()
        profiler.recordSlot(SlotWindow.of(9 * 60, 10 * 60))
        profiler.recordSlot(SlotWindow.of(30, 30))
        profiler.recordSlot(SlotWindow.of(60, 1440))
        profiler.recordRepeat(Repeat.expand(RepeatRule(RepeatKind.WEEKLY)))
        profiler.recordRepeat(Repeat.expand(RepeatRule(RepeatKind.MONTHLY, monthDays = listOf(40))))
        val stats = profiler.snapshot()
        assertEquals(3L, stats.windows)
        assertEquals(1L, stats.zeroLen)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.emptyMask)
        assertEquals(60L, stats.totalMinutes)
    }

    /** 统计：平均窗口长度按合法非零窗口摊算；空基线归零不除零。 */
    @Test
    fun averageWindowNoDivideByZero() {
        val profiler = ScheduleProfiler()
        profiler.recordSlot(SlotWindow.of(0, 30))
        profiler.recordSlot(SlotWindow.of(0, 90))
        val stats = profiler.snapshot()
        assertEquals(2, stats.validWindows)
        assertEquals(60.0, stats.avgWindowMinutes, 1e-9)
        assertEquals(0.0, ScheduleStats.Empty.avgWindowMinutes, 1e-9)
    }
}
