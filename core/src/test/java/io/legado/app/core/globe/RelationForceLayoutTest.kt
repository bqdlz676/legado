package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 人物关系力导向布局单测：主路径（双点 / 三角）+ 边界（重合 / 孤立 / 空图 / 单点 /
 * 超大降级 / 非有限 / 非法边）+ 机制项（阻尼衰减 / 稳定判据 / 超步上限 / 确定性）。
 */
class RelationForceLayoutTest {

    private fun node(id: String, x: Double, y: Double) = RelationNodeInput(id, x, y)

    private fun edge(a: Int, b: Int) = RelationEdgeInput(a, b)

    private fun distance(a: RelationPoint, b: RelationPoint): Double =
        hypot(a.x - b.x, a.y - b.y)

    @Test
    fun `two connected nodes converge to a finite balanced pair`() {
        val nodes = listOf(node("A", -40.0, 0.0), node("B", 40.0, 0.0))
        val edges = listOf(edge(0, 1))

        val result = RelationForceLayout.layout(nodes, edges)

        assertTrue(result is RelationLayoutResult.Converged)
        val converged = result as RelationLayoutResult.Converged
        val points = converged.frames.last().points
        assertEquals(2, points.size)
        val d = distance(points[0], points[1])
        // 平衡距离落在理想边长的合理带宽内；两坐标必须有限。
        assertTrue(d > 20.0 && d < 260.0)
        assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
    }

    @Test
    fun `three nodes triangle stabilizes with finite separated points`() {
        val nodes = listOf(
            node("A", 0.0, -60.0),
            node("B", 52.0, 30.0),
            node("C", -52.0, 30.0),
        )
        val edges = listOf(edge(0, 1), edge(1, 2), edge(2, 0))

        val result = RelationForceLayout.layout(nodes, edges)

        assertTrue(result is RelationLayoutResult.Converged)
        val points = (result as RelationLayoutResult.Converged).frames.last().points
        assertEquals(3, points.size)
        assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
        // 三条边两端都不得叠在同一坐标。
        for (pair in listOf(0 to 1, 1 to 2, 2 to 0)) {
            assertTrue(distance(points[pair.first], points[pair.second]) > 1.0)
        }
    }

