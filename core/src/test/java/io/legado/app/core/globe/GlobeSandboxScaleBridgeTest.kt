package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 统一坐标与尺度连续裁决单测：平面 ↔ 球面往返误差、zoom→LOD 档位与逐档推进、
 * 交接带权重单调首尾 0/1、双路径残差与收敛判定、五类 sealed 边界分支。
 */
class GlobeSandboxScaleBridgeTest {

    private fun resolve(
        plane: PlanePoint? = null,
        sphere: SpherePoint? = null,
        zoom: Double = 2.0,
        radius: Double = 100.0,
        width: Int = 800,
        height: Int = 600,
    ): ScaleBridgeResult = GlobeSandboxScaleBridge.resolve(
        BridgeRequest(plane, sphere, zoom, radius, width, height),
    )

    private fun resolved(r: ScaleBridgeResult): ScaleBridgeResult.Resolved =
        r as ScaleBridgeResult.Resolved

    private fun levelIndex(level: GlobeLodLevel): Int = when (level) {
        GlobeLodLevel.LOD0 -> 0
        GlobeLodLevel.LOD1 -> 1
        GlobeLodLevel.LOD2 -> 2
    }

    // ─────────────────────────── 平面 ↔ 球面映射 ───────────────────────────

    @Test
    fun `plane center maps to equator prime meridian`() {
        val g = GlobeSandboxScaleBridge.planeToSphere(150.0, 150.0)
        assertEquals(0.0, g.lat, 1e-9)
        assertEquals(0.0, g.lng, 1e-9)
    }

    @Test
    fun `plane top edge maps to north pole`() {
        val g = GlobeSandboxScaleBridge.planeToSphere(150.0, 0.0)
        assertEquals(90.0, g.lat, 1e-9)
    }

    @Test
    fun `plane right edge maps to 180 longitude`() {
        val g = GlobeSandboxScaleBridge.planeToSphere(300.0, 150.0)
        assertEquals(180.0, g.lng, 1e-9)
    }

    @Test
    fun `plane to sphere and back round trips within tolerance`() {
        val points = listOf(
            PlanePoint(120.0, 200.0),
            PlanePoint(45.0, 70.0),
            PlanePoint(260.0, 250.0),
            PlanePoint(150.0, 150.0),
        )
        for (p in points) {
            val sphere = GlobeSandboxScaleBridge.planeToSphere(p.x, p.y)
            val back = GlobeSandboxScaleBridge.sphereToPlane(sphere.lat, sphere.lng)
            assertEquals(p.x, back.x, 1e-5)
            assertEquals(p.y, back.y, 1e-5)
        }
    }

    @Test
    fun `sphere to plane and back round trips within tolerance`() {
        val points = listOf(
            GeoLatLng(30.0, -36.0),
            GeoLatLng(-45.0, 120.0),
            GeoLatLng(66.5, -179.9),
            GeoLatLng(0.0, 179.95),
        )
        for (g in points) {
            val plane = GlobeSandboxScaleBridge.sphereToPlane(g.lat, g.lng)
            val back = GlobeSandboxScaleBridge.planeToSphere(plane.x, plane.y)
            assertEquals(g.lat, back.lat, GlobeSandboxScaleBridge.ROUND_TRIP_TOL_DEG)
            val lngErr = abs(((back.lng - g.lng + 180.0) % 360.0) - 180.0)
            assertTrue(lngErr < GlobeSandboxScaleBridge.ROUND_TRIP_TOL_DEG)
        }
    }

    // ─────────────────────────── zoom → LOD 档位 ───────────────────────────

    @Test
    fun `lod picks global level at far zoom`() {
        assertEquals(GlobeLodLevel.LOD0, GlobeSandboxScaleBridge.lodForZoom(0.5))
    }

    @Test
    fun `lod picks continent level at mid zoom`() {
        assertEquals(GlobeLodLevel.LOD1, GlobeSandboxScaleBridge.lodForZoom(2.0))
    }

    @Test
    fun `lod picks near level at close zoom`() {
        assertEquals(GlobeLodLevel.LOD2, GlobeSandboxScaleBridge.lodForZoom(5.0))
    }

    @Test
    fun `lod never skips a tier across continuous zoom sweep`() {
        var prev = levelIndex(GlobeSandboxScaleBridge.lodForZoom(0.3))
        for (i in 1..200) {
            val zoom = 0.3 + i * (12.0 - 0.3) / 200.0
            val cur = levelIndex(GlobeSandboxScaleBridge.lodForZoom(zoom))
            assertTrue(abs(cur - prev) <= 1)
            prev = cur
        }
    }

    @Test
    fun `tier maps four semantic bands`() {
        assertEquals(ScaleTier.GLOBAL, GlobeSandboxScaleBridge.tierForZoom(0.5))
        assertEquals(ScaleTier.CONTINENT, GlobeSandboxScaleBridge.tierForZoom(2.0))
        assertEquals(ScaleTier.REGION, GlobeSandboxScaleBridge.tierForZoom(5.0))
        assertEquals(ScaleTier.BATTLE, GlobeSandboxScaleBridge.tierForZoom(20.0))
    }

