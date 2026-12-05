package io.legado.app.core.observer

import io.legado.app.core.observer.ObserverSource.MANUAL
import io.legado.app.core.observer.ObserverSource.SENSOR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 通用观测者内核单测：四套投影正反解、跨 180° 经线、极区 ±89°、地平线以下剔除、
 * 无传感器降级、闭回误差 < 0.01°、球面背面剔除。
 */
class ObserverProjectionTest {

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-6) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    private fun observer(lat: Double, lng: Double, heading: Double = 0.0, pitch: Double = 0.0) =
        Observer.of(lat, lng, 0.0, 1_700_000_000_000L, heading, pitch, 0.0, SENSOR)

    // ───────────────────────────── Observer 值类型 ─────────────────────────────

    @Test
    fun `observer normalizes bounds on construction`() {
        val ob = Observer.of(95.0, 190.0, Double.NaN, 0L, 400.0, 120.0, 200.0, SENSOR)
        assertNear(90.0, ob.lat)
        assertNear(-170.0, ob.lng)
        assertEquals(0.0, ob.altM, 0.0)
        assertNear(40.0, ob.headingDeg)
        assertNear(90.0, ob.pitchDeg)
        assertNear(-160.0, ob.rollDeg)
    }

    @Test
    fun `derived copies keep other fields and normalize new inputs`() {
        val base = observer(30.0, 120.0, 30.0, 10.0)
        val utc = base.withUtc(1_700_000_001_000L)
        assertEquals(1_700_000_001_000L, utc.utcMillis)
        assertNear(30.0, utc.headingDeg)

        val oriented = base.withOrientation(200.0, -120.0, 45.0)
        assertNear(200.0, oriented.headingDeg)
        assertNear(-90.0, oriented.pitchDeg)
        assertNear(45.0, oriented.rollDeg)
        assertNear(30.0, oriented.lat)

        val positioned = base.withPosition(-80.0, -200.0, 1500.0)
        assertNear(-80.0, positioned.lat)
        assertNear(160.0, positioned.lng)
        assertNear(1500.0, positioned.altM)
        assertNear(30.0, positioned.headingDeg)
    }

    // ───────────────────────────── 球面投影 ─────────────────────────────

    @Test
    fun `sphere orthographic roundtrip recovers target near front hemisphere`() {
        val ob = observer(30.0, 120.0)
        val target = ObserverLatLng(35.0, 125.0)
        val p = SphereProjection.project(ob, target)
        assertTrue(p.visible)
        val back = SphereProjection.unproject(ob, p.nx, p.ny)
        assertNotNull(back)
        assertTrue(
            "闭回误差应 < 0.01°，实得 ${GeoMath.coordinateErrorDeg(target, back!!)}",
            GeoMath.coordinateErrorDeg(target, back) < 0.01,
        )
    }

    @Test
    fun `sphere culls back hemisphere and rejects outside disk`() {
        val ob = observer(0.0, 0.0)
        // 对跖点：在背面半球，必须剔除。
        val opposite = ObserverLatLng(0.0, 180.0)
        val p = SphereProjection.project(ob, opposite)
        assertFalse(p.visible)

        // 圆盘外坐标反演返回 null，不凭空造点位。
        assertNull(SphereProjection.unproject(ob, 1.5, 0.0))
        assertNull(SphereProjection.unproject(ob, Double.NaN, 0.0))
    }

    @Test
    fun `sphere perspective forward keeps front point visible`() {
        val ob = observer(45.0, -90.0)
        val target = ObserverLatLng(46.0, -89.0)
        val p = SphereProjection.project(ob, target, perspective = true, distanceRatio = 3.2)
        assertTrue(p.visible)
        assertTrue(p.nx.isFinite() && p.ny.isFinite())
    }

    // ───────────────────────────── 平面投影 ─────────────────────────────

    @Test
    fun `mercator roundtrip across mid latitudes and polar eighty nine`() {
        val ob = observer(20.0, 100.0)
        val cases = listOf(
            ObserverLatLng(0.0, 100.0),
            ObserverLatLng(45.0, -30.0),
            ObserverLatLng(-60.0, 150.0),
            ObserverLatLng(89.0, 20.0),
            ObserverLatLng(-89.0, -170.0),
        )
        for (target in cases) {
            val p = PlaneProjection.project(ob, target, PlaneCrs.MERCATOR)
            val back = PlaneProjection.unproject(p.x, p.y, PlaneCrs.MERCATOR)
            assertNotNull(back)
            assertTrue(
                "墨卡托闭回超差：$target → $back",
                GeoMath.coordinateErrorDeg(target, back!!) < 0.01,
            )
        }
    }

    @Test
    fun `equirectangular roundtrip recovers coordinates`() {
        val ob = observer(0.0, 0.0)
        val target = ObserverLatLng(-23.5, 77.0)
        val p = PlaneProjection.project(ob, target, PlaneCrs.EQUIRECT)
        val back = PlaneProjection.unproject(p.x, p.y, PlaneCrs.EQUIRECT)
        assertNotNull(back)
        assertTrue(GeoMath.coordinateErrorDeg(target, back!!) < 0.01)
    }

    @Test
    fun `plane projection unwraps date line without breaking`() {
        // 观测者在西经 179°，目标在东经 179.5°：跨换日线，平面经度必须走连续支。
        val ob = observer(0.0, -179.0)
        val target = ObserverLatLng(0.0, 179.5)
        val p = PlaneProjection.project(ob, target, PlaneCrs.EQUIRECT)
        // 解绕后目标经度在参考经度西侧 1.5° 邻域，而不是跳到 +358.5°。
        assertTrue(abs(p.unwrappedLng - (-180.5)) < 1e-9)
        val back = PlaneProjection.unproject(p.x, p.y, PlaneCrs.EQUIRECT)
        assertNotNull(back)
        assertNear(179.5, back!!.lng)
    }

    @Test
    fun `plane unproject guards nonfinite input`() {
        assertNull(PlaneProjection.unproject(Double.NaN, 0.0, PlaneCrs.MERCATOR))
        assertNull(PlaneProjection.unproject(0.0, Double.POSITIVE_INFINITY, PlaneCrs.EQUIRECT))
    }

    // ───────────────────────────── 天球投影 ─────────────────────────────

    @Test
    fun `sky bearing points east and north`() {
        val ob = observer(0.0, 0.0)
        val east = SkyProjection.horizon(ob, ObserverLatLng(0.0, 10.0))
        assertNear(90.0, east.azDeg, 1e-4)
        val north = SkyProjection.horizon(ob, ObserverLatLng(10.0, 0.0))
        assertNear(0.0, north.azDeg, 1e-4)
        assertTrue(east.rangeKm > 0.0)
    }

    @Test
    fun `sky device coordinates subtract observer heading and pitch`() {
        val ob = observer(30.0, 120.0, heading = 45.0, pitch = 5.0)
        val target = ObserverLatLng(31.0, 121.0)
        val sky = SkyProjection.horizon(ob, target)
        assertNear(GeoMath.wrap360(sky.azDeg - 45.0), sky.deviceAzDeg, 1e-9)
        assertNear((sky.elDeg - 5.0).coerceIn(-90.0, 90.0), sky.deviceElDeg, 1e-9)
    }

    @Test
    fun `sky inverse destination closes back to target`() {
        val ob = observer(30.0, 120.0)
        val target = ObserverLatLng(33.0, 124.0)
        val sky = SkyProjection.horizon(ob, target)
        val back = SkyProjection.unhorizon(ob, sky.azDeg, sky.elDeg, sky.rangeKm)
        assertTrue(
            "天球闭回超差：$target → $back",
            GeoMath.coordinateErrorDeg(target, back) < 0.01,
        )
    }

    @Test
    fun `sky zero range falls back to observer itself`() {
        val ob = observer(10.0, 20.0)
        val back = SkyProjection.unhorizon(ob, 90.0, 0.0, 0.0)
        assertNear(10.0, back.lat)
        assertNear(20.0, back.lng)
    }

    // ───────────────────────────── 第一人称地形 ─────────────────────────────

    @Test
    fun `horizon dip deepens and range grows with altitude`() {
        val sea = TerrainProjection.horizonDipDeg(0.0)
        val high = TerrainProjection.horizonDipDeg(1000.0)
        assertEquals(0.0, sea, 1e-9)
        assertTrue(high < 0.0)
        assertTrue(TerrainProjection.horizonRangeKm(0.0) < TerrainProjection.horizonRangeKm(1000.0))
        assertTrue(TerrainProjection.horizonRangeKm(1000.0) > 0.0)
    }

    @Test
    fun `curvature culls targets below geometric horizon`() {
        assertTrue(TerrainProjection.isBelowCurvature(-2.0, 100.0))
        assertFalse(TerrainProjection.isBelowCurvature(5.0, 100.0))
    }

    @Test
    fun `ground samples lay out three azimuths per range and flag visibility`() {
        val ob = observer(30.0, 120.0)
        val samples = TerrainProjection.groundSamples(ob, 90.0, 60.0, listOf(5.0, 20.0))
        assertEquals(6, samples.size)
        for (s in samples) {
            assertTrue(s.lat in -90.0..90.0)
            assertTrue(s.lng > -180.0 && s.lng <= 180.0)
            assertTrue(s.rangeKm > 0.0)
        }
    }

    @Test
    fun `ground sample destination matches sky inverse`() {
        val ob = observer(0.0, 0.0)
        val point = TerrainProjection.sampleGround(ob, 135.0, 300.0)
        val viaSky = SkyProjection.unhorizon(ob, 135.0, 0.0, 300.0)
        assertNear(point.lat, viaSky.lat, 1e-6)
        assertNear(point.lng, viaSky.lng, 1e-6)
    }

    // ───────────────────────────── 一致性校验 ─────────────────────────────

    @Test
    fun `consistency report passes under 001 degree on ordinary target`() {
        val ob = observer(35.0, 110.0)
        val target = ObserverLatLng(36.0, 111.0)
        val report = ObserverConsistency.check(ob, target)
        assertTrue(report.passed)
        assertTrue(report.maxErrorDeg < 0.01)
        assertEquals(4, report.entries.size)
        assertTrue(report.entries.all { it.reachable })
    }

    @Test
    fun `consistency holds near polar eighty nine both hemispheres`() {
        val ob = observer(0.0, 0.0)
        for (target in listOf(ObserverLatLng(89.0, 45.0), ObserverLatLng(-89.0, -120.0))) {
            val report = ObserverConsistency.check(ob, target)
            assertTrue("极区闭回失败：$target", report.entries.filter { it.name == "plane-mercator" || it.name == "plane-equirect" }.all { it.reachable })
        }
    }

    // ───────────────────────────── 无传感器兜底 ─────────────────────────────

    @Test
    fun `no sensor fallback degrades to manual and never returns null`() {
        // 直构快照：工厂 `of` 会把非有限姿态回零，缺失信号须在进兜底前保留为 NaN。
        val broken = Observer(20.0, 30.0, 0.0, 0L, Double.NaN, Double.NaN, 0.0, SENSOR)
        val result = ObserverFallback.noSensorFallback(broken)
        assertNotNull(result.observer)
        assertTrue(result.degraded)
        assertEquals(MANUAL, result.observer.source)
        assertNear(0.0, result.observer.headingDeg)
        assertNear(0.0, result.observer.pitchDeg)
        assertTrue(result.notes.isNotEmpty())

        // 兜底后四套投影仍全部可调用，不抛异常。
        val target = ObserverLatLng(21.0, 31.0)
        assertNotNull(SphereProjection.project(result.observer, target))
        assertNotNull(PlaneProjection.project(result.observer, target, PlaneCrs.EQUIRECT))
        assertNotNull(SkyProjection.horizon(result.observer, target))
        assertTrue(TerrainProjection.groundSamples(result.observer, 0.0, 30.0, listOf(5.0)).isNotEmpty())
    }

    @Test
    fun `finite observer passes fallback through without degrading`() {
        val ok = observer(20.0, 30.0, 15.0, 5.0)
        val result = ObserverFallback.noSensorFallback(ok)
        assertFalse(result.degraded)
        assertEquals(SENSOR, result.observer.source)
        assertNear(15.0, result.observer.headingDeg)
    }

    @Test
    fun `projections are deterministic across repeated calls`() {
        val ob = observer(12.0, 78.0)
        val target = ObserverLatLng(13.0, 79.0)
        val first = SkyProjection.horizon(ob, target)
        val second = SkyProjection.horizon(ob, target)
        assertNear(first.azDeg, second.azDeg)
        assertNear(first.elDeg, second.elDeg)
        assertNear(first.rangeKm, second.rangeKm)

        val p1 = PlaneProjection.project(ob, target, PlaneCrs.MERCATOR)
        val p2 = PlaneProjection.project(ob, target, PlaneCrs.MERCATOR)
        assertNear(p1.x, p2.x)
        assertNear(p1.y, p2.y)
    }

    @Test
    fun `coordinate error wraps longitude short arc across date line`() {
        val a = ObserverLatLng(0.0, 179.9)
        val b = ObserverLatLng(0.0, -179.9)
        assertTrue(GeoMath.coordinateErrorDeg(a, b) < 0.3)
    }

    @Test
    fun `hypot sanity keeps error metric two dimensional`() {
        val e = hypot(3.0, 4.0)
        assertNear(5.0, e)
    }
}
