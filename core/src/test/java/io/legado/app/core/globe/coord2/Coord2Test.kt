package io.legado.app.core.globe.coord2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * coord2 三件（CoordNorm / Dist / CoordStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验脏参数不抛异常且退回默认口径。断言回源生产件 KDoc。
 */
class Coord2Test {

    /** 正常：常规经纬度原样保留，标记有效且未折算。 */
    @Test
    fun normalizeKnownPoint() {
        val p = CoordNorm.normalize(30.0, 120.0)
        assertTrue(p.valid)
        assertFalse(p.wrapped)
        assertEquals(30.0, p.lat, 1.0e-9)
        assertEquals(120.0, p.lng, 1.0e-9)
    }

    /** 边界：纬度 91 就近钳到北极 90。 */
    @Test
    fun normalizeLatitudeAbovePole() {
        val p = CoordNorm.normalize(91.0, 0.0)
        assertEquals(90.0, p.lat, 1.0e-9)
        assertTrue(p.valid)
    }

    /** 边界：纬度 -91 就近钳到南极 -90。 */
    @Test
    fun normalizeLatitudeBelowPole() {
        val p = CoordNorm.normalize(-91.0, 0.0)
        assertEquals(-90.0, p.lat, 1.0e-9)
        assertTrue(p.valid)
    }

    /** 边界：经度 361 整周折算到 1，记 wrapped。 */
    @Test
    fun normalizeLongitudeWrapForward() {
        val p = CoordNorm.normalize(0.0, 361.0)
        assertEquals(1.0, p.lng, 1.0e-9)
        assertTrue(p.wrapped)
    }

    /** 边界：经度 -181 整周折算到 179，记 wrapped。 */
    @Test
    fun normalizeLongitudeWrapBackward() {
        val p = CoordNorm.normalize(0.0, -181.0)
        assertEquals(179.0, p.lng, 1.0e-9)
        assertTrue(p.wrapped)
    }

    /** 边界：经度恰为 180 不折算，wrapped 为 false。 */
    @Test
    fun normalizeLongitudeAntimeridian() {
        val p = CoordNorm.normalize(0.0, 180.0)
        assertEquals(180.0, p.lng, 1.0e-9)
        assertFalse(p.wrapped)
    }

    /** 非法：纬度 NaN 判 invalid，不抛异常。 */
    @Test
    fun normalizeNaNLatitudeInvalid() {
        val p = CoordNorm.normalize(Double.NaN, 0.0)
        assertFalse(p.valid)
    }

    /** 非法：经度 NaN 判 invalid，不抛异常。 */
    @Test
    fun normalizeNaNLngInvalid() {
        val p = CoordNorm.normalize(0.0, Double.NaN)
        assertFalse(p.valid)
    }

    /** 非法：±Inf 判 invalid，不污染后续链路。 */
    @Test
    fun normalizeInfiniteInvalid() {
        assertFalse(CoordNorm.normalize(Double.POSITIVE_INFINITY, 0.0).valid)
        assertFalse(CoordNorm.normalize(0.0, Double.NEGATIVE_INFINITY).valid)
    }

    /** 正常：同坐标 haversine 距离为 0。 */
    @Test
    fun haversineSamePointZero() {
        assertEquals(0.0, Dist.haversine(30.0, 120.0, 30.0, 120.0), 1.0e-9)
    }

    /** 正常：赤道对跖点距离 ≈ 半径 × π。 */
    @Test
    fun haversineAntipodalDistance() {
        val d = Dist.haversine(0.0, 0.0, 0.0, 180.0)
        assertEquals(6371.0 * Math.PI, d, 1.0)
    }

    /** 边界：半径 0 回退默认 6371.0 km，距离为正。 */
    @Test
    fun haversineZeroRadiusFallback() {
        val d = Dist.haversine(0.0, 0.0, 0.0, 1.0, radius = 0.0)
        assertTrue(d > 0.0)
    }

    /** 边界：负半径同样回退默认半径，不产生镜像负值。 */
    @Test
    fun haversineNegativeRadiusFallback() {
        val d = Dist.haversine(0.0, 0.0, 1.0, 0.0, radius = -5.0)
        assertTrue(d > 0.0)
    }

    /** 非法：脏坐标距离返 0.0，不抛异常。 */
    @Test
    fun haversineNaNCoordsZero() {
        assertEquals(0.0, Dist.haversine(Double.NaN, 0.0, 0.0, 0.0), 1.0e-9)
        assertEquals(0.0, Dist.haversine(0.0, Double.POSITIVE_INFINITY, 0.0, 0.0), 1.0e-9)
    }

    /** 正常/边界：快照空基线归零；两次上报平均距离按次数摊，不除零。 */
    @Test
    fun statsRecorderEmptyAndAverage() {
        assertEquals(CoordStats.Empty, CoordStatsRecorder().snapshot())
        val rec = CoordStatsRecorder()
        rec.record(invalid = false, wrapped = true, distance = 20.0)
        rec.record(invalid = true, wrapped = false, distance = 40.0)
        val s = rec.snapshot()
        assertEquals(2L, s.normalizeCount)
        assertEquals(1L, s.invalidCount)
        assertEquals(1L, s.wrapCount)
        assertEquals(30.0, s.avgDistance, 1.0e-9)
    }
}
