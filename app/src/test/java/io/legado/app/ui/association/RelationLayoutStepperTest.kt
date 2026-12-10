package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 关系图力导布局状态机单测：步进器主路径（斥力 / 弹簧 / 阻尼 / 边界钳制 / 收敛判定）
 * + 边界分支（空图 / 超量 / 重复 id / 悬空边 / 非有限坐标 / 退化边界 / 非法权重）
 * + reducer 状态迁移（建图 / 代数丢弃 / 推进一步 / 收敛 / 复位 / 超量与失败出口）。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型也断坐标与原因码，位移一律 delta 比对。
 */
class RelationLayoutStepperTest {

    private fun node(id: String, weight: Double = 1.0) = LayoutNode(id, weight)

    private fun edge(a: String, b: String, weight: Double = 1.0) = LayoutEdge(a, b, weight)

    private fun graph(vararg nodes: LayoutNode, edges: List<LayoutEdge> = emptyList()) =
        LayoutGraph(nodes.toList(), edges)

    /** 大画布边界：主路径测试不关心收口，给足余量让力方向单独可见。 */
    private val wide = LayoutBounds(-10000.0, -10000.0, 10000.0, 10000.0)

    private fun pt(id: String, x: Double, y: Double) = LayoutPoint(id, x, y, clamped = false)

    private fun snapshot(vararg points: LayoutPoint) =
        LayoutSnapshot(step = 1, points = points.toList(), maxDisplacement = 0.0)

    private fun stepped(outcome: StepOutcome): StepOutcome.Stepped =
        outcome as StepOutcome.Stepped

    private fun rejected(outcome: StepOutcome): StepOutcome.Rejected =
        outcome as StepOutcome.Rejected

    private fun pointOf(snapshot: LayoutSnapshot, id: String): LayoutPoint =
        snapshot.points.first { it.id == id }

    private fun distance(a: LayoutPoint, b: LayoutPoint): Double = hypot(a.x - b.x, a.y - b.y)

    // ── 步进器主路径 ──

    @Test
    fun `两个靠近节点被斥力沿轴推开`() {
        val g = graph(node("A"), node("B"))
        val previous = snapshot(pt("A", -1.0, 0.0), pt("B", 1.0, 0.0))

        val outcome = RelationLayoutStepper.step(g, wide, previous)
        val result = stepped(outcome)
        val before = distance(previous.points[0], previous.points[1])
        val after = distance(result.snapshot.points[0], result.snapshot.points[1])

        assertTrue("斥力应拉大间距：$before -> $after", after > before + 0.1)
    }

    @Test
    fun `三节点簇两两斥力分离`() {
        val g = graph(node("A"), node("B"), node("C"))
        val previous = snapshot(
            pt("A", 0.0, 0.0),
            pt("B", 0.5, 0.0),
            pt("C", 0.0, 0.5),
        )

        val outcome = RelationLayoutStepper.step(g, wide, previous)
        val result = stepped(outcome)
        val pairs = listOf(0 to 1, 0 to 2, 1 to 2)
        val before = pairs.map { (i, j) -> distance(previous.points[i], previous.points[j]) }
        val after = pairs.map { (i, j) -> distance(result.snapshot.points[i], result.snapshot.points[j]) }

        after.forEachIndexed { index, d ->
            assertTrue("第 ${index + 1} 对节点应被推开：${before[index]} -> $d", d > before[index] + 0.05)
        }
    }

    @Test
    fun `远距离弹簧把两端节点拉近`() {
        val g = graph(node("A"), node("B"), edges = listOf(edge("A", "B")))
        val previous = snapshot(pt("A", -200.0, 0.0), pt("B", 200.0, 0.0))

        val outcome = RelationLayoutStepper.step(g, wide, previous)
        val result = stepped(outcome)
        val before = distance(previous.points[0], previous.points[1])
        val after = distance(result.snapshot.points[0], result.snapshot.points[1])

        assertTrue("弹簧应缩短间距：$before -> $after", after < before - 1.0)
    }

    @Test
    fun `单步位移不超过速度帽上限`() {
        val g = graph(node("A"), node("B"), node("C"), node("D"))
        val previous = snapshot(
            pt("A", 0.0, 0.0),
            pt("B", 1.0, 0.0),
            pt("C", 0.0, 1.0),
            pt("D", 1.0, 1.0),
        )

        val outcome = RelationLayoutStepper.step(g, wide, previous)
        val result = stepped(outcome)
        val cap = LayoutConfig.Default.maxStep

        result.snapshot.points.forEach { p ->
            val old = previous.points.first { it.id == p.id }
            val disp = hypot(p.x - old.x, p.y - old.y)
            assertTrue("节点 ${p.id} 位移 $disp 不应超速度帽 $cap", disp <= cap + 1e-6)
        }
    }