    // ─────────────────────────── 交接带 morph 权重 ───────────────────────────

    @Test
    fun `weight is zero below far band`() {
        assertEquals(0.0, GlobeSandboxScaleBridge.morphWeight(0.4), 1e-9)
    }

    @Test
    fun `weight is one above near band`() {
        assertEquals(1.0, GlobeSandboxScaleBridge.morphWeight(3.5), 1e-9)
    }

    @Test
    fun `weight stays half in steady middle`() {
        assertEquals(0.5, GlobeSandboxScaleBridge.morphWeight(2.0), 1e-9)
    }

    @Test
    fun `weight endpoints are exactly zero and one`() {
        val farEdge = GlobeSandboxScaleBridge.ZOOM_GLOBAL_MAX -
            GlobeSandboxScaleBridge.MORPH_BAND_ZOOM
        val nearEdge = GlobeSandboxScaleBridge.ZOOM_CONTINENT_MAX +
            GlobeSandboxScaleBridge.MORPH_BAND_ZOOM
        assertEquals(0.0, GlobeSandboxScaleBridge.morphWeight(farEdge), 1e-9)
        assertEquals(1.0, GlobeSandboxScaleBridge.morphWeight(nearEdge), 1e-9)
    }

    @Test
    fun `weight is monotone non decreasing across sweep`() {
        var prev = GlobeSandboxScaleBridge.morphWeight(0.3)
        for (i in 1..200) {
            val zoom = 0.3 + i * (12.0 - 0.3) / 200.0
            val cur = GlobeSandboxScaleBridge.morphWeight(zoom)
            assertTrue(cur >= prev - 1e-12)
            prev = cur
        }
    }

    @Test
    fun `weight stays within zero one across sweep`() {
        for (i in 0..200) {
            val zoom = 0.3 + i * 12.0 / 200.0
            val w = GlobeSandboxScaleBridge.morphWeight(zoom)
            assertTrue(w >= 0.0 && w <= 1.0)
        }
    }

    // ─────────────────────────── 双路径残差与收敛 ───────────────────────────

    @Test
    fun `identical paths converge with zero residual`() {
        val plane = PlanePoint(120.0, 200.0)
        val sphere = SpherePoint(-30.0, -36.0)
        val r = resolved(resolve(plane = plane, sphere = sphere))
        assertTrue(r.paired)
        assertEquals(0.0, r.residualDeg, 1e-9)
        assertTrue(r.converged)
    }

    @Test
    fun `conflicting paths exceed threshold and mark not converged`() {
        val plane = PlanePoint(150.0, 150.0)
        val sphere = SpherePoint(30.0, 0.0)
        val r = resolved(resolve(plane = plane, sphere = sphere))
        assertTrue(r.paired)
        assertEquals(30.0, r.residualDeg, 1e-9)
        assertFalse(r.converged)
    }

    @Test
    fun `cross date line residual uses shortest wrap`() {
        val a = GeoLatLng(0.0, 179.95)
        val b = GeoLatLng(0.0, -179.95)
        val residual = GlobeSandboxScaleBridge.residualDeg(a, b)
        assertEquals(0.1, residual, 1e-6)
    }

    @Test
    fun `single path reports not paired and nan residual`() {
        val r = resolved(resolve(sphere = SpherePoint(30.0, 0.0)))
        assertFalse(r.paired)
        assertTrue(r.residualDeg.isNaN())
        assertFalse(r.converged)
    }

    // ─────────────────────────── 退化 / 不足 / 不可受理 ───────────────────────────

    @Test
    fun `zero radius degrades`() {
        val r = resolve(sphere = SpherePoint(0.0, 0.0), radius = 0.0)
        assertTrue(r is ScaleBridgeResult.DegradedInput)
        assertEquals(
            DegradedReason.RADIUS_NON_POSITIVE,
            (r as ScaleBridgeResult.DegradedInput).reason,
        )
    }

    @Test
    fun `negative and zero zoom degrade`() {
        val neg = resolve(sphere = SpherePoint(0.0, 0.0), zoom = -1.0)
        val zero = resolve(sphere = SpherePoint(0.0, 0.0), zoom = 0.0)
        assertTrue(neg is ScaleBridgeResult.DegradedInput)
        assertTrue(zero is ScaleBridgeResult.DegradedInput)
        assertEquals(
            DegradedReason.ZOOM_NON_POSITIVE,
            (neg as ScaleBridgeResult.DegradedInput).reason,
        )
    }

    @Test
    fun `zero viewport degrades`() {
        val r = resolve(sphere = SpherePoint(0.0, 0.0), width = 0, height = 600)
        assertTrue(r is ScaleBridgeResult.DegradedInput)
        assertEquals(
            DegradedReason.VIEWPORT_NON_POSITIVE,
            (r as ScaleBridgeResult.DegradedInput).reason,
        )
    }

