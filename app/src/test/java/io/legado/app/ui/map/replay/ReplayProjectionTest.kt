package io.legado.app.ui.map.replay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回放平面投影单测（纯 JVM，切片-07 软渲染兜底）：空锚点回落画布中心、
 * 点位落进画布内、纬度北在上、单点退化不抛异常。
 */
class ReplayProjectionTest {

    private val viewportW = 300f
    private val viewportH = 200f
    private val padding = 18f

    @Test
    fun `空锚点投影回落画布中心`() {
        val proj = ReplayProjection.from(emptyList(), viewportW, viewportH, padding)
        val p = proj.project(LatLng(0.0, 0.0))
        assertEquals(viewportW / 2, p.x, 1e-3f)
        assertEquals(viewportH / 2, p.y, 1e-3f)
    }

    @Test
    fun `点位投影落在画布留白内且北在上`() {
        val south = LatLng(35.0, 112.0)
        val north = LatLng(36.0, 113.0)
        val proj = ReplayProjection.from(listOf(south, north), viewportW, viewportH, padding)

        val southP = proj.project(south)
        val northP = proj.project(north)

        assertTrue("南点 x 越界", southP.x in padding..viewportW - padding)
        assertTrue("南点 y 越界", southP.y in padding..viewportH - padding)
        assertTrue("北点 x 越界", northP.x in padding..viewportW - padding)
        assertTrue("北点 y 越界", northP.y in padding..viewportH - padding)
        // 北在上：北纬点位屏幕 y 更小。
        assertTrue("北点应在南点上方", northP.y < southP.y)
    }

    @Test
    fun `单点退化投影不抛异常且落在画布内`() {
        val proj = ReplayProjection.from(listOf(LatLng(35.5, 112.5)), viewportW, viewportH, padding)
        val p = proj.project(LatLng(35.5, 112.5))
        assertTrue(p.x in 0f..viewportW)
        assertTrue(p.y in 0f..viewportH)
    }
}
