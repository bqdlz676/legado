package io.legado.app.core.a2.paths2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * paths2 三件（PathsShort2 / Model / Paths2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：BFS 无权最短路按跳数；Dijkstra 非负权最短路；不可达
 * 回执 null 距离 + 空路径；父指针回溯给节点序；平行边钳重保最小权标 CLAMPED；
 * 负权 / 端点越界标 INVALID；空图标 ASSUMED。
 */
class Paths2Test {

    /** 正例：BFS 直连 0→1，路径 [0,1]，跳数 1。 */
    @Test
    fun bfsDirect() {
        val r = PathsShort2.bfs(2, listOf(PathEdge2(0, 1, 1)), 0, 1)
        assertEquals(listOf(0, 1), r.path)
        assertEquals(1, r.distance)
        assertTrue(r.reachable)
        assertEquals(PathsMark2.PLAIN, r.mark)
    }

    /** 正例：BFS 链 0→1→2，路径 [0,1,2]，跳数 2。 */
    @Test
    fun bfsChain() {
        val r = PathsShort2.bfs(
            3,
            listOf(PathEdge2(0, 1, 1), PathEdge2(1, 2, 1)),
            0,
            2,
        )
        assertEquals(listOf(0, 1, 2), r.path)
        assertEquals(2, r.distance)
    }

    /** 正例：分叉双路到 3，BFS 先经 1 入队，路径 [0,1,3]，跳数 2。 */
    @Test
    fun bfsShortestBranch() {
        val r = PathsShort2.bfs(
            4,
            listOf(
                PathEdge2(0, 1, 1), PathEdge2(0, 2, 1),
                PathEdge2(1, 3, 1), PathEdge2(2, 3, 1),
            ),
            0,
            3,
        )
        assertEquals(listOf(0, 1, 3), r.path)
        assertEquals(2, r.distance)
    }

    /** 边界：源目相同，路径 [0]，距离 0。 */
    @Test
    fun bfsSameNode() {
        val r = PathsShort2.bfs(2, listOf(PathEdge2(0, 1, 1)), 0, 0)
        assertEquals(listOf(0), r.path)
        assertEquals(0, r.distance)
    }

    /** 边界：目标不可达，距离 null、路径空表、reachable=false。 */
    @Test
    fun bfsUnreachable() {
        val r = PathsShort2.bfs(2, listOf(PathEdge2(0, 0, 1)), 0, 1)
        assertNull(r.distance)
        assertTrueEmpty(r.path)
        assertFalse(r.reachable)
    }

    /** 正例：Dijkstra 直连 0→1 权 5，距离 5，路径 [0,1]。 */
    @Test
    fun dijkstraDirect() {
        val r = PathsShort2.dijkstra(2, listOf(PathEdge2(0, 1, 5)), 0, 1)
        assertEquals(listOf(0, 1), r.path)
        assertEquals(5, r.distance)
    }

    /** 正例：两路 0→1(10) 与 0→2→1(1+1)，取轻路 [0,2,1]，距离 2。 */
    @Test
    fun dijkstraTwoPaths() {
        val r = PathsShort2.dijkstra(
            3,
            listOf(
                PathEdge2(0, 1, 10), PathEdge2(0, 2, 1), PathEdge2(2, 1, 1),
            ),
            0,
            1,
        )
        assertEquals(listOf(0, 2, 1), r.path)
        assertEquals(2, r.distance)
    }

    /** 正例：Dijkstra 链 0→1(3)、1→2(4)，距离 7，路径 [0,1,2]。 */
    @Test
    fun dijkstraChain() {
        val r = PathsShort2.dijkstra(
            3,
            listOf(PathEdge2(0, 1, 3), PathEdge2(1, 2, 4)),
            0,
            2,
        )
        assertEquals(listOf(0, 1, 2), r.path)
        assertEquals(7, r.distance)
    }

    /** 边界：Dijkstra 目标孤立，距离 null、路径空表、不可达。 */
    @Test
    fun dijkstraUnreachable() {
        val r = PathsShort2.dijkstra(3, listOf(PathEdge2(0, 1, 2)), 0, 2)
        assertNull(r.distance)
        assertTrueEmpty(r.path)
        assertFalse(r.reachable)
    }

    /** 边界：零权边 0→1(0)，距离 0，路径 [0,1]。 */
    @Test
    fun dijkstraZeroWeight() {
        val r = PathsShort2.dijkstra(2, listOf(PathEdge2(0, 1, 0)), 0, 1)
        assertEquals(0, r.distance)
        assertEquals(listOf(0, 1), r.path)
    }

    /** 钳制：平行边 (0,1) 权 9 与 3 并存，保留最小权 3，标 CLAMPED。 */
    @Test
    fun dijkstraParallelMinWeight() {
        val r = PathsShort2.dijkstra(
            2,
            listOf(PathEdge2(0, 1, 9), PathEdge2(0, 1, 3)),
            0,
            1,
        )
        assertEquals(3, r.distance)
        assertEquals(listOf(0, 1), r.path)
        assertEquals(PathsMark2.CLAMPED, r.mark)
    }

    /** 推定：节点总数 0，回执空基线，标 ASSUMED。 */
    @Test
    fun emptyGraphAssumed() {
        val r = PathsShort2.bfs(0, emptyList(), 0, 0)
        assertNull(r.distance)
        assertTrueEmpty(r.path)
        assertFalse(r.reachable)
        assertEquals(PathsMark2.ASSUMED, r.mark)
    }

    /** 统计快照对账：BFS 2（可达 1 / 不可达 1）、Dijkstra 3（可达 1 / 不可达 2），invalid 1、assumed 1。 */
    @Test
    fun snapshotBuckets() {
        val rec = Paths2Stats2Recorder()
        rec.recordBfs(PathsMark2.PLAIN, reachable = true)
        rec.recordBfs(PathsMark2.PLAIN, reachable = false)
        rec.recordDijkstra(PathsMark2.PLAIN, reachable = true)
        rec.recordDijkstra(PathsMark2.PLAIN, reachable = false)
        rec.recordDijkstra(PathsMark2.INVALID, reachable = false)
        rec.recordBfs(PathsMark2.ASSUMED, reachable = false)
        val snap = rec.snapshot()
        assertEquals(6, snap.rounds)
        assertEquals(3, snap.bfsOps)
        assertEquals(3, snap.dijkstraOps)
        assertEquals(2, snap.reachableCount)
        assertEquals(4, snap.unreachableCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(Paths2Stats2.Empty, Paths2Stats2.Empty)
    }

    /** 非法：Dijkstra 负权边 -1，回执空结果，标 INVALID。 */
    @Test
    fun negativeWeightInvalid() {
        val r = PathsShort2.dijkstra(2, listOf(PathEdge2(0, 1, -1)), 0, 1)
        assertNull(r.distance)
        assertTrueEmpty(r.path)
        assertFalse(r.reachable)
        assertEquals(PathsMark2.INVALID, r.mark)
    }

    /** 非法：源端点 5 越界（节点总数 2），回执空结果，标 INVALID。 */
    @Test
    fun outOfRangeInvalid() {
        val r = PathsShort2.bfs(2, listOf(PathEdge2(0, 1, 1)), 5, 0)
        assertNull(r.distance)
        assertTrueEmpty(r.path)
        assertFalse(r.reachable)
        assertEquals(PathsMark2.INVALID, r.mark)
    }

    /** 空表断言辅助：避免只调 assertNotNull，逐字段核对路径为空。 */
    private fun assertTrueEmpty(path: List<Int>) {
        assertEquals(0, path.size)
    }
}