    @Test
    fun `越界节点被边界钳回并留下钳位标记`() {
        val tight = LayoutBounds(0.0, 0.0, 100.0, 100.0)
        val g = graph(node("A"), node("B"))
        val previous = snapshot(pt("A", -50.0, 50.0), pt("B", 150.0, 50.0))

        val outcome = RelationLayoutStepper.step(g, tight, previous)
        val result = stepped(outcome)
        val a = pointOf(result.snapshot, "A")
        val b = pointOf(result.snapshot, "B")

        assertTrue("A 应被钳回左边界", a.x >= 0.0)
        assertTrue("B 应被钳回右边界", b.x <= 100.0)
        assertTrue(a.clamped)
        assertTrue(b.clamped)
    }

    @Test
    fun `同输入两次步进快照逐点一致即幂等确定性`() {
        val g = graph(node("A"), node("B"), node("C"), edges = listOf(edge("A", "B", 2.0)))
        val previous = snapshot(pt("A", -3.0, 0.0), pt("B", 3.0, 0.0), pt("C", 0.0, 4.0))

        val first = stepped(RelationLayoutStepper.step(g, wide, previous)).snapshot
        val second = stepped(RelationLayoutStepper.step(g, wide, previous)).snapshot

        assertEquals(first.points.size, second.points.size)
        first.points.forEachIndexed { index, p ->
            val q = second.points[index]
            assertEquals(p.id, q.id)
            assertEquals(p.x, q.x, 1e-9)
            assertEquals(p.y, q.y, 1e-9)
        }
    }

    @Test
    fun `零权重边合法参与迭代不拒绝`() {
        val g = graph(node("A"), node("B"), edges = listOf(edge("A", "B", weight = 0.0)))
        val previous = snapshot(pt("A", -5.0, 0.0), pt("B", 5.0, 0.0))

        val outcome = RelationLayoutStepper.step(g, wide, previous)

        assertTrue(outcome is StepOutcome.Stepped)
    }

    @Test
    fun `单点图步进坐标有限且直接判收敛`() {
        val g = graph(node("A"))

        val outcome = RelationLayoutStepper.step(g, wide, null)
        val result = stepped(outcome)

        assertEquals(1, result.snapshot.points.size)
        assertTrue(result.snapshot.points[0].x.isFinite())
        assertTrue(result.snapshot.points[0].y.isFinite())
        assertTrue(result.converged)
    }

    @Test
    fun `收敛阈值放宽时本步判收敛`() {
        val g = graph(node("A"), node("B"))
        val previous = snapshot(pt("A", -1.0, 0.0), pt("B", 1.0, 0.0))
        val loose = LayoutConfig.Default.copy(convergenceEps = 100.0)

        val outcome = RelationLayoutStepper.step(g, wide, previous, loose)

        assertTrue(stepped(outcome).converged)
    }

    @Test
    fun `收敛阈值收紧时微动不算收敛`() {
        val g = graph(node("A"), node("B"))
        val previous = snapshot(pt("A", -1.0, 0.0), pt("B", 1.0, 0.0))
        val tinyEps = 1e-9
        val strict = LayoutConfig.Default.copy(convergenceEps = tinyEps)

        val outcome = RelationLayoutStepper.step(g, wide, previous, strict)

        assertFalse(stepped(outcome).converged)
    }

    // ── 步进器边界拒绝 ──

    @Test
    fun `空图拒绝 EMPTY_GRAPH`() {
        val outcome = RelationLayoutStepper.step(graph(), wide, null)

        val rejected = rejected(outcome)
        assertEquals(LayoutRejectReason.EMPTY_GRAPH, rejected.reason)
    }

    @Test
    fun `节点超上限拒绝 OVER_LIMIT`() {
        val nodes = (1..LayoutLimits.MAX_NODES + 1).map { node("n$it") }
        val g = LayoutGraph(nodes, emptyList())

        val outcome = RelationLayoutStepper.step(g, wide, null)

        assertEquals(LayoutRejectReason.OVER_LIMIT, rejected(outcome).reason)
    }

    @Test
    fun `重复节点 id 拒绝 DUPLICATE_NODE`() {
        val g = graph(node("A"), node("A"))

        val outcome = RelationLayoutStepper.step(g, wide, null)

        assertEquals(LayoutRejectReason.DUPLICATE_NODE, rejected(outcome).reason)
    }

    @Test
    fun `边指向缺失节点拒绝 DANGLING_EDGE`() {
        val g = graph(node("A"), node("B"), edges = listOf(edge("A", "ghost")))

        val outcome = RelationLayoutStepper.step(g, wide, null)

        assertEquals(LayoutRejectReason.DANGLING_EDGE, rejected(outcome).reason)
    }

