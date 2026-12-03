package io.legado.app.core.relation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 关系图力导向步进器单测：主路径（斥力 / 弹簧 / 阻尼 / 位移钳位 / 收敛 / 边界留痕）
 * + 边界分支（无节点 / 重复节点 / 悬空边 / 非有限坐标 / k 非法 / 超量）+ 机制项
 * （确定性 / 孤立点留界 / 步数透传）。断言既断状态也断坐标，位移一律用 delta 比对。
 */
class ForceLayoutStepperTest {

    private fun node(id: String, x: Double, y: Double) = ForceNode(id, x, y)

    private fun edge(a: String, b: String) = ForceEdge(a, b)

    /** 大画布边界：主路径测试不关心收口，给足余量让力方向单独可见。 */
    private val wide = ForceBounds(-10000.0, -10000.0, 10000.0, 10000.0)

    private fun distance(a: ForcePoint, b: ForcePoint): Double =
        hypot(a.x - b.x, a.y - b.y)

    private fun stepped(result: ForceLayoutResult): ForceLayoutResult.Stepped =
        result as ForceLayoutResult.Stepped

    @Test
    fun `repulsion pushes two close nodes apart along the axis`() {
        val nodes = listOf(node("A", -5.0, 0.0), node("B", 5.0, 0.0))

        val result = ForceLayoutStepper.step(nodes, emptyList(), wide)

        assertTrue(result is ForceLayoutResult.Stepped)
        val points = stepped(result).points
        assertEquals("A", points[0].id)
        assertEquals("B", points[1].id)
        // 斥力把 A 向左、B 向右推开；坐标必须有限。
        assertTrue(points[0].x < -5.0)
        assertTrue(points[1].x > 5.0)
        assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
        assertTrue(distance(points[0], points[1]) > 10.0)
    }

    @Test
    fun `spring pulls two distant connected nodes closer`() {
        val nodes = listOf(node("A", -300.0, 0.0), node("B", 300.0, 0.0))
        val edges = listOf(edge("A", "B"))

        val result = ForceLayoutStepper.step(nodes, edges, wide)

        val points = stepped(result).points
        // 弹簧把两端互相拉近：A 右移、B 左移，间距收缩。
        assertTrue(points[0].x > -300.0)
        assertTrue(points[1].x < 300.0)
        assertTrue(distance(points[0], points[1]) < 600.0)
        assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
    }

    @Test
    fun `damping attenuates displacement below unit damping`() {
        val nodes = listOf(node("A", -1000.0, 0.0), node("B", 1000.0, 0.0))

        val damped = ForceLayoutStepper.step(nodes, emptyList(), wide)
        val unit = ForceLayoutStepper.step(
            nodes,
            emptyList(),
            wide,
            config = ForceLayoutConfig.Default.copy(damping = 1.0),
        )

        val pDamped = stepped(damped).points[0]
        val pUnit = stepped(unit).points[0]
        val dispDamped = hypot(pDamped.x + 1000.0, pDamped.y)
        val dispUnit = hypot(pUnit.x + 1000.0, pUnit.y)
        // 阻尼 0.9 保留率低于 1.0，同合力下本步位移更小；两者都未撞位移帽。
        assertTrue(dispDamped < dispUnit - 1e-6)
        assertTrue(dispDamped <= ForceLayoutConfig.Default.maxStep + 1e-9)
        assertTrue(dispUnit <= ForceLayoutConfig.Default.maxStep + 1e-9)
    }

