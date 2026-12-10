package io.legado.app.core.a2.epoch2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * epoch2 三件（EpochKernel2 / Model / EpochStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：Fliegel 公式正算；切换点 1582-10-15；反解早于切换点标
 * ASSUMED；日序越界钳回月末标 CLAMPED；年月 / 时分秒越界标 INVALID；纪元秒不计闰秒。
 */
class Epoch2Test {

    /** 正例：2000-01-01 格里历 JDN = 2451545。 */
    @Test
    fun gregorianJdn2000() {
        assertEquals(2451545L, EpochKernel2.gregorianJdn(2000, 1, 1))
    }

    /** 正例：1970-01-01 格里历 JDN = 2440588（Unix 纪元日）。 */
    @Test
    fun gregorianJdn1970() {
        assertEquals(2440588L, EpochKernel2.gregorianJdn(1970, 1, 1))
    }

    /** 切换点：1582-10-15 格里历 JDN = 2299161，回执 PLAIN。 */
    @Test
    fun switchPointJdn() {
        val point = EpochKernel2.switchPoint()
        assertEquals(1582, point.year)
        assertEquals(10, point.month)
        assertEquals(15, point.day)
        assertEquals(CalendarStyle2.GREGORIAN, point.style)
        assertEquals(EpochMark2.PLAIN, point.mark)
        assertEquals(2299161L, EpochKernel2.SWITCH_JDN)
    }

    /** 正例：儒略历 1582-10-04 JDN = 2299160（切换前最后一日，两套公式相差 10 日口径）。 */
    @Test
    fun julianJdnBeforeSwitch() {
        assertEquals(2299160L, EpochKernel2.julianJdn(1582, 10, 4))
    }

    /** 边界：切换日前后历法判定；1582-10-15 及之后格里历，之前儒略历。 */
    @Test
    fun classifyStyleBoundary() {
        assertEquals(CalendarStyle2.GREGORIAN, EpochKernel2.classifyStyle(1582, 10, 15))
        assertEquals(CalendarStyle2.GREGORIAN, EpochKernel2.classifyStyle(1582, 10, 16))
        assertEquals(CalendarStyle2.JULIAN, EpochKernel2.classifyStyle(1582, 10, 4))
        assertEquals(CalendarStyle2.JULIAN, EpochKernel2.classifyStyle(1500, 1, 1))
    }

    /** 正例：2024-12-05 正算 JDN 2460650，反解回到同一年月日。 */
    @Test
    fun jdnRoundTrip2024() {
        val jdn = EpochKernel2.gregorianJdn(2024, 12, 5)
        assertEquals(2460650L, jdn)
        val back = EpochKernel2.jdnToGregorian(jdn)
        assertEquals(2024, back.year)
        assertEquals(12, back.month)
        assertEquals(5, back.day)
        assertEquals(EpochMark2.PLAIN, back.mark)
    }

    /** 正例：JDN 2440588 反解为 1970-01-01。 */
    @Test
    fun jdnToGregorianEpoch() {
        val date = EpochKernel2.jdnToGregorian(2440588L)
        assertEquals(1970, date.year)
        assertEquals(1, date.month)
        assertEquals(1, date.day)
    }

    /** 正例：1970-01-01 00:00:00 纪元秒 = 0。 */
    @Test
    fun unixAtEpochZero() {
        val stamp = EpochKernel2.unixSeconds(2440588L, 0, 0, 0)
        assertEquals(0L, stamp.unixSeconds)
        assertEquals(EpochMark2.PLAIN, stamp.mark)
    }

    /** 正例：2000-01-01 12:00:00 纪元秒 = 946728000。 */
    @Test
    fun unixAt2000Noon() {
        val stamp = EpochKernel2.unixSeconds(2451545L, 12, 0, 0)
        assertEquals(946728000L, stamp.unixSeconds)
    }

    /** 正例：纪元秒反算 JDN，0 与 946728000 分别落 2440588 与 2451545。 */
    @Test
    fun unixToJdnRoundTrip() {
        assertEquals(2440588L, EpochKernel2.unixToJdn(0))
        assertEquals(2451545L, EpochKernel2.unixToJdn(946728000L))
    }

    /** 边界：负纪元秒按向下取整归日，-86400 落前一日 2440587。 */
    @Test
    fun negativeUnxDayFloor() {
        assertEquals(2440587L, EpochKernel2.unixToJdn(-86400L))
    }

    /** 非法：月份 13 标 INVALID，JDN 回执回 0。 */
    @Test
    fun invalidMonthInvalid() {
        val date = EpochKernel2.parseDate(2024, 13, 1)
        assertEquals(EpochMark2.INVALID, date.mark)
        val stamp = EpochKernel2.toJdn(date)
        assertEquals(0L, stamp.jdn)
    }

    /** 边界：日序 31 超出二月天数，钳回 2024-02-29（闰年），标 CLAMPED。 */
    @Test
    fun dayOverflowClamped() {
        val date = EpochKernel2.parseDate(2024, 2, 31)
        assertEquals(29, date.day)
        assertEquals(EpochMark2.CLAMPED, date.mark)
        val stamp = EpochKernel2.toJdn(date)
        assertEquals(EpochKernel2.gregorianJdn(2024, 2, 29), stamp.jdn)
    }

    /** 正例：2000-01-01 与 1970-01-01 日序差 10957。 */
    @Test
    fun daysBetweenKnownGap() {
        assertEquals(10957L, EpochKernel2.daysBetween(2451545L, 2440588L))
    }

    /** 统计快照三态分桶对账；闰秒说明留痕关键字。 */
    @Test
    fun snapshotBucketsAndNote() {
        val recorder = EpochStats2Recorder()
        recorder.recordForward(EpochKernel2.toJdn(EpochKernel2.parseDate(2024, 12, 5)))
        recorder.recordForward(EpochKernel2.toJdn(EpochKernel2.parseDate(2024, 2, 31)))
        recorder.recordForward(EpochKernel2.toJdn(EpochKernel2.parseDate(2024, 13, 1)))
        recorder.recordReverse(EpochKernel2.jdnToGregorian(2451545L))
        recorder.recordReverse(EpochKernel2.jdnToGregorian(2299160L))
        recorder.recordUnix(EpochKernel2.unixSeconds(2440588L, 0, 0, 0))
        recorder.recordUnix(EpochKernel2.unixSeconds(2440588L, 25, 0, 0))
        val snap = recorder.snapshot()
        assertEquals(7, snap.rounds)
        assertEquals(3, snap.forwardCount)
        assertEquals(2, snap.reverseCount)
        assertEquals(2, snap.unixCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(2, snap.invalidCount)
        assertTrue(EpochKernel2.leapSecondNote().contains("闰秒"))
    }
}
