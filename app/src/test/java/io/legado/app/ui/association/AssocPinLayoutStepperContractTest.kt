package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 力导布局步进器 / reducer 决策表回归 pin（AssocPin 前缀，本单专属）。
 *
 * 只钉既有行为，不引入新语义；既有 [RelationLayoutStepperTest] 已覆盖斥力 / 弹簧 / 钳位 /
 * 多数拒绝分支与 reducer 主迁移，本件只补既有测试未钉的缺口：默认配置回源常量、上限等值边界、
 * 边权重非法、非有限边界 / 既有坐标、非迭代中态丢步、失败态重建代数、种子落位与拒绝文案留痕。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/association/RelationLayoutStepper.kt
 *  - app/src/main/java/io/legado/app/ui/association/RelationLayoutState.kt
 *
 * 纯 JVM，不引平台 / 视图类型；每条断言注释注明被 pin 的源码行号。
 */
class AssocPinLayoutStepperContractTest {

    private fun node(id: String, weight: Double = 1.0) = LayoutNode(id, weight)

    private fun edge(a: String, b: String, weight: Double = 1.0) = LayoutEdge(a, b, weight)

    private fun graph(vararg nodes: LayoutNode, edges: List<LayoutEdge> = emptyList()) =
        LayoutGraph(nodes.toList(), edges)

    /** 大画布边界：主路径测试不关心收口，给足余量。 */
    private val wide = LayoutBounds(-10000.0, -10000.0, 10000.0, 10000.0)

    private fun rejected(outcome: StepOutcome): StepOutcome.Rejected =
        outcome as StepOutcome.Rejected

    @Test
    fun `默认配置回源集中阈值常量`() {
        val config = LayoutConfig.Default

        // RelationLayoutState.kt:110 / :117 / :120 / :123 与 Stepper.kt:32-38 默认字段回源。
        assertEquals(LayoutLimits.MAX_NODES, config.maxNodes)
        assertEquals(LayoutLimits.CONVERGENCE_EPS, config.convergenceEps, 1e-12)
        assertEquals(LayoutLimits.DAMPING, config.damping, 1e-12)
        assertEquals(LayoutLimits.DEFAULT_MAX_STEP, config.maxStep, 1e-12)
        assertEquals(LayoutLimits.DEFAULT_REPULSION, config.repulsion, 1e-12)
        assertEquals(LayoutLimits.DEFAULT_ATTRACTION, config.attraction, 1e-12)
        assertEquals(LayoutLimits.DEFAULT_REST_LENGTH, config.restLength, 1e-12)
    }

    @Test
    fun `节点数恰为硬上限校验通过`() {
        // Stepper.kt:82 超量判定为 size > maxNodes；等值 MAX_NODES 不拒，不进 O(n²) 降级兜底。
        val nodes = (1..LayoutLimits.MAX_NODES).map { node("n$it") }
        val g = LayoutGraph(nodes, emptyList())

        assertNull(RelationLayoutStepper.validate(g, wide))
    }

    @Test
    fun `边权重为负拒绝 INVALID_WEIGHT`() {
        // Stepper.kt:96 边权重非有限或为负入口即拒；既有测试只钉过节点负权重，本件补边权重分支。
        val g = graph(node("A"), node("B"), edges = listOf(edge("A", "B", weight = -1.0)))

        val outcome = RelationLayoutStepper.step(g, wide, null)

        assertEquals(LayoutRejectReason.INVALID_WEIGHT, rejected(outcome).reason)
    }

    @Test
    fun `节点权重非有限拒绝 INVALID_WEIGHT`() {
        // Stepper.kt:87 节点权重 isFinite 判定；NaN 与负值同闸，既有测试只钉负值，本件补非有限分支。
        val g = graph(node("A", weight = Double.NaN), node("B"))

        val outcome = RelationLayoutStepper.step(g, wide, null)

        assertEquals(LayoutRejectReason.INVALID_WEIGHT, rejected(outcome).reason)
    }

    @Test
    fun `边界含 NaN 拒绝 INVALID_BOUNDS`() {
        // Stepper.kt:105 边界四向必须有限；既有测试只钉 minX>maxX 退化矩形，本件补非有限分量分支。
        val g = graph(node("A"), node("B"))
        val nonFinite = LayoutBounds(Double.NaN, 0.0, 100.0, 100.0)

        val outcome = RelationLayoutStepper.step(g, nonFinite, null)

        assertEquals(LayoutRejectReason.INVALID_BOUNDS, rejected(outcome).reason)
    }

    @Test
    fun `既有快照含无穷坐标拒绝 NON_FINITE_COORD`() {
        // Stepper.kt:149 既有坐标有限性校验；既有测试只钉 NaN，本件补 ±Infinity 分支。
        val g = graph(node("A"), node("B"))
        val previous = LayoutSnapshot(
            step = 1,
            points = listOf(
                LayoutPoint("A", 0.0, Double.POSITIVE_INFINITY, clamped = false),
                LayoutPoint("B", 1.0, 0.0, clamped = false),
            ),
            maxDisplacement = 0.0,
        )

        val outcome = RelationLayoutStepper.step(g, wide, previous)

        assertEquals(LayoutRejectReason.NON_FINITE_COORD, rejected(outcome).reason)
    }

    @Test
    fun `非迭代中态收到 Step 原样保留`() {
        // Stepper.kt:387 状态非 Iterating 或代数不符即原样保留；既有测试钉过同态代数不符，本件补非迭代中态分支。
        val state = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.Step(generation = 1),
        )

        assertTrue(state is RelationLayoutState.Uninitialized)
    }

    @Test
    fun `失败态重建图代数从一起算`() {
        // Stepper.kt:425 currentGeneration 非迭代中态按 0 起算，L371 建图 +1；既有测试钉过迭代中态二次建图代数 2。
        val dangling = RelationLayoutReducer.reduce(
            RelationLayoutState.Uninitialized,
            RelationLayoutEvent.BuildGraph(
                listOf(node("A"), node("B")),
                listOf(edge("A", "ghost")),
                wide,
            ),
        )
        assertTrue(dangling is RelationLayoutState.Failed)

        val rebuilt = RelationLayoutReducer.reduce(
            dangling,
            RelationLayoutEvent.BuildGraph(
                listOf(node("A"), node("B")),
                emptyList(),
                wide,
            ),
        )

        assertTrue(rebuilt is RelationLayoutState.Iterating)
        assertEquals(1L, (rebuilt as RelationLayoutState.Iterating).generation)
    }

    @Test
    fun `单点种子快照落在画布中心`() {
        // Stepper.kt:117 中心坐标取边界中点；L122 单点 n==1 直接落中心，不套圆环偏移。
        val g = graph(node("A"))
        val seed = RelationLayoutStepper.seedSnapshot(g, wide)
        val point = seed.points.first()

        assertEquals(0.0, point.x, 1e-12)
        assertEquals(0.0, point.y, 1e-12)
    }

    @Test
    fun `超量拒绝详情回带上限常量`() {
        // Stepper.kt:319 拒绝文案按原因码带上限数值留痕；经公开 step() 出口回带，不匹配字符串猜状态。
        val nodes = (1..LayoutLimits.MAX_NODES + 1).map { node("n$it") }
        val outcome = RelationLayoutStepper.step(LayoutGraph(nodes, emptyList()), wide, null)

        assertTrue(rejected(outcome).detail.contains(LayoutLimits.MAX_NODES.toString()))
    }
}
