package io.legado.app.core.globe.sun2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sun2 三件（Decl / Hour / SunStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验脏参数不抛异常且退回默认口径。断言回源生产件 KDoc。
 */
class Sun2Test {

    /** 正常：年积日 81 相位为 0，赤纬≈0（春秋分口径）。 */
    @Test
    fun declinationEquinoxZero() {
        assertEquals(0.0, Decl.declination(81.0), 1.0e-9)
    }

    /** 正常：年积日 172 接近夏至，赤纬为正且贴近最大倾角。 */
    @Test
    fun declinationSolsticePositive() {
        val d = Decl.declination(172.0)
        assertTrue(d > 23.0)
        assertTrue(d <= 23.45 + 1.0e-9)
    }

    /** 边界：年积日 366 整周折算后与第 1 日同值。 */
    @Test
    fun declinationOutOfRangeForward() {
        assertEquals(Decl.declination(1.0), Decl.declination(366.0), 1.0e-9)
    }

    /** 边界：年积日 0 折算到第 365 日，不抛异常。 */
    @Test
    fun declinationZeroDayFoldsTo365() {
        assertEquals(Decl.declination(365.0), Decl.declination(0.0), 1.0e-9)
    }

    /** 边界：年积日 -1 折算到第 364 日，不抛异常。 */
    @Test
    fun declinationNegativeDayFolds() {
        assertEquals(Decl.declination(364.0), Decl.declination(-1.0), 1.0e-9)
    }

    /** 非法：日序 NaN 返 0.0，不抛异常。 */
    @Test
    fun declinationNaNZero() {
        assertEquals(0.0, Decl.declination(Double.NaN), 1.0e-9)
    }

    /** 非法：日序 ±Inf 返 0.0，不抛异常。 */
    @Test
    fun declinationInfiniteZero() {
        assertEquals(0.0, Decl.declination(Double.POSITIVE_INFINITY), 1.0e-9)
        assertEquals(0.0, Decl.declination(Double.NEGATIVE_INFINITY), 1.0e-9)
    }

    /** 正常：地方时 12 点时角为 0（正南中天）。 */
    @Test
    fun hourAngleNoonZero() {
        assertEquals(0.0, Hour.localHourAngle(12.0), 1.0e-9)
    }

    /** 正常：地方时 18 点时角 +90°。 */
    @Test
    fun hourAngleAfternoon() {
        assertEquals(90.0, Hour.localHourAngle(18.0), 1.0e-9)
    }

    /** 边界：地方时 0 点时角 -180°，整周折算后仍落在 [-180,180]。 */
    @Test
    fun hourAngleMidnightFolds() {
        val h = Hour.localHourAngle(0.0)
        assertTrue(h >= -180.0 && h <= 180.0)
        assertEquals(-180.0, h, 1.0e-9)
    }

    /** 正常：赤道春秋分 cosH=0，可升可落。 */
    @Test
    fun riseSetEquatorFeasible() {
        val r = Hour.riseSet(0.0, 0.0)
        assertTrue(r.rising)
        assertTrue(r.setting)
        assertFalse(r.noRise)
        assertFalse(r.noSet)
    }

    /** 边界：高纬夏至判极昼（noSet），全天不落。 */
    @Test
    fun riseSetPolarDayNoSet() {
        val r = Hour.riseSet(89.0, 23.44)
        assertTrue(r.noSet)
        assertFalse(r.rising)
    }

    /** 边界：高纬冬至判极夜（noRise），全天不升。 */
    @Test
    fun riseSetPolarNightNoRise() {
        val r = Hour.riseSet(-89.0, 23.44)
        assertTrue(r.noRise)
        assertFalse(r.setting)
    }

    /** 边界：cosH 恰为 +1 是极界，仍按可升可落记，不抛。 */
    @Test
    fun riseSetCosPlusOneBoundary() {
        val r = Hour.riseSet(45.0, -45.0)
        assertEquals(1.0, r.cosH, 1.0e-9)
        assertTrue(r.rising)
        assertFalse(r.noRise)
    }

    /** 边界：cosH 恰为 -1 是另一极界，仍按可升可落记，不抛。 */
    @Test
    fun riseSetCosMinusOneBoundary() {
        val r = Hour.riseSet(-45.0, -45.0)
        assertEquals(-1.0, r.cosH, 1.0e-9)
        assertTrue(r.setting)
        assertFalse(r.noSet)
    }

    /** 非法：纬度/赤纬 NaN 返安全快照，可行性全 false。 */
    @Test
    fun riseSetNaNSafe() {
        val r = Hour.riseSet(Double.NaN, 0.0)
        assertFalse(r.rising)
        assertFalse(r.setting)
        assertFalse(r.noRise)
        assertFalse(r.noSet)
    }

    /** 正常/边界：空基线归零；两次上报平均赤纬按次数摊，不除零。 */
    @Test
    fun statsRecorderEmptyAndAverage() {
        assertEquals(SunStats.Empty, SunStatsRecorder().snapshot())
        val rec = SunStatsRecorder()
        rec.record(noRise = false, noSet = false, decl = 10.0)
        rec.record(noRise = true, noSet = true, decl = 20.0)
        val s = rec.snapshot()
        assertEquals(2L, s.calcCount)
        assertEquals(1L, s.noRiseCount)
        assertEquals(1L, s.noSetCount)
        assertEquals(15.0, s.avgDeclination, 1.0e-9)
    }
}