    @Test
    fun `single step displacement is clamped to maxStep`() {
        // 两节点完全重合：斥力按重合分支取基准距离，合力远超位移帽，必须被钳到 maxStep。
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 0.0, 0.0))

        val result = ForceLayoutStepper.step(nodes, emptyList(), wide)

        val points = stepped(result).points
        for (point in points) {
            val displacement = hypot(point.x, point.y)
            assertEquals(
                ForceLayoutConfig.Default.maxStep,
                displacement,
                1e-6,
            )
        }
    }

    @Test
    fun `balanced pair at rest reports converged with unchanged coordinates`() {
        // d = k：斥力 k²/d 与弹簧 d²/k 大小相等、方向相反，合力为零，位移低于收敛阈值。
        val nodes = listOf(node("A", -30.0, 0.0), node("B", 30.0, 0.0))
        val edges = listOf(edge("A", "B"))

        val result = ForceLayoutStepper.step(nodes, edges, wide)

        val out = stepped(result)
        assertTrue(out.converged)
        assertTrue(out.maxDisplacement < ForceLayoutConfig.Default.convergenceEps)
        assertEquals(-30.0, out.points[0].x.toDouble(), 1e-9)
        assertEquals(0.0, out.points[0].y.toDouble(), 1e-9)
        assertEquals(30.0, out.points[1].x.toDouble(), 1e-9)
    }

    @Test
    fun `boundary clamp leaves trace on escaped node`() {
        val bounds = ForceBounds(0.0, 0.0, 100.0, 100.0)
        // A 起点在画布外右侧，B 在画布内；斥力继续把 A 往外推，收口时必须被钳回边界。
        val nodes = listOf(node("A", 500.0, 0.0), node("B", 60.0, 0.0))

        val result = ForceLayoutStepper.step(nodes, emptyList(), bounds)

        val points = stepped(result).points
        val a = points.first { it.id == "A" }
        val b = points.first { it.id == "B" }
        assertEquals(100.0, a.x.toDouble(), 1e-9)
        assertTrue(a.clamped)
        assertTrue(b.x in 0.0..100.0)
        assertTrue(points.all { it.x in 0.0..100.0 && it.y in 0.0..100.0 })
    }

    @Test
    fun `empty node list returns no nodes state`() {
        val result = ForceLayoutStepper.step(emptyList(), emptyList(), wide)

        assertTrue(result is ForceLayoutResult.Rejected)
        assertEquals(RejectionReason.NO_NODES, (result as ForceLayoutResult.Rejected).reason)
    }

    @Test
    fun `duplicate node ids return duplicate node state`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("A", 10.0, 0.0))

        val result = ForceLayoutStepper.step(nodes, emptyList(), wide)

        assertTrue(result is ForceLayoutResult.Rejected)
        assertEquals(
            RejectionReason.DUPLICATE_NODE,
            (result as ForceLayoutResult.Rejected).reason,
        )
    }

    @Test
    fun `edge to unknown node returns dangling edge state`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 0.0))
        val edges = listOf(edge("A", "X"))

        val result = ForceLayoutStepper.step(nodes, edges, wide)

        assertTrue(result is ForceLayoutResult.Rejected)
        assertEquals(
            RejectionReason.DANGLING_EDGE,
            (result as ForceLayoutResult.Rejected).reason,
        )
    }

    @Test
    fun `non finite coordinates are rejected up front`() {
        val nanNodes = listOf(node("A", Double.NaN, 0.0), node("B", 1.0, 1.0))
        val nanResult = ForceLayoutStepper.step(nanNodes, emptyList(), wide)
        assertTrue(nanResult is ForceLayoutResult.Rejected)
        assertEquals(
            RejectionReason.INVALID_INPUT,
            (nanResult as ForceLayoutResult.Rejected).reason,
        )

        val infNodes = listOf(node("A", 0.0, Double.POSITIVE_INFINITY), node("B", 1.0, 1.0))
        val infResult = ForceLayoutStepper.step(infNodes, emptyList(), wide)
        assertTrue(infResult is ForceLayoutResult.Rejected)
        assertEquals(
            RejectionReason.INVALID_INPUT,
            (infResult as ForceLayoutResult.Rejected).reason,
        )
    }

    @Test
    fun `non positive k is rejected`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 0.0))

        val zeroK = ForceLayoutConfig.Default.copy(k = 0.0)
        val zeroResult = ForceLayoutStepper.step(nodes, emptyList(), wide, config = zeroK)
        assertTrue(zeroResult is ForceLayoutResult.Rejected)
        assertEquals(
            RejectionReason.INVALID_INPUT,
            (zeroResult as ForceLayoutResult.Rejected).reason,
        )

        val negativeK = ForceLayoutConfig.Default.copy(k = -3.0)
        val negativeResult = ForceLayoutStepper.step(nodes, emptyList(), wide, config = negativeK)
        assertTrue(negativeResult is ForceLayoutResult.Rejected)
        assertEquals(
            RejectionReason.INVALID_INPUT,
            (negativeResult as ForceLayoutResult.Rejected).reason,
        )
    }

    @Test
    fun `over limit node count is rejected`() {
        val nodes = (0..ForceLayoutConfig.Default.maxNodes).map {
            node("N$it", (it % 50).toDouble(), (it / 50).toDouble())
        }

        val result = ForceLayoutStepper.step(nodes, emptyList(), wide)

        assertTrue(result is ForceLayoutResult.Rejected)
        assertEquals(
            RejectionReason.OVER_LIMIT,
            (result as ForceLayoutResult.Rejected).reason,
        )
    }

    @Test
    fun `same input produces identical coordinates deterministically`() {
        val nodes = listOf(
            node("A", 0.0, -60.0),
            node("B", 52.0, 30.0),
            node("C", -52.0, 30.0),
        )
        val edges = listOf(edge("A", "B"), edge("B", "C"), edge("C", "A"))

        val first = ForceLayoutStepper.step(nodes, edges, wide)
        val second = ForceLayoutStepper.step(nodes, edges, wide)

        assertEquals(stepped(first).points, stepped(second).points)
        assertEquals(stepped(first).maxDisplacement, stepped(second).maxDisplacement, 1e-12)
    }

    @Test
    fun `isolated node stays inside finite bounds with identity preserved`() {
        val bounds = ForceBounds(0.0, 0.0, 200.0, 200.0)
        val nodes = listOf(
            node("A", 20.0, 20.0),
            node("B", 120.0, 20.0),
            node("C", 70.0, 160.0), // 孤立点：无边相连，只受斥力
        )
        val edges = listOf(edge("A", "B"))

        val result = ForceLayoutStepper.step(nodes, edges, bounds)

        val points = stepped(result).points
        assertEquals(3, points.size)
        assertEquals("C", points[2].id)
        assertTrue(points.all { it.x in 0.0..200.0 && it.y in 0.0..200.0 })
        assertTrue(points.all { it.x.isFinite() && it.y.isFinite() })
    }

    @Test
    fun `requested iteration count is honored in the result`() {
        val nodes = listOf(node("A", -50.0, 0.0), node("B", 50.0, 0.0))
        val edges = listOf(edge("A", "B"))

        val oneStep = ForceLayoutStepper.step(nodes, edges, wide, iterations = 1)
        val threeSteps = ForceLayoutStepper.step(nodes, edges, wide, iterations = 3)

        assertEquals(1, stepped(oneStep).iterations)
        assertEquals(3, stepped(threeSteps).iterations)
        // 多跑两步后坐标确实继续演化，不是把首步结果复制三份。
        assertTrue(stepped(threeSteps).points != stepped(oneStep).points)
    }

    @Test
    fun `rejected branch carries no stepped coordinate snapshot`() {
        val nodes = listOf(node("A", 0.0, 0.0))
        val edges = listOf(edge("A", "ghost"))

        val result = ForceLayoutStepper.step(nodes, edges, wide)

        assertTrue(result is ForceLayoutResult.Rejected)
        val rejected = result as ForceLayoutResult.Rejected
        assertEquals(RejectionReason.DANGLING_EDGE, rejected.reason)
        // 拒入出口不附带坐标快照；上层不得从 Rejected 里取坐标回填。
        assertTrue(rejected !is ForceLayoutResult.Stepped)
    }
}