    @Test
    fun `既有快照 NaN 坐标拒绝 NON_FINITE_COORD`() {
        val g = graph(node("A"), node("B"))
        val previous = snapshot(pt("A", Double.NaN, 0.0), pt("B", 1.0, 0.0))

        val outcome = RelationLayoutStepper.step(g, wide, previous)

        assertEquals(LayoutRejectReason.NON_FINITE_COORD, rejected(outcome).reason)
    }

    @Test
    fun `退化边界拒绝 INVALID_BOUNDS`() {
        val g = graph(node("A"), node("B"))
        val degenerate = LayoutBounds(100.0, 100.0, 0.0, 0.0)

        val outcome = RelationLayoutStepper.step(g, degenerate, null)

        assertEquals(LayoutRejectReason.INVALID_BOUNDS, rejected(outcome).reason)
    }

    @Test
    fun `负权重拒绝 INVALID_WEIGHT`() {
        val g = graph(node("A", weight = -1.0), node("B"))

        val outcome = RelationLayoutStepper.step(g, wide, null)

        assertEquals(LayoutRejectReason.INVALID_WEIGHT, rejected(outcome).reason)
    }

    // ── reducer 状态迁移 ──

    @Test
    fun `建图后进入迭代中态且代数为一`() {
        val event = RelationLayoutEvent.BuildGraph(
            listOf(node("A"), node("B")),
            listOf(edge("A", "B")),
            wide,
        )

        val state = RelationLayoutReducer.reduce(RelationLayoutState.Uninitialized, event)

        assertTrue(state is RelationLayoutState.Iterating)
        val iterating = state as RelationLayoutState.Iterating
        assertEquals(1L, iterating.generation)
        assertEquals(0, iterating.steps)
        assertEquals(0.0, iterating.maxDisplacement, 1e-9)
    }

    @Test
    fun `代数不符的 Step 事件原样丢弃不推进`() {
        val built = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.BuildGraph(listOf(node("A"), node("B")), emptyList(), wide),
        )

        val stale = RelationLayoutReducer.reduce(built, RelationLayoutEvent.Step(generation = 99))

        assertTrue(stale is RelationLayoutState.Iterating)
        assertEquals(0, (stale as RelationLayoutState.Iterating).steps)
    }

    @Test
    fun `同代 Step 推进一步并回带新快照`() {
        val built = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.BuildGraph(listOf(node("A"), node("B")), emptyList(), wide),
        )

        val advanced = RelationLayoutReducer.reduce(built, RelationLayoutEvent.Step(generation = 1))

        assertTrue(advanced is RelationLayoutState.Iterating)
        val iterating = advanced as RelationLayoutState.Iterating
        assertEquals(1, iterating.steps)
        assertEquals(1, iterating.snapshot.step)
    }

    @Test
    fun `单点图一步后进入 Converged 态`() {
        val built = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.BuildGraph(listOf(node("A")), emptyList(), wide),
        )

        val settled = RelationLayoutReducer.reduce(built, RelationLayoutEvent.Step(generation = 1))

        assertTrue(settled is RelationLayoutState.Converged)
        assertEquals(1, (settled as RelationLayoutState.Converged).steps)
    }

    @Test
    fun `复位回到未初始化态`() {
        val built = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.BuildGraph(listOf(node("A"), node("B")), emptyList(), wide),
        )

        val reset = RelationLayoutReducer.reduce(built, RelationLayoutEvent.Reset)

        assertTrue(reset is RelationLayoutState.Uninitialized)
    }

    @Test
    fun `超量建图落 RejectedOverLimit 态`() {
        val nodes = (1..LayoutLimits.MAX_NODES + 1).map { node("n$it") }

        val state = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.BuildGraph(nodes, emptyList(), wide),
        )

        assertTrue(state is RelationLayoutState.RejectedOverLimit)
        val over = state as RelationLayoutState.RejectedOverLimit
        assertEquals(nodes.size, over.nodeCount)
        assertEquals(LayoutRejectReason.OVER_LIMIT, over.reason)
    }

    @Test
    fun `悬空边建图落 Failed 态并携带原因码`() {
        val state = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.BuildGraph(
                listOf(node("A"), node("B")),
                listOf(edge("A", "ghost")),
                wide,
            ),
        )

        assertTrue(state is RelationLayoutState.Failed)
        val failed = state as RelationLayoutState.Failed
        assertEquals(LayoutRejectReason.DANGLING_EDGE, failed.rejectReason)
    }

    @Test
    fun `二次建图代数递增`() {
        val first = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.BuildGraph(listOf(node("A"), node("B")), emptyList(), wide),
        )
        val second = RelationLayoutReducer.reduce(
            first,
            RelationLayoutEvent.BuildGraph(listOf(node("A"), node("B")), emptyList(), wide),
        )

        assertTrue(second is RelationLayoutState.Iterating)
        assertEquals(2L, (second as RelationLayoutState.Iterating).generation)
    }
}