    @Test
    fun `nonfinite numeric degrades`() {
        val r = resolve(sphere = SpherePoint(0.0, 0.0), zoom = Double.NaN)
        assertTrue(r is ScaleBridgeResult.DegradedInput)
        assertEquals(
            DegradedReason.NONFINITE_NUMERIC,
            (r as ScaleBridgeResult.DegradedInput).reason,
        )
    }

    @Test
    fun `missing both paths is insufficient data`() {
        val r = resolve()
        assertTrue(r is ScaleBridgeResult.InsufficientData)
        assertEquals(
            InsufficientReason.NO_PATH,
            (r as ScaleBridgeResult.InsufficientData).reason,
        )
    }

    @Test
    fun `both paths out of range is unacceptable`() {
        val r = resolve(
            plane = PlanePoint(301.0, 150.0),
            sphere = SpherePoint(120.0, 0.0),
        )
        assertTrue(r is ScaleBridgeResult.Unacceptable)
        assertEquals(
            UnacceptableReason.CROSS_PATH_OUT_OF_RANGE,
            (r as ScaleBridgeResult.Unacceptable).reason,
        )
    }

    // ─────────────────────────── 越界分支回带值 ───────────────────────────

    @Test
    fun `latitude beyond pole clamps and reports out of range`() {
        val r = resolve(sphere = SpherePoint(120.0, 0.0))
        assertTrue(r is ScaleBridgeResult.OutOfRange)
        val oob = r as ScaleBridgeResult.OutOfRange
        assertEquals(OutOfRangeReason.LAT_OUT_OF_RANGE, oob.reason)
        assertEquals(90.0, oob.clampedLat, 1e-9)
    }

    @Test
    fun `longitude beyond 360 wraps and reports out of range`() {
        val r = resolve(sphere = SpherePoint(0.0, 400.0))
        assertTrue(r is ScaleBridgeResult.OutOfRange)
        val oob = r as ScaleBridgeResult.OutOfRange
        assertEquals(OutOfRangeReason.LNG_OUT_OF_RANGE, oob.reason)
        val wrappedLng = assertNotNull(oob.wrappedLng)
        assertEquals(40.0, wrappedLng, 1e-9)
    }

    @Test
    fun `plane coordinate beyond square clamps on out of range`() {
        val r = resolve(plane = PlanePoint(301.0, -2.0), sphere = SpherePoint(0.0, 0.0))
        assertTrue(r is ScaleBridgeResult.OutOfRange)
        val oob = r as ScaleBridgeResult.OutOfRange
        assertEquals(OutOfRangeReason.PLANE_OUT_OF_BOUNDS, oob.reason)
        val plane = assertNotNull(oob.plane)
        assertEquals(300.0, plane.x, 1e-9)
        assertEquals(0.0, plane.y, 1e-9)
    }

    // ─────────────────────────── 极点 / 极端输入 / 相机建议 ───────────────────────────

    @Test
    fun `north pole point marks polar and ignores longitude`() {
        val r = resolved(resolve(sphere = SpherePoint(90.0, 45.0)))
        assertTrue(r.polar)
        assertEquals(90.0, r.center.lat, 1e-9)
    }

    @Test
    fun `extreme zoom 1e6 resolves near level without crash`() {
        val r = resolved(resolve(sphere = SpherePoint(30.0, 0.0), zoom = 1e6))
        assertEquals(GlobeLodLevel.LOD2, r.lod)
        assertEquals(ScaleTier.BATTLE, r.tier)
    }

    @Test
    fun `camera suggestion carries unit direction and ratio`() {
        val r = resolved(resolve(sphere = SpherePoint(30.0, -36.0), zoom = 2.0))
        assertEquals(1.0, r.camera.direction.length, 1e-9)
        assertEquals(GlobeSandboxScaleBridge.zoomToRatio(2.0), r.camera.distanceRatio, 1e-9)
    }

    @Test
    fun `residual of two close sphere points stays under threshold`() {
        val a = GeoLatLng(30.0, 0.0)
        val b = GeoLatLng(30.2, 0.5)
        val residual = GlobeSandboxScaleBridge.residualDeg(a, b)
        assertTrue(residual <= GlobeSandboxScaleBridge.RESIDUAL_TOL_DEG)
        assertFalse(residual > GlobeSandboxScaleBridge.RESIDUAL_TOL_DEG)
    }

    @Test
    fun `residual matches planar hypot of lat and wrapped lng deltas`() {
        val a = GeoLatLng(-12.5, 60.0)
        val b = GeoLatLng(12.5, -60.0)
        val residual = GlobeSandboxScaleBridge.residualDeg(a, b)
        assertEquals(hypot(25.0, 120.0), residual, 1e-6)
    }
}
