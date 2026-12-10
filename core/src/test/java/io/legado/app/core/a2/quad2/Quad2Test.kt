package io.legado.app.core.a2.quad2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * quad2 三件（Tree / Query / QuadStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：容量 ≤0 判 invalid 兜底取 1；分裂线上的点归右侧/下侧并标
 * onSplit；超最大深度余点留叶子标 depthCapped；矩形宽/高为负判 invalid 归零面积返空集
 * 标 emptyQuery。每条用例标注「改坏哪条规则会让它红」。
 */
class Quad2Test {

    /** 正常：点数不超容量，整棵树只有一个叶子。 */
    @Test
    fun buildUnderCapacityStaysLeaf() {
        val pts = listOf(QPoint(1.0, 1.0), QPoint(2.0, 2.0))
        val build = QuadTree.build(pts, capacity = 4, maxDepth = 3)
        assertFalse(build.invalid)
        assertTrue(build.root!!.isLeaf)
        assertEquals(0L, build.depthCappedCount)
    }

    /** 正常：点数超容量，根分裂出四个子节点。 */
    @Test
    fun buildSplitsIntoQuadrants() {
        val pts = listOf(
            QPoint(1.0, 1.0), QPoint(2.0, 2.0), QPoint(8.0, 8.0),
            QPoint(9.0, 9.0), QPoint(1.0, 9.0), QPoint(9.0, 1.0),
        )
        val build = QuadTree.build(pts, capacity = 1, maxDepth = 4)
        assertFalse(build.root!!.isLeaf)
        assertEquals(4, build.root!!.children!!.size)
    }

    /** 非法：容量 ≤0 判 invalid，兜底取 1，树仍可构建不崩溃。 */
    @Test
    fun capacityNonPositiveFallsBackToOne() {
        val pts = listOf(QPoint(1.0, 1.0), QPoint(2.0, 2.0))
        val zero = QuadTree.build(pts, capacity = 0, maxDepth = 3)
        assertTrue(zero.invalid)
        val neg = QuadTree.build(pts, capacity = -3, maxDepth = 3)
        assertTrue(neg.invalid)
        assertFalse(neg.root!!.isLeaf)
    }

    /** 边界：落在分裂线上的点计 onSplit，归属右侧/下侧。 */
    @Test
    fun pointOnSplitGoesRightBottom() {
        val pts = listOf(QPoint(5.0, 5.0), QPoint(1.0, 1.0))
        val build = QuadTree.build(pts, capacity = 1, maxDepth = 3, QBounds(0.0, 0.0, 10.0, 10.0))
        assertEquals(1L, build.onSplitCount)
        // 分裂线上的点必须被收进某一象限，不得丢失
        var collected = 0
        build.root?.children?.forEach { collected += it.points.size }
        assertEquals(2, collected)
    }

    /** 边界：触达最大深度后余点全部留叶子，计入 depthCapped。 */
    @Test
    fun depthCapKeepsExcessInLeaf() {
        val pts = listOf(QPoint(0.0, 0.0), QPoint(1.0, 1.0), QPoint(2.0, 2.0))
        val build = QuadTree.build(pts, capacity = 1, maxDepth = 0)
        assertTrue(build.root!!.isLeaf)
        assertEquals(3L, build.depthCappedCount)
    }

    /** 正常：矩形收录落在内部的点，外部点不入集。 */
    @Test
    fun queryReturnsInsidePoints() {
        val pts = listOf(QPoint(2.0, 2.0), QPoint(8.0, 8.0), QPoint(2.0, 8.0))
        val root = QuadTree.build(pts, capacity = 1, maxDepth = 3, QBounds(0.0, 0.0, 10.0, 10.0)).root
        val result = QuadQuery.query(root, QBounds(0.0, 0.0, 5.0, 5.0))
        assertEquals(1, result.hits.size)
        assertEquals(2.0, result.hits[0].x, 1e-9)
        assertFalse(result.invalid)
        assertFalse(result.emptyQuery)
    }

    /** 正常：查询至少访问根节点，访问数随遍历递增。 */
    @Test
    fun queryVisitsNodesCounted() {
        val pts = listOf(QPoint(2.0, 2.0), QPoint(8.0, 8.0))
        val root = QuadTree.build(pts, capacity = 1, maxDepth = 3, QBounds(0.0, 0.0, 10.0, 10.0)).root
        val result = QuadQuery.query(root, QBounds(0.0, 0.0, 10.0, 10.0))
        assertTrue(result.visitedNodes >= 1L)
        assertEquals(2, result.hits.size)
    }

    /** 非法：矩形宽为负，归零面积返空集，标 invalid 与 emptyQuery。 */
    @Test
    fun queryNegativeWidthIsInvalidEmpty() {
        val result = QuadQuery.query(null, QBounds(5.0, 0.0, -1.0, 5.0))
        assertTrue(result.invalid)
        assertTrue(result.emptyQuery)
        assertTrue(result.hits.isEmpty())
        assertEquals(0L, result.visitedNodes)
    }

    /** 非法：矩形高为负，同样判 invalid 返空集。 */
    @Test
    fun queryNegativeHeightIsInvalidEmpty() {
        val result = QuadQuery.query(null, QBounds(0.0, 5.0, 5.0, -1.0))
        assertTrue(result.invalid)
        assertTrue(result.emptyQuery)
    }

    /** 边界：合法矩形但无命中，标 emptyQuery，不标 invalid。 */
    @Test
    fun queryNoHitMarksEmptyQueryOnly() {
        val pts = listOf(QPoint(8.0, 8.0))
        val root = QuadTree.build(pts, capacity = 1, maxDepth = 3, QBounds(0.0, 0.0, 10.0, 10.0)).root
        val result = QuadQuery.query(root, QBounds(0.0, 0.0, 3.0, 3.0))
        assertTrue(result.emptyQuery)
        assertFalse(result.invalid)
    }

    /** 正常：画像累计构建节点/叶子与查询空集、非法事件。 */
    @Test
    fun statsAccumulatesBuildAndQuery() {
        val recorder = QuadStatsRecorder()
        val pts = listOf(QPoint(1.0, 1.0), QPoint(9.0, 9.0), QPoint(1.0, 9.0))
        val build = QuadTree.build(pts, capacity = 1, maxDepth = 3, QBounds(0.0, 0.0, 10.0, 10.0))
        recorder.recordBuild(build)
        val root = build.root
        recorder.recordQuery(QuadQuery.query(root, QBounds(0.0, 0.0, 0.0, 0.0)))
        recorder.recordQuery(QuadQuery.query(root, QBounds(1.0, 1.0, -1.0, 1.0)))
        val stats = recorder.snapshot()
        assertTrue(stats.nodeCount >= 1L)
        assertTrue(stats.leafCount >= 1L)
        assertEquals(1L, stats.emptyQueryCount)
        assertEquals(1L, stats.invalidCount)
        assertTrue(stats.avgDepth >= 0.0)
    }

    /** 边界：空基线计数归零、平均深度 0。 */
    @Test
    fun emptyBaselineIsAllZero() {
        val empty = QuadStats.Empty
        assertEquals(0L, empty.nodeCount)
        assertEquals(0.0, empty.avgDepth, 1e-9)
        val fresh = QuadStatsRecorder().snapshot()
        assertEquals(0L, fresh.invalidCount)
    }
}