    @Test
    fun `coincident initial nodes separate instead of stacking`() {
        // 两节点初始完全重合：斥力零向量分支必须按下标派生方向推开。
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 0.0, 0.0))
        val edges = listOf(edge(0, 1))

        val result = RelationForceLayout.layout(nodes, edges)
        val points = result.frames.last().points
        val d = distance(points[0], points[1])

        assertTrue(d > RelationForceConfig.Default.minSeparation)
        assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
    }

    @Test
    fun `isolated node stays finite without an edge`() {
        val nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 100.0, 0.0),
            node("C", 50.0, 200.0), // 孤立点：无边相连，只受斥力
        )
        val edges = listOf(edge(0, 1))

        val result = RelationForceLayout.layout(nodes, edges)
        val points = result.frames.last().points

        assertEquals(3, points.size)
        assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
        // 孤立点身份不被重排：id 与下标一一对应。
        assertEquals("C", points[2].id)
    }

    @Test
    fun `huge graph degrades to deterministic ring layout`() {
        val nodes = (0 until 6).map { node("N$it", 0.0, 0.0) }
        val edges = listOf(edge(0, 1))
        val config = RelationForceConfig.Default.copy(hugeNodeThreshold = 5)

        val result = RelationForceLayout.layout(nodes, edges, config)

        assertTrue(result is RelationLayoutResult.Degraded)
        val degraded = result as RelationLayoutResult.Degraded
        assertEquals(DegradationReason.TOO_MANY_NODES, degraded.reason)
        assertEquals(6, degraded.nodeCount)
        val points = degraded.frames.last().points
        assertEquals(6, points.size)
        assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
        // 环形拓扑：任意两点不全重合，半径大于零。
        assertTrue(distance(points[0], points[3]) > 1.0)
    }

    @Test
    fun `empty graph is rejected with empty frames`() {
        val result = RelationForceLayout.layout(emptyList(), emptyList())

        assertTrue(result is RelationLayoutResult.Rejected)
        val rejected = result as RelationLayoutResult.Rejected
        assertEquals(RejectionReason.EMPTY_GRAPH, rejected.reason)
        assertTrue(rejected.frames.isEmpty())
    }

    @Test
    fun `single node is rejected and coordinate preserved`() {
        val nodes = listOf(node("A", 12.5, -7.25))

        val result = RelationForceLayout.layout(nodes, emptyList())

        assertTrue(result is RelationLayoutResult.Rejected)
        val rejected = result as RelationLayoutResult.Rejected
        assertEquals(RejectionReason.SINGLE_NODE, rejected.reason)
        val point = rejected.frames.single().points.single()
        assertEquals(12.5, point.x.toDouble(), 1e-9)
        assertEquals(-7.25, point.y.toDouble(), 1e-9)
    }

    @Test
    fun `damping keeps displacement bounded and decays toward the end`() {
        val nodes = listOf(node("A", -50.0, 0.0), node("B", 50.0, 0.0))
        val edges = listOf(edge(0, 1))

        val result = RelationForceLayout.layout(nodes, edges)
        val frames = result.frames

        assertTrue(RelationForceConfig.Default.damping in 0.0..1.0)
        // 速度帽：任何一帧的单步位移都不得超过配置上限。
        assertTrue(frames.all { it.maxDisplacement <= RelationForceConfig.Default.maxVelocity + 1e-9 })
        // 阻尼方向：末帧位移不高于首步位移（振荡被保留率压下去）。
        assertTrue(frames.last().maxDisplacement <= frames[1].maxDisplacement + 1e-6)
    }

    @Test
    fun `stability criterion stops before step limit`() {
        val nodes = listOf(node("A", -40.0, 0.0), node("B", 40.0, 0.0))
        val edges = listOf(edge(0, 1))

        val result = RelationForceLayout.layout(nodes, edges)

        assertTrue(result is RelationLayoutResult.Converged)
        val converged = result as RelationLayoutResult.Converged
        assertTrue(converged.steps < RelationForceConfig.Default.maxSteps)
        assertTrue(converged.finalMaxDisplacement < RelationForceConfig.Default.stabilityEps)
    }

    @Test
    fun `exhausting step cap returns StepLimit branch`() {
        val nodes = listOf(node("A", -50.0, 0.0), node("B", 50.0, 0.0))
        val edges = listOf(edge(0, 1))
        val config = RelationForceConfig.Default.copy(maxSteps = 1)

        val result = RelationForceLayout.layout(nodes, edges, config)

        assertTrue(result is RelationLayoutResult.StepLimit)
        val stepLimit = result as RelationLayoutResult.StepLimit
        assertEquals(1, stepLimit.steps)
        // 初始帧 + 第 1 步帧。
        assertEquals(2, stepLimit.frames.size)
    }

    @Test
    fun `non finite coordinates are rejected up front`() {
        val nanNode = listOf(node("A", Double.NaN, 0.0), node("B", 1.0, 1.0))
        val nanResult = RelationForceLayout.layout(nanNode, listOf(edge(0, 1)))
        assertTrue(nanResult is RelationLayoutResult.Rejected)
        assertEquals(
            RejectionReason.NON_FINITE_INPUT,
            (nanResult as RelationLayoutResult.Rejected).reason,
        )

        val infNode = listOf(node("A", 0.0, Double.POSITIVE_INFINITY), node("B", 1.0, 1.0))
        val infResult = RelationForceLayout.layout(infNode, listOf(edge(0, 1)))
        assertTrue(infResult is RelationLayoutResult.Rejected)
        assertEquals(
            RejectionReason.NON_FINITE_INPUT,
            (infResult as RelationLayoutResult.Rejected).reason,
        )
    }

    @Test
    fun `same input produces identical output deterministically`() {
        val nodes = listOf(
            node("A", 0.0, -60.0),
            node("B", 52.0, 30.0),
            node("C", -52.0, 30.0),
        )
        val edges = listOf(edge(0, 1), edge(1, 2), edge(2, 0))

        val first = RelationForceLayout.layout(nodes, edges)
        val second = RelationForceLayout.layout(nodes, edges)

        assertEquals(first.frames.size, second.frames.size)
        assertEquals(first.frames.last().points, second.frames.last().points)
    }

    @Test
    fun `edge index out of range is rejected`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 0.0))

        val result = RelationForceLayout.layout(nodes, listOf(edge(0, 5)))

        assertTrue(result is RelationLayoutResult.Rejected)
        assertEquals(
            RejectionReason.EDGE_INDEX_OUT_OF_RANGE,
            (result as RelationLayoutResult.Rejected).reason,
        )
    }

    @Test
    fun `self loop edge is rejected`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 0.0))

        val result = RelationForceLayout.layout(nodes, listOf(edge(0, 0)))

        assertTrue(result is RelationLayoutResult.Rejected)
        assertEquals(
            RejectionReason.SELF_LOOP_EDGE,
            (result as RelationLayoutResult.Rejected).reason,
        )
    }
}
