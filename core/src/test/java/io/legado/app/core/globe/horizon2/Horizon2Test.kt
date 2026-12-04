package io.legado.app.core.globe.horizon2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * horizon2 三件（Alt / Azim / HorizonStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验脏参数不抛异常且退回默认口径。断言回源生产件 KDoc。
 */
class Horizon2Test {

    /** 正常：赤道春秋分正午，太阳上中天，高度角 90°。 */
    @Test
    fun altitudeZenithAtEquinoxEquator() {
        assertEquals(90.0, Alt.altitude(0.0, 0.0, 0.0), 1.0e-9)
    }

    /** 正常：赤道春秋分时角 90°，太阳贴地平，高度角 0°。 */
    @Test
    fun altitudeHorizonEquinoxEquator() {
        assertEquals(0.0, Alt.altitude(0.0, 0.0, 90.0), 1.0e-9)
    }

    /** 边界：极点与直射点重合，sinH 触顶钳到 1，高度角 90°。 */
    @Test
    fun altitudeClampsNearPole() {
        assertEquals(90.0, Alt.altitude(90.0, 90.0, 0.0), 1.0e-9)
    }

    /** 边界：常规输入高度角必落在 [-90,90] 区间内。 */
    @Test
    fun altitudeWithinRange() {
        val h = Alt.altitude(35.0, 10.0, 45.0)
        assertTrue(h >= -90.0 && h <= 90.0)
    }

    /** 正常：上午与下午同一时角绝对值，高度角对称相等。 */
    @Test
    fun altitudeSymmetricAroundNoon() {
        val morning = Alt.altitude(30.0, 15.0, -30.0)
        val afternoon = Alt.altitude(30.0, 15.0, 30.0)
        assertEquals(morning, afternoon, 1.0e-9)
    }

    /** 非法：纬度 NaN 高度角返 0.0，不抛异常。 */
    @Test
    fun altitudeNaNZero() {
        assertEquals(0.0, Alt.altitude(Double.NaN, 0.0, 0.0), 1.0e-9)
    }

    /** 非法：时角 ±Inf 高度角返 0.0，不抛异常。 */
    @Test
    fun altitudeInfiniteZero() {
        assertEquals(0.0, Alt.altitude(0.0, 0.0, Double.POSITIVE_INFINITY), 1.0e-9)
        assertEquals(0.0, Alt.altitude(0.0, 0.0, Double.NEGATIVE_INFINITY), 1.0e-9)
    }

    /** 正常：方位角必落在 [0,360) 整周内。 */
    @Test
    fun azimuthWithinFullCircle() {
        val a = Azim.azimuth(35.0, 10.0, 45.0)
        assertTrue(a >= 0.0 && a < 360.0)
    }

    /** 正常：正午时角 0，东分量为 0，方位角归一到正北 0。 */
    @Test
    fun azimuthNoonDueNorthZero() {
        assertEquals(0.0, Azim.azimuth(0.0, 0.0, 0.0), 1.0e-9)
    }

    /** 边界：atan2 主值为负时统一折到 [0,360)，不出现负角。 */
    @Test
    fun azimuthNegativeAngleNormalized() {
        val a = Azim.azimuth(0.0, 0.0, 90.0)
        assertTrue(a >= 0.0 && a < 360.0)
    }

    /** 非法：赤纬 NaN 方位角返 0.0，不抛异常。 */
    @Test
    fun azimuthNaNZero() {
        assertEquals(0.0, Azim.azimuth(0.0, Double.NaN, 0.0), 1.0e-9)
    }

    /** 边界：空基线三项归零，平均高度角不除零。 */
    @Test
    fun statsRecorderEmpty() {
        assertEquals(HorizonStats.Empty, HorizonStatsRecorder().snapshot())
    }

    /** 正常：|高度角| ≥ 89° 计入极值，其余不计。 */
    @Test
    fun statsRecorderExtremeCount() {
        val rec = HorizonStatsRecorder()
        rec.record(89.5)
        rec.record(-89.2)
        rec.record(10.0)
        val s = rec.snapshot()
        assertEquals(3L, s.altitudeCount)
        assertEquals(2L, s.extremeCount)
    }

    /** 正常：平均高度角按上报次数摊，不除零。 */
    @Test
    fun statsRecorderAverage() {
        val rec = HorizonStatsRecorder()
        rec.record(0.0)
        rec.record(30.0)
        val s = rec.snapshot()
        assertEquals(15.0, s.avgAltitude, 1.0e-9)
    }
}
