package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * 河流箭头贴地几何内核单测：主路径、多段链、朝向、退化段、点不足、高程缺失、
 * 视口外、投影不可用、点数不齐、非法视口十条边界逐条收口到 sealed 分型。
 */
class RiverArrowGeometryTest {

    private fun frontTransform() =
        GlobeProjectionTransform(viewportWidth = 400f, viewportHeight = 400f, radiusPx = 180f)

    private fun waypoint(lat: Double, lng: Double) = RiverWaypoint(lat = lat, lng = lng)

    private fun snapshot(vararg elev: Double?) =
        RiverHeightSnapshot(available = true, elevationsM = elev.toList())

    private fun assertNear(actual: Double, expected: Double, eps: Double = 1e-9) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }

    @Test
    fun `single front segment produces one ground arrow`() {
        val waypoints = listOf(waypoint(0.0, 0.0), waypoint(0.0, 1.5))
        val result = RiverArrowGeometry.produce(waypoints, snapshot(100.0, 120.0), frontTransform())

        val produced = result as? RiverArrowResult.Produced
        assertTrue("主路径应 Produced，实得 $result", produced != null)
        val arrows = produced!!.arrows
        assertEquals(1, arrows.size)
        val arrow = arrows.first()
        assertEquals(0, arrow.segmentIndex)
        assertTrue(arrow.screen.visible)
        assertTrue(arrow.lengthKm > 0.0)
        assertTrue(arrow.lengthKm <= RiverArrowGeometry.MAX_ARROW_LENGTH_KM)
        assertEquals(RiverArrowGeometry.ARROW_LIFT_M, arrow.liftOffsetM, 1e-9)
        assertNear(110.0, arrow.terrainElevationM, 1e-9)
    }

    @Test
    fun `multi segment chain emits arrows on every valid segment`() {
        val waypoints = listOf(
            waypoint(0.0, 0.0),
            waypoint(0.0, 1.5),
            waypoint(1.0, 3.0),
        )
        val result = RiverArrowGeometry.produce(
            waypoints,
            snapshot(100.0, 120.0, 140.0),
            frontTransform(),
        )

        val produced = result as? RiverArrowResult.Produced
        assertTrue("两段有效链应 Produced，实得 $result", produced != null)
        val segmentIndices = produced!!.arrows.map { it.segmentIndex }.toSet()
        assertTrue("应覆盖第 0 段", segmentIndices.contains(0))
        assertTrue("应覆盖第 1 段", segmentIndices.contains(1))
        assertTrue("两段各至少一支箭头", produced.arrows.size >= 2)
    }

    @Test
    fun `eastward equator segment heading points east azimuth pi over two`() {
        val waypoints = listOf(waypoint(0.0, 0.0), waypoint(0.0, 5.0))
        val result = RiverArrowGeometry.produce(waypoints, snapshot(80.0, 90.0), frontTransform())

        val produced = result as? RiverArrowResult.Produced
        assertTrue("应 Produced，实得 $result", produced != null)
        val arrow = produced!!.arrows.first()
        // 赤道上向东流：切线朝东，方位角 = 东 = π/2。
        assertNear(PI / 2.0, arrow.azimuthRad, 1e-2)
        assertTrue(arrow.tangent.length > 0.99)
    }

    @Test
    fun `degenerate zero length segment skips whole chain`() {
        val waypoints = listOf(waypoint(30.0, 40.0), waypoint(30.0, 40.0))
        val result = RiverArrowGeometry.produce(waypoints, snapshot(100.0, 100.0), frontTransform())

        val skipped = result as? RiverArrowResult.Skipped
        assertTrue("零长度段应 Skipped，实得 $result", skipped != null)
        assertTrue(skipped!!.reason.contains("退化"))
    }

    @Test
    fun `fewer than two waypoints is insufficient data`() {
        val waypoints = listOf(waypoint(0.0, 0.0))
        val result = RiverArrowGeometry.produce(waypoints, snapshot(100.0), frontTransform())

        val insufficient = result as? RiverArrowResult.InsufficientData
        assertTrue("点不足应 InsufficientData，实得 $result", insufficient != null)
        assertTrue(insufficient!!.reason.contains("2 个"))
    }

    @Test
    fun `unavailable elevation snapshot is insufficient data`() {
        val waypoints = listOf(waypoint(0.0, 0.0), waypoint(0.0, 1.5))
        val missing = RiverHeightSnapshot(available = false, elevationsM = listOf(100.0, 120.0))
        val result = RiverArrowGeometry.produce(waypoints, missing, frontTransform())

        val insufficient = result as? RiverArrowResult.InsufficientData
        assertTrue("快照不可用应 InsufficientData，实得 $result", insufficient != null)
        assertTrue(insufficient!!.reason.contains("高度快照"))
    }

    @Test
    fun `whole river behind viewport hemisphere is skipped`() {
        // 经度 ≈ 180°：方向 z 分量为负，落在背面半球，投影不可见。
        val waypoints = listOf(waypoint(0.0, 179.0), waypoint(0.0, 179.5))
        val result = RiverArrowGeometry.produce(waypoints, snapshot(100.0, 110.0), frontTransform())

        val skipped = result as? RiverArrowResult.Skipped
        assertTrue("背面整链应 Skipped，实得 $result", skipped != null)
        assertTrue(skipped!!.reason.contains("视口"))
    }

    @Test
    fun `null projection transform is insufficient data`() {
        val waypoints = listOf(waypoint(0.0, 0.0), waypoint(0.0, 1.5))
        val result = RiverArrowGeometry.produce(waypoints, snapshot(100.0, 120.0), null)

        val insufficient = result as? RiverArrowResult.InsufficientData
        assertTrue("投影不可用应 InsufficientData，实得 $result", insufficient != null)
        assertTrue(insufficient!!.reason.contains("投影"))
    }

    @Test
    fun `per endpoint missing elevation drops segment to insufficient data`() {
        val waypoints = listOf(waypoint(0.0, 0.0), waypoint(0.0, 1.5))
        val result = RiverArrowGeometry.produce(waypoints, snapshot(100.0, null), frontTransform())

        val insufficient = result as? RiverArrowResult.InsufficientData
        assertTrue("端点高程缺失应 InsufficientData，实得 $result", insufficient != null)
        assertTrue(insufficient!!.reason.contains("高程"))
    }

    @Test
    fun `elevation snapshot count mismatch is insufficient data`() {
        val waypoints = listOf(waypoint(0.0, 0.0), waypoint(0.0, 1.5))
        val mismatched = RiverHeightSnapshot(available = true, elevationsM = listOf(100.0))
        val result = RiverArrowGeometry.produce(waypoints, mismatched, frontTransform())

        val insufficient = result as? RiverArrowResult.InsufficientData
        assertTrue("点数不齐应 InsufficientData，实得 $result", insufficient != null)
        assertTrue(insufficient!!.reason.contains("不齐"))
    }

    @Test
    fun `invalid viewport radius is insufficient data`() {
        val waypoints = listOf(waypoint(0.0, 0.0), waypoint(0.0, 1.5))
        val badTransform = GlobeProjectionTransform(400f, 400f, radiusPx = 0f)
        val result = RiverArrowGeometry.produce(waypoints, snapshot(100.0, 120.0), badTransform)

        val insufficient = result as? RiverArrowResult.InsufficientData
        assertTrue("视口非法应 InsufficientData，实得 $result", insufficient != null)
        assertTrue(insufficient!!.reason.contains("视口"))
    }
}
