package io.legado.app.core.map3d.project

import io.legado.app.core.map3d.terrain.ElevationField
import io.legado.app.core.map3d.terrain.LodTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * map3d/project 纯计算单测（纯 JVM，JUnit4）。
 * 覆盖：针孔投影坐标、屏幕 y 取反、近平面含等号剔除、非法坐标剔除、
 * 地形叠加取高、反查命中 / 阈值含等号 / 不命中 / 并列保先、帧留痕基线与总账。
 */
class ProjectComputeTest {

    private fun projector() = ProjectPoint(100.0, 100.0, 50.0, 1.0)

    private fun field() = ElevationField.create(
        listOf(listOf(0.0, 10.0), listOf(10.0, 20.0)),
        west = 0.0,
        east = 100.0,
        north = 50.0,
        south = 0.0,
        fallbackConstant = 0.0,
    )

    @Test
    fun `project front point to screen`() {
        val r = projector().project(Map3dVec3(1.0, 1.0, 2.0))
        assertTrue(r is Projection.Projected)
        val p = r as Projection.Projected
        assertEquals(75.0, p.xPx, 1e-9)
        assertEquals(25.0, p.yPx, 1e-9)
        assertEquals(2.0, p.depth, 1e-9)
        assertTrue(p.visible)
    }

    @Test
    fun `screen y flips world y`() {
        val p = projector().project(Map3dVec3(1.0, -1.0, 2.0)) as Projection.Projected
        assertEquals(75.0, p.xPx, 1e-9)
        assertEquals(75.0, p.yPx, 1e-9)
    }

    @Test
    fun `near plane culls inclusive boundary`() {
        assertTrue(projector().project(Map3dVec3(0.0, 0.0, 1.0)) is Projection.Culled)
        assertTrue(projector().project(Map3dVec3(0.0, 0.0, 0.5)) is Projection.Culled)
        val c = projector().project(Map3dVec3(0.0, 0.0, 1.0)) as Projection.Culled
        assertEquals(CullReason.NEAR_PLANE, c.reason)
    }

    @Test
    fun `non finite point invalid`() {
        val c = projector().project(Map3dVec3(Double.NaN, 0.0, 2.0)) as Projection.Culled
        assertEquals(CullReason.INVALID, c.reason)
    }

    @Test
    fun `overlay samples raised terrain height`() {
        val overlay = TerrainOverlay(field())
        val pt = overlay.terrainPoint(TerrainMarker(25.0, 50.0))
        assertEquals(10.0, pt.y, 1e-9)
        assertEquals(0.0, pt.x, 1e-9)
        assertEquals(0.0, pt.z, 1e-9)
    }

    @Test
    fun `overlay out of range clamps plane coords`() {
        val pt = TerrainOverlay(field()).terrainPoint(TerrainMarker(999.0, -999.0))
        assertTrue(pt.x >= -0.5 && pt.x <= 0.5)
        assertTrue(pt.z >= -0.5 && pt.z <= 0.5)
    }

    @Test
    fun `pick hits nearest within threshold`() {
        val markers = listOf(ScreenMarker(0, 10.0, 10.0), ScreenMarker(1, 20.0, 10.0))
        val hit = MarkerPicker.pick(10.0, 10.0, markers, 5.0)
        assertTrue(hit != null)
        assertEquals(0, hit!!.index)
        assertEquals(0.0, hit.distancePx, 1e-9)
    }

    @Test
    fun `pick threshold inclusive boundary`() {
        val markers = listOf(ScreenMarker(3, 15.0, 10.0))
        val hit = MarkerPicker.pick(10.0, 10.0, markers, 5.0)
        assertTrue(hit != null)
        assertEquals(3, hit!!.index)
    }

    @Test
    fun `pick misses outside threshold`() {
        val markers = listOf(ScreenMarker(1, 30.0, 10.0))
        assertNull(MarkerPicker.pick(10.0, 10.0, markers, 5.0))
        assertNull(MarkerPicker.pick(10.0, 10.0, emptyList(), 5.0))
        assertNull(MarkerPicker.pick(Double.NaN, 10.0, markers, 5.0))
        assertNull(MarkerPicker.pick(10.0, 10.0, markers, -1.0))
    }

    @Test
    fun `pick tie keeps first`() {
        val markers = listOf(ScreenMarker(7, 0.0, 10.0), ScreenMarker(9, 0.0, -10.0))
        val hit = MarkerPicker.pick(0.0, 0.0, markers, 20.0)
        assertEquals(7, hit!!.index)
    }

    @Test
    fun `frame trace baseline and totals`() {
        val empty = FrameTrace.empty(LodTier.MID)
        assertEquals(0, empty.visibleCells)
        assertEquals(0, empty.culledCount)
        assertEquals(0, empty.totalCells)
        val trace = FrameTrace(LodTier.NEAR, 120, 8, downgraded = true)
        assertEquals(128, trace.totalCells)
        assertTrue(trace.downgraded)
    }
}
