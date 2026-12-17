package io.legado.app.core.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 沙盘网格 A* 寻路单测（纯 JVM，fixture 手算网格）。
 *
 * 覆盖：直连最短、绕障穿缺口、起终同点、不可达直线兜底、确定性、边界钳制、
 * 陡坡避让、经纬度投影落界。
 */
class GridPathfinderTest {

    /** 全平地 cols×rows，无封禁。 */
    private fun flatGrid(cols: Int, rows: Int): TerrainGrid =
        TerrainGrid(cols, rows, DoubleArray(cols * rows) { 0.0 })

    @Test
    fun `open grid takes diagonal shortest route`() {
        val grid = flatGrid(10, 10)
        val route = GridPathfinder.find(GridNode(0, 0), GridNode(9, 9), grid)
        assertFalse(route.fallback)
        // 对角直通：节点数 = 步数 + 1，且每步位移不超过一格。
        assertEquals(10, route.nodes.size)
        for (i in 1 until route.nodes.size) {
            val dx = route.nodes[i].x - route.nodes[i - 1].x
            val dy = route.nodes[i].y - route.nodes[i - 1].y
            assertTrue(kotlin.math.abs(dx) <= 1 && kotlin.math.abs(dy) <= 1)
        }
        assertEquals(GridNode(0, 0), route.nodes.first())
        assertEquals(GridNode(9, 9), route.nodes.last())
    }

    @Test
    fun `wall with gap routes through gap`() {
        val cols = 9
        val rows = 9
        val blocked = BooleanArray(cols * rows) { false }
        // 横向封锁墙 y=4，仅 x=4 留缺口。
        for (x in 0 until cols) {
            if (x != 4) blocked[4 * cols + x] = true
        }
        val grid = TerrainGrid(cols, rows, DoubleArray(cols * rows) { 0.0 }, blocked)
        val route = GridPathfinder.find(GridNode(0, 0), GridNode(8, 8), grid)
        assertFalse(route.fallback)
        // 穿越封锁墙必走缺口 (4,4)；路径上不出现任何封禁格。
        assertTrue(route.nodes.contains(GridNode(4, 4)))
        for (node in route.nodes) {
            assertFalse(grid.blockedAt(node.x, node.y))
        }
    }

    @Test
    fun `same start end returns single node`() {
        val grid = flatGrid(8, 8)
        val route = GridPathfinder.find(GridNode(3, 5), GridNode(3, 5), grid)
        assertFalse(route.fallback)
        assertEquals(1, route.nodes.size)
        assertEquals(GridNode(3, 5), route.nodes.first())
        assertEquals(0, route.expandedCount)
    }

    @Test
    fun `unreachable behind sealed wall falls back to straight line`() {
        val cols = 9
        val rows = 9
        val blocked = BooleanArray(cols * rows) { false }
        // 整墙封死，无缺口。
        for (x in 0 until cols) blocked[4 * cols + x] = true
        val grid = TerrainGrid(cols, rows, DoubleArray(cols * rows) { 0.0 }, blocked)
        val route = GridPathfinder.find(GridNode(0, 0), GridNode(8, 8), grid)
        assertTrue(route.fallback)
        assertEquals(GridNode(0, 0), route.nodes.first())
        assertEquals(GridNode(8, 8), route.nodes.last())
        assertTrue(route.reason.contains("兜底直线"))
    }

    @Test
    fun `search is deterministic across repeated calls`() {
        val grid = flatGrid(12, 12)
        val a = GridPathfinder.find(GridNode(1, 2), GridNode(10, 9), grid)
        val b = GridPathfinder.find(GridNode(1, 2), GridNode(10, 9), grid)
        assertEquals(a.nodes, b.nodes)
        assertEquals(a.expandedCount, b.expandedCount)
    }

    @Test
    fun `out of range endpoints are clamped into grid`() {
        val grid = flatGrid(9, 9)
        val route = GridPathfinder.find(GridNode(-3, -5), GridNode(99, 99), grid)
        assertEquals(GridNode(0, 0), route.nodes.first())
        assertEquals(GridNode(8, 8), route.nodes.last())
        for (node in route.nodes) {
            assertTrue(grid.inBounds(node.x, node.y))
        }
    }

    @Test
    fun `steep central ridge is avoided rather than climbed`() {
        val cols = 3
        val rows = 3
        // 四角与边坡平地，正中山脊高程 1000 米。
        val elevation = DoubleArray(cols * rows) { 0.0 }
        elevation[4] = 1000.0
        val grid = TerrainGrid(cols, rows, elevation)
        val route = GridPathfinder.find(GridNode(0, 0), GridNode(2, 2), grid)
        assertFalse(route.fallback)
        // 走外侧绕开山脊中心，不直穿高代价格。
        assertFalse(route.nodes.contains(GridNode(1, 1)))
    }

    @Test
    fun `projected lat lng points stay inside bounds`() {
        val bounds = GeoBounds(northLat = 40.0, southLat = 30.0, westLng = 110.0, eastLng = 120.0)
        val grid = TerrainGrid(
            cols = 10, rows = 10,
            elevation = DoubleArray(100) { 0.0 },
            bounds = bounds,
        )
        val route = GridPathfinder.find(GridNode(0, 0), GridNode(9, 9), grid)
        assertEquals(route.nodes.size, route.points.size)
        for (point in route.points) {
            assertTrue(point.lat in bounds.southLat..bounds.northLat)
            assertTrue(point.lng in bounds.westLng..bounds.eastLng)
        }
        // 西北格点投影到北缘 / 西缘。
        assertEquals(40.0, route.points.first().lat, 1e-9)
        assertEquals(110.0, route.points.first().lng, 1e-9)
    }
}
