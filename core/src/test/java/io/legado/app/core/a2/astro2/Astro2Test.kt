package io.legado.app.core.a2.astro2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * astro2（Calendar 儒略日 / 定气，Phases 月相 / 真太阳时，Astro2Stats 画像）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：JD 正午起算；定气 15° 一档、0° 春分；月相 0 新月、0.5 满月；
 * 真太阳时 = 平太阳时 + 经度时差（4 分/度，东正西负）+ 均时差。每条用例标注改坏哪条规则会红。
 */
class Astro2Test {

    // ── 儒略日 ──

    /** 正常：J2000.0 历元 2000-01-01 12:00 对应儒略日 2451545.0。 */
    @Test
    fun j2000EpochMatchesKnownJulianDay() {
        val result = JulianDayConverter.toJulian(2000, 1, 1, 12.0)
        assertEquals(2451545.0, result.julianDay, 1e-9)
        assertFalse(result.invalid)
        assertFalse(result.clamped)
    }

    /** 往返：儒略日反推公历，年月日时与输入一致。 */
    @Test
    fun julianRoundTripRestoresDate() {
        val forward = JulianDayConverter.toJulian(1999, 12, 31, 6.0)
        val back = JulianDayConverter.toGregorian(forward.julianDay)
        assertNotNull(back.date)
        assertEquals(1999, back.date!!.year)
        assertEquals(12, back.date!!.month)
        assertEquals(31, back.date!!.day)
        assertEquals(6.0, back.date!!.hour, 1e-6)
    }

    /** 非法：年份低于下界，标 invalid 且儒略日为 NaN，不产出看似正常的日期。 */
    @Test
    fun yearBelowRangeIsInvalid() {
        val result = JulianDayConverter.toJulian(-5000, 6, 15, 0.0)
        assertTrue(result.invalid)
        assertTrue(result.julianDay.isNaN())
    }

    /** 边界：月份 13 越界被截到 12，标 clamped，仍给出可换算的儒略日。 */
    @Test
    fun monthOutOfRangeIsClamped() {
        val result = JulianDayConverter.toJulian(2024, 13, 1, 0.0)
        assertTrue(result.clamped)
        assertFalse(result.invalid)
        assertFalse(result.julianDay.isNaN())
    }

    /** 非法：小时为 NaN，标 invalid。 */
    @Test
    fun nanHourIsInvalid() {
        val result = JulianDayConverter.toJulian(2024, 3, 10, Double.NaN)
        assertTrue(result.invalid)
    }

    // ── 定气 ──

    /** 正常：黄经 0° 为春分，序号 0。 */
    @Test
    fun zeroLongitudeIsSpringEquinox() {
        val term = SolarTermCalendar.termOfLongitude(0.0)
        assertEquals(0, term.index)
        assertEquals("春分", term.name)
        assertFalse(term.invalid)
    }

    /** 正常：黄经 90° 为夏至，90° 是夏至分界。 */
    @Test
    fun ninetyLongitudeIsSummerSolstice() {
        val term = SolarTermCalendar.termOfLongitude(90.0)
        assertEquals("夏至", term.name)
    }

    /** 边界：黄经 360° 回绕到 0°，标 wrapped，仍归春分。 */
    @Test
    fun fullCircleWrapsToEquinox() {
        val term = SolarTermCalendar.termOfLongitude(360.0)
        assertTrue(term.wrapped)
        assertEquals("春分", term.name)
        assertEquals(0.0, term.longitudeDeg, 1e-9)
    }

    /** 非法：黄经 NaN，标 invalid，名称为空。 */
    @Test
    fun nanLongitudeIsInvalid() {
        val term = SolarTermCalendar.termOfLongitude(Double.NaN)
        assertTrue(term.invalid)
        assertEquals("", term.name)
    }

    // ── 月相 ──

    /** 正常：月龄 0 为新月，相位 0。 */
    @Test
    fun zeroAgeIsNewMoon() {
        val moon = MoonPhases.phaseOf(0.0)
        assertEquals("新月", moon.label)
        assertEquals(0.0, moon.phase, 1e-9)
        assertFalse(moon.invalid)
    }

    /** 正常：半个朔望月为满月，相位 0.5。 */
    @Test
    fun halfSynodicIsFullMoon() {
        val moon = MoonPhases.phaseOf(MoonPhases.SYNODIC_DAYS / 2.0)
        assertEquals("满月", moon.label)
        assertEquals(0.5, moon.phase, 1e-9)
    }

    /** 边界：负月龄按周期回绕，标 wrapped。 */
    @Test
    fun negativeAgeWrapsAround() {
        val moon = MoonPhases.phaseOf(-1.0)
        assertTrue(moon.wrapped)
        assertFalse(moon.phase < 0.0)
        assertTrue(moon.phase < 1.0)
    }

    /** 非法：月龄 Inf，标 invalid。 */
    @Test
    fun infiniteAgeIsInvalid() {
        val moon = MoonPhases.phaseOf(Double.POSITIVE_INFINITY)
        assertTrue(moon.invalid)
        assertTrue(moon.phase.isNaN())
    }

    // ── 真太阳时 ──

    /** 正常：东经 15° 经度时差 +60 分钟（每度 4 分钟）。 */
    @Test
    fun eastLongitudeAddsCorrection() {
        val result = SolarTimeConverter.apparentSolarTime(12.0 * 60.0, 15.0, 172)
        assertEquals(60.0, result.longitudeCorrectionMin, 1e-9)
        assertFalse(result.invalid)
    }

    /** 画像：多条换算进同一累加器，快照计数与痕迹一致；空基线归零。 */
    @Test
    fun statsRecorderAccumulatesMarks() {
        val recorder = Astro2StatsRecorder()
        recorder.recordJulian(JulianDayConverter.toJulian(2024, 13, 1, 0.0))
        recorder.recordTerm(SolarTermCalendar.termOfLongitude(360.0))
        recorder.recordMoon(MoonPhases.phaseOf(-1.0))
        recorder.recordSolarTime(SolarTimeConverter.apparentSolarTime(720.0, 0.0, 400))
        val snapshot = recorder.snapshot()
        assertEquals(4, snapshot.calls)
        assertTrue(snapshot.clamped >= 1)
        assertTrue(snapshot.wrapped >= 1)
        assertTrue(snapshot.assumed >= 1)
        assertEquals(0L, Astro2Stats.Empty.calls)
    }
}
