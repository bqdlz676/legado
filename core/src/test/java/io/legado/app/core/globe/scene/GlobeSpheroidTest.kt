package io.legado.app.core.globe.scene

import io.legado.app.core.globe.GlobeProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 球面坐标换算单测（纯 JVM）。
 * 覆盖：赤道 / 两极方向、跨 180° 经线、海拔 0 与 8848m 半径、正反算闭回、零向量兜底。
 */
class GlobeSpheroidTest {

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `equator longitude 90 lands on plus x axis`() {
        // 口径对齐 GlobeProjection：赤道东经 90° 落 +X，本件只乘半径不改分量。
        val point = GlobeSpheroid.toCartesian(lon = 90.0, lat = 0.0)
        assertNear(GlobeProjection.EARTH_RADIUS_KM, point.x, 1e-9)
        assertNear(0.0, point.y, 1e-9)
        assertNear(0.0, point.z, 1e-9)
    }

    @Test
    fun `north and south poles carry no tangential components`() {
        val north = GlobeSpheroid.toCartesian(lon = 45.0, lat = 90.0)
        assertNear(GlobeProjection.EARTH_RADIUS_KM, north.y, 1e-9)
        assertNear(0.0, north.x, 1e-9)
        assertNear(0.0, north.z, 1e-9)

        val south = GlobeSpheroid.toCartesian(lon = -120.0, lat = -90.0)
        assertNear(-GlobeProjection.EARTH_RADIUS_KM, south.y, 1e-9)
        assertNear(0.0, south.x, 1e-9)
        assertNear(0.0, south.z, 1e-9)
    }

    @Test
    fun `longitude across 180 meridian wraps without crash`() {
        for (lon in listOf(180.0, -180.0, 181.0, -181.0, 360.0, -360.0)) {
            val point = GlobeSpheroid.toCartesian(lon = lon, lat = 20.0)
            assertTrue(point.x.isFinite() && point.y.isFinite() && point.z.isFinite())
            val (lat, lng, _) = GlobeSpheroid.fromCartesian(point)
            assertTrue(lat.isFinite() && lng.isFinite())
            assertTrue(lng in -180.0..180.0)
        }
    }

    @Test
    fun `zero altitude sits on reference sphere`() {
        val point = GlobeSpheroid.toCartesian(lon = 116.0, lat = 30.0, altitudeM = 0.0)
        val length = sqrt(point.x * point.x + point.y * point.y + point.z * point.z)
        assertNear(GlobeSpheroid.R_EARTH_KM, length, 1e-9)
    }

    @Test
    fun `8848 meter altitude adds radial lift in km`() {
        // 珠峰口径：径向长度 = R⊕ + 8.848 km；海拔入参米制，接缝处一次换算。
        val point = GlobeSpheroid.toCartesian(lon = 86.925, lat = 27.988, altitudeM = 8848.0)
        val length = sqrt(point.x * point.x + point.y * point.y + point.z * point.z)
        assertNear(GlobeSpheroid.R_EARTH_KM + 8.848, length, 1e-6)
    }

    @Test
    fun `cartesian roundtrip preserves lat lng and altitude`() {
        val lon = 73.5
        val lat = -15.25
        val alt = 4218.0
        val point = GlobeSpheroid.toCartesian(lon, lat, alt)
        val back = GlobeSpheroid.fromCartesian(point)
        assertNear(lat, back.latDeg, 1e-6)
        assertNear(lon, back.lngDeg, 1e-6)
        assertNear(alt, back.altitudeM, 1e-3)
    }

    @Test
    fun `origin vector returns zero latitude longitude without NaN`() {
        val back = GlobeSpheroid.fromCartesian(io.legado.app.core.globe.GlobeVec3.ZERO)
        assertNear(0.0, back.latDeg)
        assertNear(0.0, back.lngDeg)
        assertNear(0.0, back.altitudeM)
    }

    @Test
    fun `nonfinite altitude clamps to zero without NaN radius`() {
        val point = GlobeSpheroid.toCartesian(lon = 10.0, lat = 10.0, altitudeM = Double.NaN)
        val length = sqrt(point.x * point.x + point.y * point.y + point.z * point.z)
        assertTrue(length.isFinite())
        assertNear(GlobeSpheroid.R_EARTH_KM, length, 1e-9)
    }
}
