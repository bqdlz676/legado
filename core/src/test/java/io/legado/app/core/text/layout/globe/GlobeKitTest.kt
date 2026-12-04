package io.legado.app.core.text.layout.globe

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地球仪大圆寻路单测（纯 JVM，只用 org.junit 与 kotlin.math）。
 *
 * 覆盖：纬度钳边 / 经度归一 / 非有限兜底 / 同点 / 对径 / haversine 已知值 /
 * 背面剔除三带 / 相机零向量 / 日期变更线拆分 / 段数回落与钳顶 / 统计对账与空仓归零。
 */
class GlobeKitTest {

    /** ① latDeg 超 ±90 钳边界并标 clamped。 */
    @Test
    fun `lat outside plus minus 90 is clamped`() {
        val north = SpherePoint.fromLatLon(95.0, 20.0)
        assertEquals(90.0, north.latDeg, 1e-12)
        assertTrue(GlobeFlag.CLAMPED in north.flags)

        val south = SpherePoint.fromLatLon(-120.0, 20.0)
        assertEquals(-90.0, south.latDeg, 1e-12)
        assertTrue(GlobeFlag.CLAMPED in south.flags)
    }

    /** ② lonDeg 归一到 [-180, 180) 并标 normalized。 */
    @Test
    fun `lon is normalized to range`() {
        val east = SpherePoint.fromLatLon(0.0, 200.0)
        assertEquals(-160.0, east.lonDeg, 1e-12)
        assertTrue(GlobeFlag.NORMALIZED in east.flags)

        val dateLine = SpherePoint.fromLatLon(0.0, 180.0)
        assertEquals(-180.0, dateLine.lonDeg, 1e-12)
        assertTrue(GlobeFlag.NORMALIZED in dateLine.flags)
    }

    /** ③ 非有限值判 invalid，返零向量并留痕。 */
    @Test
    fun `non finite input is invalid zero vector`() {
        val nan = SpherePoint.fromLatLon(Double.NaN, 30.0)
        assertTrue(GlobeFlag.INVALID in nan.flags)
        assertTrue(nan.vec.isZero)

        val inf = SpherePoint.fromLatLon(30.0, Double.POSITIVE_INFINITY)
        assertTrue(GlobeFlag.INVALID in inf.flags)
        assertTrue(inf.vec.isZero)
    }

    /** ④ 同点距离 0，标 samePoint，方位角无意义返 0。 */
    @Test
    fun `same point has zero distance and zero bearing`() {
        val a = SpherePoint.fromLatLon(30.0, 120.0)
        val b = SpherePoint.fromLatLon(30.0, 120.0)
        val result = GreatCircle.between(a, b)
        assertEquals(0.0, result.distanceKm, 1e-12)
        assertTrue(GlobeFlag.SAME_POINT in result.flags)
        assertEquals(0.0, result.bearingDeg, 1e-12)
    }

    /** ⑤ 对径点标 antipodal，距离接近 π×R，中点为零向量。 */
    @Test
    fun `antipodal point is flagged`() {
        val a = SpherePoint.fromLatLon(10.0, 20.0)
        val b = SpherePoint.fromLatLon(-10.0, -160.0)
        val result = GreatCircle.between(a, b)
        assertTrue(GlobeFlag.ANTIPODAL in result.flags)
        assertEquals(PI * GreatCircle.EARTH_RADIUS_KM, result.distanceKm, 1.0)
        assertTrue(result.midpoint.isZero)
        assertEquals(0.0, result.bearingDeg, 1e-12)
    }

    /** ⑥ haversine 距离与已知值一致（容许 1 km 误差）：赤道跨 90° 为四分之一大圆。 */
    @Test
    fun `haversine distance matches known value`() {
        val a = SpherePoint.fromLatLon(0.0, 0.0)
        val b = SpherePoint.fromLatLon(0.0, 90.0)
        val result = GreatCircle.between(a, b)
        val expected = PI * GreatCircle.EARTH_RADIUS_KM / 2.0
        assertEquals(expected, result.distanceKm, 1.0)
    }

