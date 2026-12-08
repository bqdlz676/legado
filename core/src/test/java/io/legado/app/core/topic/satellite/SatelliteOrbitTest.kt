package io.legado.app.core.topic.satellite

import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 卫星轨道六根数内核单测：开普勒迭代收敛、圆 / 椭圆两型、ECI 位置与地平换算、
 * 退化入参兜底；内联小样本 + satellites.json 真实资产集成测（缺文件 skip）。
 */
class SatelliteOrbitTest {

    private fun observer(lat: Double, lng: Double, utcMillis: Long = 0L): Observer =
        Observer.of(lat, lng, 0.0, utcMillis, 0.0, 0.0, 0.0, ObserverSource.MANUAL)

    private fun issElements() = OrbitalElements.of(
        aKm = 6778.137, e = 0.0, iDeg = 51.6,
        raanDeg = 0.0, argpDeg = 0.0, m0Deg = 0.0, epochUtcMillis = 0L,
    )

    private fun ellipseElements() = OrbitalElements.of(
        aKm = 10_000.0, e = 0.3, iDeg = 30.0,
        raanDeg = 10.0, argpDeg = 45.0, m0Deg = 0.0, epochUtcMillis = 0L,
    )

    private fun assertNear(actual: Double, expected: Double, eps: Double) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    // ── 圆轨道 e=0 ──

    @Test
    fun `circular orbit epoch radius equals semi major and components finite`() {
        val orbit = SatelliteOrbit(issElements())
        val pos = orbit.positionAt(0L)
        assertNear(issElements().aKm, pos.radiusKm, 1e-6)
        assertTrue(pos.xKm.isFinite() && pos.yKm.isFinite() && pos.zKm.isFinite())
        assertTrue(pos.radiusKm > 0.0)
    }

    @Test
    fun `circular orbit stays on radius through one revolution`() {
        val orbit = SatelliteOrbit(issElements())
        // 一个周期后平近点角回到 0；半径应保持半长轴。
        val n = orbit.meanMotionRadPerSec()
        val periodSec = 2.0 * Math.PI / n
        val pos = orbit.positionAt((periodSec * 1000.0).toLong())
        assertNear(issElements().aKm, pos.radiusKm, 1e-3)
    }

    // ── 椭圆轨道 e>0 ──

    @Test
    fun `elliptical orbit radius at perigee and apogee`() {
        val orbit = SatelliteOrbit(ellipseElements())
        val perigee = orbit.positionAt(0L)
        val apogee = orbit.positionAt((Math.PI / orbit.meanMotionRadPerSec() * 1000.0).toLong())
        assertNear(10_000.0 * (1.0 - 0.3), perigee.radiusKm, 1e-6)
        assertNear(10_000.0 * (1.0 + 0.3), apogee.radiusKm, 1e-6)
    }

    @Test
    fun `kepler iteration residual below 1e-10 across mean anomalies`() {
        val orbit = SatelliteOrbit(ellipseElements())
        for (mDeg in listOf(0.0, 30.0, 90.0, 150.0, 210.0, 300.0, 359.0)) {
            val m = Math.toRadians(mDeg)
            val E = orbit.solveEccentricAnomaly(m)
            val residual = abs(E - ellipseElements().e * sin(E) - m)
            assertTrue("M=$mDeg 残差 $residual ≥ 1e-10", residual < 1e-10)
        }
    }

    // ── 地平换算 ──

    @Test
    fun `equator observer sees overhead satellite at epoch`() {
        val orbit = SatelliteOrbit(issElements())
        val azAlt = orbit.altAz(observer(0.0, 0.0), 0L)
        assertNear(90.0, azAlt.elDeg, 1e-6)
        assertTrue(azAlt.aboveHorizon)
        // 峰值斜距 ≈ 轨道高度 400 km + 小幅几何余量。
        assertTrue(azAlt.rangeKm in 400.0..460.0)
        assertTrue(azAlt.azDeg in 0.0..360.0)
    }

    @Test
    fun `altaz returns finite geometry for polar observer`() {
        val orbit = SatelliteOrbit(issElements())
        for (t in listOf(0L, 60_000L, 300_000L, 900_000L)) {
            val azAlt = orbit.altAz(observer(70.0, 20.0), t)
            assertTrue(azAlt.azDeg.isFinite())
            assertTrue(azAlt.elDeg.isFinite())
            assertTrue(azAlt.rangeKm >= 0.0)
        }
    }

    // ── 兜底 ──

    @Test
    fun `nonfinite elements clamp without throwing`() {
        val elements = OrbitalElements.of(
            aKm = Double.NaN, e = Double.POSITIVE_INFINITY, iDeg = Double.NaN,
            raanDeg = Double.NaN, argpDeg = Double.NaN, m0Deg = Double.NaN,
            epochUtcMillis = 0L,
        )
        val orbit = SatelliteOrbit(elements)
        val pos = orbit.positionAt(0L)
        assertTrue(pos.radiusKm.isFinite() && pos.radiusKm > 0.0)
        val azAlt = orbit.altAz(observer(0.0, 0.0), 0L)
        assertTrue(azAlt.rangeKm.isFinite())
    }

    // ── 真实资产集成测 ──

    @Test
    fun `asset satellites json iss period matches catalog within one percent`() {
        val json = SatelliteTestAssets.readText("satellites.json")
        if (json == null) {
            // 目录不可读：fromCatalog 落 OrbitEntryResult.Missing，reason 点名 satellites.json。
            val entry = OrbitalElements.fromCatalog(
                sourceAvailable = false,
                aKm = null, e = null, iDeg = null, raanDeg = null,
                argpDeg = null, m0Deg = null, epochUtcMillis = null,
            )
            assertTrue(entry is OrbitEntryResult.Missing)
            assertTrue(
                "缺因应点明目录不可读",
                (entry as OrbitEntryResult.Missing).reason.contains("satellites.json 不可读"),
            )
            return
        }

        val aKm = SatelliteTestAssets.firstNumber(json, "a_km")
        val catalogPeriodMin = SatelliteTestAssets.firstNumber(json, "period_min")

        if (aKm == null) {
            // 根数缺失：fromCatalog 落 OrbitEntryResult.Missing，reason 点名首个缺失根数 a_km。
            val entry = OrbitalElements.fromCatalog(
                sourceAvailable = true,
                aKm = null, e = null, iDeg = null, raanDeg = null,
                argpDeg = null, m0Deg = null, epochUtcMillis = null,
            )
            assertTrue(entry is OrbitEntryResult.Missing)
            assertTrue(
                "缺因应点明 a_km",
                (entry as OrbitEntryResult.Missing).reason.contains("a_km"),
            )
            return
        }

        val periodResult = SatelliteOrbitMath.periodCheck(aKm, catalogPeriodMin)
        if (periodResult is PeriodCheckResult.CatalogMissing) {
            // period_min 缺失：periodCheck 落 CatalogMissing，reason 点名 period_min。
            assertTrue(
                "缺因应点明 period_min",
                periodResult.reason.contains("period_min"),
            )
            return
        }

        val n = sqrt(SatelliteOrbitMath.GM_KM3_PER_S2 / (aKm * aKm * aKm))
        val ourPeriodMin = (2.0 * Math.PI / n) / 60.0
        val relError = abs(ourPeriodMin - catalogPeriodMin!!) / catalogPeriodMin!!
        assertTrue("周期 实得 $ourPeriodMin 目录 $catalogPeriodMin，相对误差 $relError", relError < 0.01)
    }
}
