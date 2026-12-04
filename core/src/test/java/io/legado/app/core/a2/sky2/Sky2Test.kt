package io.legado.app.core.a2.sky2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sky2（SkyCoords 赤道/黄道/地平互转，Observation 中天与可见性，Sky2Stats 画像）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：J2000 平黄赤交角 23.439°；时角西向为正、0 上中天；
 * 方位角北起顺时针；可见性只按几何高度判，不做大气折射修正。
 */
class Sky2Test {

    // ── 赤道 ↔ 黄道 ──

    /** 正常：夏至点 RA 90°、Dec 黄赤交角，黄道黄经 90°、黄纬 0。 */
    @Test
    fun solsticeMapsToEclipticLongitude() {
        val eq = Equatorial(raDeg = 90.0, decDeg = SkyCoords.OBLIQUITY_DEG)
        val result = SkyCoords.equatorialToEcliptic(eq)
        assertNotNull(result.ecliptic)
        assertEquals(90.0, result.ecliptic!!.lonDeg, 1e-6)
        assertEquals(0.0, result.ecliptic!!.latDeg, 1e-6)
        assertFalse(result.invalid)
    }

    /** 正常：春分点黄经 0、黄纬 0，反算赤道 RA 0、Dec 0。 */
    @Test
    fun vernalEquinoxInverseToZeroEquatorial() {
        val ec = Ecliptic(lonDeg = 0.0, latDeg = 0.0)
        val result = SkyCoords.eclipticToEquatorial(ec)
        assertNotNull(result.equatorial)
        assertEquals(0.0, result.equatorial!!.raDeg, 1e-6)
        assertEquals(0.0, result.equatorial!!.decDeg, 1e-6)
    }

    /** 往返：黄道坐标转赤道再转回，黄经黄纬复原。 */
    @Test
    fun eclipticRoundTripRestoresCoordinates() {
        val ec = Ecliptic(lonDeg = 45.0, latDeg = 10.0)
        val back = SkyCoords.eclipticToEquatorial(ec)
        val forth = SkyCoords.equatorialToEcliptic(back.equatorial!!)
        assertEquals(ec.lonDeg, forth.ecliptic!!.lonDeg, 1e-6)
        assertEquals(ec.latDeg, forth.ecliptic!!.latDeg, 1e-6)
    }

    /** 边界：赤经 360° 归一到 0°，标 wrapped。 */
    @Test
    fun raFullCircleWrapsToZero() {
        val result = SkyCoords.equatorialToEcliptic(Equatorial(360.0, 0.0))
        assertTrue(result.wrapped)
        assertEquals(0.0, result.ecliptic!!.lonDeg, 1e-6)
    }

    /** 非法：赤纬 NaN，标 invalid，不产出黄道坐标。 */
    @Test
    fun nanDecIsInvalid() {
        val result = SkyCoords.equatorialToEcliptic(Equatorial(90.0, Double.NaN))
        assertTrue(result.invalid)
    }

    // ── 赤道 → 地平 ──

    /** 正常：赤道上的分点星在赤道观测者天顶，高度 90°。 */
    @Test
    fun equatorStarAtZenith() {
        val horizon = SkyCoords.equatorialToHorizon(Equatorial(0.0, 0.0), 0.0, 0.0).horizon!!
        assertEquals(90.0, horizon.altDeg, 1e-6)
    }

    /** 正常：时角 90°（西方落下方向），赤道星高度落向 0° 地平线。 */
    @Test
    fun equatorStarAtWestHorizon() {
        val horizon = SkyCoords.equatorialToHorizon(Equatorial(0.0, 0.0), 0.0, 90.0).horizon!!
        assertEquals(0.0, horizon.altDeg, 1e-6)
    }

    /** 非法：观测纬度 NaN，地平换算标 invalid。 */
    @Test
    fun nanLatitudeIsInvalid() {
        val result = SkyCoords.equatorialToHorizon(Equatorial(0.0, 0.0), Double.NaN, 0.0)
        assertTrue(result.invalid)
    }

    // ── 上中天 ──

    /** 正常：赤纬 0、纬度 30°，上中天高度 60°。 */
    @Test
    fun transitAltitudeMatchesLatitudeDec() {
        val transit = SkyObservation.transit(decDeg = 0.0, latitudeDeg = 30.0, hourAngleDeg = 0.0)
        assertEquals(60.0, transit.altitudeDeg, 1e-6)
        assertTrue(transit.aboveHorizon)
        assertFalse(transit.invalid)
    }

    /** 边界：时角 30°，距上中天 −2 小时（已过中天方向）。 */
    @Test
    fun transitHoursToMeridianSigned() {
        val transit = SkyObservation.transit(0.0, 30.0, hourAngleDeg = 30.0)
        assertEquals(-2.0, transit.hoursToTransit, 1e-6)
    }

    // ── 可见性 ──

    /** 正常：高度 10° 高于地平阈值，可见，余量 +10°。 */
    @Test
    fun aboveHorizonIsVisibleWithMargin() {
        val v = SkyObservation.visibility(10.0)
        assertTrue(v.visible)
        assertEquals(10.0, v.marginDeg, 1e-6)
        assertFalse(v.invalid)
    }

    /** 边界：高度 −5° 在地平下，不可见，余量 −5°。 */
    @Test
    fun belowHorizonIsNotVisible() {
        val v = SkyObservation.visibility(-5.0)
        assertFalse(v.visible)
        assertEquals(-5.0, v.marginDeg, 1e-6)
    }

    /** 边界：自定义阈值 5°，高度 3° 未达阈值，余量 −2°。 */
    @Test
    fun customThresholdApplies() {
        val v = SkyObservation.visibility(altitudeDeg = 3.0, thresholdDeg = 5.0)
        assertFalse(v.visible)
        assertEquals(-2.0, v.marginDeg, 1e-6)
    }

    /** 非法：高度 NaN，可见性判 invalid。 */
    @Test
    fun nanAltitudeIsInvalid() {
        val v = SkyObservation.visibility(Double.NaN)
        assertTrue(v.invalid)
    }

    /** 画像：换算 / 中天 / 可见性并进同一累加器，快照痕迹对账；空基线归零。 */
    @Test
    fun statsRecorderAccumulatesMarks() {
        val recorder = Sky2StatsRecorder()
        recorder.recordConvert(SkyCoords.equatorialToEcliptic(Equatorial(360.0, 0.0)))
        recorder.recordTransit(SkyObservation.transit(0.0, 30.0, 0.0))
        recorder.recordVisibility(SkyObservation.visibility(10.0))
        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.calls)
        assertTrue(snapshot.wrapped >= 1)
        assertTrue(snapshot.visible >= 1)
        assertTrue(snapshot.transitsAbove >= 1)
        assertEquals(0L, Sky2Stats.Empty.calls)
    }
}