    /** ⑦ 点积 <0 判 back、擦边判 edgeFade、>0.05 判 front。 */
    @Test
    fun `cull splits into back edge front`() {
        val camera = Vec3(0.0, 0.0, 1.0)

        assertEquals(GlobeFlag.BACK, Cull.evaluate(camera, Vec3(0.0, 0.0, -1.0)))

        assertEquals(GlobeFlag.EDGE_FADE, Cull.evaluate(camera, Vec3(0.0, 0.0, 0.05)))
        assertEquals(GlobeFlag.EDGE_FADE, Cull.evaluate(camera, Vec3(0.0, 0.0, -0.05)))

        assertEquals(GlobeFlag.FRONT, Cull.evaluate(camera, Vec3(0.0, 0.0, 0.9)))
    }

    /** ⑧ 相机矢量为零判 invalid。 */
    @Test
    fun `zero camera vector is invalid`() {
        assertEquals(
            GlobeFlag.INVALID,
            Cull.evaluate(Vec3.ZERO, Vec3(0.0, 0.0, 1.0)),
        )
    }

    /** ⑨ 跨日期变更线拆分，标 splitAtDateLine。 */
    @Test
    fun `path crossing date line is split`() {
        val a = SpherePoint.fromLatLon(0.0, 179.0)
        val b = SpherePoint.fromLatLon(0.0, -179.0)
        val result = Path.greatCircle(a, b, 8)
        assertTrue(GlobeFlag.SPLIT_AT_DATE_LINE in result.flags)
        assertEquals(9, result.points.size)
    }

    /** ⑩ segments <2 回落 2 标 assumed；>720 钳 720 标 clamped。 */
    @Test
    fun `segments below floor assumed and above cap clamped`() {
        val a = SpherePoint.fromLatLon(30.0, 120.0)
        val b = SpherePoint.fromLatLon(40.0, 130.0)

        val low = Path.greatCircle(a, b, 1)
        assertEquals(Path.MIN_SEGMENTS, low.effectiveSegments)
        assertTrue(GlobeFlag.ASSUMED in low.flags)

        val high = Path.greatCircle(a, b, 1000)
        assertEquals(Path.MAX_SEGMENTS, high.effectiveSegments)
        assertTrue(GlobeFlag.CLAMPED in high.flags)
    }

    /** ⑪ 统计与输入一致；Empty 归零。 */
    @Test
    fun `stats match recorded inputs and empty snapshot is zeroed`() {
        val stats = GlobeStats()

        val clamped = SpherePoint.fromLatLon(95.0, 200.0)
        stats.recordSphere(clamped)
        val invalidSphere = SpherePoint.fromLatLon(Double.NaN, 0.0)
        stats.recordSphere(invalidSphere)

        val same = GreatCircle.between(
            SpherePoint.fromLatLon(30.0, 120.0),
            SpherePoint.fromLatLon(30.0, 120.0),
        )
        stats.recordCircle(same)
        val anti = GreatCircle.between(
            SpherePoint.fromLatLon(10.0, 20.0),
            SpherePoint.fromLatLon(-10.0, -160.0),
        )
        stats.recordCircle(anti)

        stats.recordCull(GlobeFlag.BACK)
        stats.recordCull(GlobeFlag.EDGE_FADE)
        stats.recordCull(GlobeFlag.FRONT)
        stats.recordCull(GlobeFlag.INVALID)

        val a = SpherePoint.fromLatLon(0.0, 179.0)
        val b = SpherePoint.fromLatLon(0.0, -179.0)
        stats.recordPath(Path.greatCircle(a, b, 1))
        stats.recordPath(Path.greatCircle(a, b, 1000))

        val snapshot = stats.snapshot()
        assertEquals(2, snapshot.pointCount)
        assertEquals(2, snapshot.invalid)
        assertEquals(2, snapshot.clamped)
        assertEquals(1, snapshot.normalized)
        assertEquals(1, snapshot.samePoint)
        assertEquals(1, snapshot.antipodal)
        assertEquals(1, snapshot.back)
        assertEquals(1, snapshot.edgeFade)
        assertEquals(1, snapshot.front)
        assertEquals(2, snapshot.splitAtDateLine)
        assertEquals(1, snapshot.assumed)
        assertEquals(361.0, snapshot.averageSegments, 1e-9)
        assertTrue(snapshot.maxDistanceKm > 0.0)

        val empty = GlobeStatsSnapshot.EMPTY
        assertEquals(0, empty.pointCount)
        assertEquals(0.0, empty.averageDistanceKm, 1e-9)
        assertEquals(0.0, empty.maxDistanceKm, 1e-9)
        assertEquals(0.0, empty.averageSegments, 1e-9)
    }
}
