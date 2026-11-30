package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 投影 / 经纬度 / 大圆 / 剔除内核单测：覆盖跨 180° 经线、南北极点、圆盘内外反投影、背面半球剔除。
 */
class GlobeProjectionTest {

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `longitude wraps across 180 meridian both directions`() {
        // 跨经线 180°：东经 181° 回绕为西经 -179°；西经 -181° 回绕为东经 179°。
        assertNear(-179.0, GlobeProjection.wrapLng(181.0))
        assertNear(179.0, GlobeProjection.wrapLng(-181.0))
        assertNear(180.0, GlobeProjection.wrapLng(180.0))
        // NaN / 无穷兜底为 0，不产出非法经度。
        assertEquals(0.0, GlobeProjection.wrapLng(Double.NaN), 0.0)
        assertEquals(0.0, GlobeProjection.wrapLng(Double.POSITIVE_INFINITY), 0.0)
    }

    @Test
    fun `direction and latLng roundtrip on equator`() {
        val dir = GlobeProjection.direction(0.0, 90.0)
        // 赤道东经 90° 落在 +X 轴（旧 Geo.direction:38 口径）。
        assertNear(1.0, dir.x, 1e-9)
        assertNear(0.0, dir.y, 1e-9)
        assertNear(0.0, dir.z, 1e-9)

        val (lat, lng) = GlobeProjection.latLng(dir)
        assertNear(0.0, lat)
        assertNear(90.0, lng)
    }

    @Test
    fun `north pole has zero tangential components and inverse maps back`() {
        // 极点边界：经度在北极不产生切线方向，x / z 恒为 0。
        val north = GlobeProjection.direction(90.0, 45.0)
        assertNear(1.0, north.y, 1e-9)
        assertNear(0.0, north.x, 1e-9)
        assertNear(0.0, north.z, 1e-9)

        val (lat, lng) = GlobeProjection.latLng(GlobeVec3.UNIT_Y)
        assertNear(90.0, lat)
        assertNear(0.0, lng)
    }

    @Test
    fun `south pole points to negative y`() {
        val south = GlobeProjection.direction(-90.0, -120.0)
        assertNear(-1.0, south.y, 1e-9)
        assertNear(0.0, south.x, 1e-9)
        assertNear(0.0, south.z, 1e-9)

        val (lat, _) = GlobeProjection.latLng(GlobeVec3.UNIT_Y * -1.0)
        assertNear(-90.0, lat)
    }

    @Test
    fun `unproject outside disc returns null, center yields finite direction`() {
        val proj = GlobeProjectionTransform(viewportWidth = 100f, viewportHeight = 100f, radiusPx = 50f)
        // 圆盘之外：r² = 2 > 1，不凭空造点位。
        assertNull(proj.unproject(0f, 0f))
        // 圆心反投影有限且朝正面半球。
        val center = proj.unproject(50f, 50f)
        assertNotNull(center)
        assertTrue(center!!.z > 0.0)
    }

    @Test
    fun `projected front point visible and back hemisphere culled`() {
        val proj = GlobeProjectionTransform(100f, 100f, 50f)
        val front = proj.project(GlobeVec3.UNIT_Z)
        assertTrue(front.visible)

        val back = GlobeVec3.UNIT_Z * -1.0
        val decision = GlobeProjection.shouldCull(back, back, back)
        assertTrue(decision.culled)
        assertEquals(GlobeCullReason.BACK_HEMISPHERE, decision.reason)
    }

    @Test
    fun `great circle slerp stays unit on arc`() {
        val a = GlobeProjection.direction(0.0, 0.0)
        val b = GlobeProjection.direction(0.0, 90.0)
        val mid = GlobeProjection.greatCircleSlerp(a, b, 0.5)
        assertNear(1.0, mid.length, 1e-9)
        // 中点在赤道上，y ≈ 0。
        assertNear(0.0, mid.y, 1e-9)
    }
}
