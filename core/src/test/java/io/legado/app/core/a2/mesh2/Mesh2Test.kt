package io.legado.app.core.a2.mesh2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * mesh2 三件（Grid / Adj / MeshStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：行列 <1 返空网格；步长 ≤0 回落 1；
 * 四邻/八邻接，边界点度减少标 border；自环与重复边去重标 dup；
 * 统计节点/边/边界/去重计数、平均度与总面积对账。
 */
class Mesh2Test {

    /** 正常：2×3 网格铺 6 点，首末点坐标按步长派生。 */
    @Test
    fun gridLaysOutPointsByStep() {
        val grid = GridFactory.make(rows = 2, cols = 3, dx = 2.0, dy = 3.0)
        assertFalse(grid.invalid)
        assertEquals(6, grid.points.size)
        assertEquals(0.0, grid.points.first().x, 1e-12)
        assertEquals(0.0, grid.points.first().y, 1e-12)
        assertEquals(4.0, grid.points.last().x, 1e-12)
        assertEquals(3.0, grid.points.last().y, 1e-12)
    }

    /** 非法：行数 <1 返空网格，标 invalid。 */
    @Test
    fun gridZeroRowsIsInvalidEmpty() {
        val grid = GridFactory.make(rows = 0, cols = 3, dx = 1.0, dy = 1.0)
        assertTrue(grid.invalid)
        assertTrue(grid.points.isEmpty())
        assertEquals(0, grid.rows)
    }

    /** 非法：列数 <1 返空网格，标 invalid。 */
    @Test
    fun gridZeroColsIsInvalidEmpty() {
        val grid = GridFactory.make(rows = 3, cols = 0, dx = 1.0, dy = 1.0)
        assertTrue(grid.invalid)
        assertTrue(grid.points.isEmpty())
    }

    /** 边界：步长 ≤0 回落 1，仍标 invalid，网格照铺。 */
    @Test
    fun gridNonPositiveStepFallsBackToOne() {
        val grid = GridFactory.make(rows = 2, cols = 2, dx = 0.0, dy = -2.0)
        assertTrue(grid.invalid)
        assertEquals(1.0, grid.dx, 1e-12)
        assertEquals(1.0, grid.dy, 1e-12)
        assertEquals(4, grid.points.size)
    }

    /** 正常：四邻模式内部点度 4，角点度 2。 */
    @Test
    fun fourNeighborInteriorAndCornerDegree() {
        val adj = MeshAdjacency.build(rows = 3, cols = 3, NeighborMode.FOUR)
        assertFalse(adj.invalid)
        assertEquals(4, adj.adjacency[4].size)
        assertEquals(2, adj.adjacency[0].size)
    }

    /** 正常：八邻模式内部点度 8。 */
    @Test
    fun eightNeighborInteriorDegreeIsEight() {
        val adj = MeshAdjacency.build(rows = 3, cols = 3, NeighborMode.EIGHT)
        assertEquals(8, adj.adjacency[4].size)
    }

    /** 边界：存在边界点标 border，3×3 四邻边界点共 8 个。 */
    @Test
    fun borderPointsCounted() {
        val adj = MeshAdjacency.build(rows = 3, cols = 3, NeighborMode.FOUR)
        assertTrue(adj.border)
        assertEquals(8, adj.borderCount)
    }

    /** 正常：无向边去重后，3×3 四邻边数为横向 6 + 纵向 6 = 12。 */
    @Test
    fun undirectedEdgesDeduplicated() {
        val adj = MeshAdjacency.build(rows = 3, cols = 3, NeighborMode.FOUR)
        assertEquals(12, adj.edges.size)
        adj.edges.forEach { (a, b) -> assertTrue(a < b) }
    }

    /** 非法：行列 <1 邻接返空，标 invalid。 */
    @Test
    fun adjacencyInvalidDimsReturnEmpty() {
        val adj = MeshAdjacency.build(rows = 0, cols = 3, NeighborMode.FOUR)
        assertTrue(adj.invalid)
        assertTrue(adj.edges.isEmpty())
        assertTrue(adj.adjacency.isEmpty())
    }

    /** 边界：显式边表去重剔除自环与重复边，有剔除标 dup。 */
    @Test
    fun dedupeRemovesSelfLoopAndDuplicate() {
        val raw = listOf(0 to 1, 1 to 0, 2 to 2, 0 to 1, 3 to 4)
        val result = MeshAdjacency.dedupeEdges(raw)
        assertTrue(result.dup)
        assertEquals(2, result.edges.size)
        assertTrue(result.edges.contains(0 to 1))
        assertTrue(result.edges.contains(3 to 4))
    }

    /** 统计：网格 + 邻接入账，节点/边数、平均度与总面积对账。 */
    @Test
    fun recorderAggregatesMeshCounts() {
        val recorder = MeshStatsRecorder()
        val grid = GridFactory.make(rows = 2, cols = 3, dx = 2.0, dy = 3.0)
        val adj = MeshAdjacency.build(rows = 2, cols = 3, NeighborMode.FOUR)
        recorder.recordGrid(grid)
        recorder.recordAdj(adj)

        val stats = recorder.snapshot()
        assertEquals(6L, stats.pointCount)
        assertEquals(7L, stats.edgeCount)
        assertTrue(stats.avgDegree > 0.0)
        assertEquals(12.0, stats.totalArea, 1e-12)
        assertEquals(0L, stats.dupCount)
    }

    /** 边界：单行网格面积退化为 0；非法网格只计 invalid。 */
    @Test
    fun singleRowAreaZeroAndInvalidCounted() {
        val recorder = MeshStatsRecorder()
        recorder.recordGrid(GridFactory.make(rows = 1, cols = 4, dx = 2.0, dy = 3.0))
        recorder.recordGrid(GridFactory.make(rows = 0, cols = 4, dx = 1.0, dy = 1.0))
        val stats = recorder.snapshot()
        assertEquals(0.0, stats.totalArea, 1e-12)
        assertEquals(1L, stats.invalidCount)
        assertEquals(4L, stats.pointCount)
    }
}
