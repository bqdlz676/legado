package io.legado.app.core.a2.frustum2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * frustum2 三件（Plane / Cull / FrustumStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：向外法向，内部满足 n·p ≤ distance；距离 ≤0 或法向零长判
 * invalid；法向偏离单位长标 renormalized 并归一；球完全在外 OUTSIDE 剔除、完全在内
 * INSIDE 保留、跨越 INTERSECT 保留；负半径判 invalid 取 0。
 */
class Frustum2Test {

    /** 正常：单位法向平面原样保留，不标 renormalized。 */
    @Test
    fun unitNormalKeptAsIs() {
        val plane = PlaneFactory.make(1.0, 0.0, 0.0, 5.0)
        assertFalse(plane.invalid)
        assertFalse(plane.renormalized)
        assertEquals(5.0, plane.distance, 1e-9)
    }

    /** 边界：法向未归一（2,0,0）被重新单位化，标 renormalized。 */
    @Test
    fun unnormalizedPlaneIsRenormalized() {
        val plane = PlaneFactory.make(2.0, 0.0, 0.0, 5.0)
        assertTrue(plane.renormalized)
        assertEquals(1.0, plane.nx, 1e-9)
        assertFalse(plane.invalid)
    }

    /** 非法：距离 0 判 invalid，距离兜底 0。 */
    @Test
    fun zeroDistanceIsInvalid() {
        val plane = PlaneFactory.make(1.0, 0.0, 0.0, 0.0)
        assertTrue(plane.invalid)
        assertEquals(0.0, plane.distance, 1e-9)
    }

    /** 非法：负距离判 invalid。 */
    @Test
    fun negativeDistanceIsInvalid() {
        val plane = PlaneFactory.make(1.0, 0.0, 0.0, -1.0)
        assertTrue(plane.invalid)
    }

    /** 非法：零长法向判 invalid。 */
    @Test
    fun zeroNormalIsInvalid() {
        val plane = PlaneFactory.make(0.0, 0.0, 0.0, 5.0)
        assertTrue(plane.invalid)
    }

    /** 正常：60° 视场、近 1 远 100 出六平面，近远面距离为正。 */
    @Test
    fun frustumBuildsSixPlanes() {
        val planes = PlaneFactory.fromFrustum(60.0, 1.0, 1.0, 100.0)
        assertEquals(6, planes.size)
        assertFalse(planes.any { it.invalid })
        val near = planes.first { it.nz == 1.0 }
        val far = planes.first { it.nz == -1.0 }
        assertEquals(-1.0, near.distance, 1e-9)
        assertEquals(100.0, far.distance, 1e-9)
    }

    /** 非法：视场角 0 或远面不大于近面，六平面一律 invalid 占位。 */
    @Test
    fun degenerateFrustumAllInvalid() {
        val badFov = PlaneFactory.fromFrustum(0.0, 1.0, 1.0, 100.0)
        assertTrue(badFov.all { it.invalid })
        val badDepth = PlaneFactory.fromFrustum(60.0, 1.0, 10.0, 5.0)
        assertTrue(badDepth.all { it.invalid })
    }

    /** 正常：球心在视锥深处、半径小，判 INSIDE 保留。 */
    @Test
    fun deepSphereIsInside() {
        val planes = PlaneFactory.fromFrustum(60.0, 1.0, 1.0, 100.0)
        val result = FrustumCull.test(planes, 0.0, 0.0, -10.0, 0.5)
        assertEquals(Visibility.INSIDE, result.verdict)
        assertFalse(result.invalid)
    }

    /** 剔除：球心落在近裁剪面之后，判 OUTSIDE。 */
    @Test
    fun sphereBehindNearPlaneIsOutside() {
        val planes = PlaneFactory.fromFrustum(60.0, 1.0, 1.0, 100.0)
        val result = FrustumCull.test(planes, 0.0, 0.0, 2.0, 0.5)
        assertEquals(Visibility.OUTSIDE, result.verdict)
    }

    /** 边界：球与近裁剪面相切跨越，判 INTERSECT 保留。 */
    @Test
    fun sphereCrossingPlaneIsIntersect() {
        val planes = PlaneFactory.fromFrustum(60.0, 1.0, 1.0, 100.0)
        val result = FrustumCull.test(planes, 0.0, 0.0, -1.5, 1.0)
        assertEquals(Visibility.INTERSECT, result.verdict)
    }

    /** 非法：负半径判 invalid，兜底取 0，不把内球反号剔到外侧。 */
    @Test
    fun negativeRadiusIsInvalid() {
        val planes = PlaneFactory.fromFrustum(60.0, 1.0, 1.0, 100.0)
        val result = FrustumCull.test(planes, 0.0, 0.0, -10.0, -1.0)
        assertTrue(result.invalid)
        assertEquals(Visibility.INSIDE, result.verdict)
    }

    /** 边界：空平面列表保守判 INSIDE，不剔任何几何。 */
    @Test
    fun emptyPlaneListKeepsAll() {
        val result = FrustumCull.test(emptyList(), 0.0, 0.0, 0.0, 1.0)
        assertEquals(Visibility.INSIDE, result.verdict)
    }

    /** 正常：画像累计 outside / inside / intersect，剔除率按总数摊。 */
    @Test
    fun statsAccumulatesVerdictsAndRatio() {
        val recorder = FrustumStatsRecorder()
        val planes = PlaneFactory.fromFrustum(60.0, 1.0, 1.0, 100.0)
        recorder.recordCull(FrustumCull.test(planes, 0.0, 0.0, -10.0, 0.5))
        recorder.recordCull(FrustumCull.test(planes, 0.0, 0.0, 2.0, 0.5))
        recorder.recordCull(FrustumCull.test(planes, 0.0, 0.0, -1.5, 1.0))
        recorder.recordPlane(PlaneFactory.make(2.0, 0.0, 0.0, 5.0))
        recorder.recordPlane(PlaneFactory.make(0.0, 0.0, 0.0, 0.0))
        val stats = recorder.snapshot()
        assertEquals(3, stats.cullCount)
        assertEquals(1, stats.insideCount)
        assertEquals(1, stats.outsideCount)
        assertEquals(1, stats.intersectCount)
        assertEquals(1, stats.renormalizedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1.0 / 3.0, stats.rejectRatio, 1e-9)
    }

    /** 边界：空基线计数归零、剔除率 0。 */
    @Test
    fun emptyBaselineIsAllZero() {
        val empty = FrustumStats.Empty
        assertEquals(0L, empty.cullCount)
        assertEquals(0.0, empty.rejectRatio, 1e-9)
    }
}
