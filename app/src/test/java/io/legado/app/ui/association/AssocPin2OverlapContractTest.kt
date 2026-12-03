package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 重叠检测与重排决策表回归 pin2（AssocPin2 前缀，本单专属；与 WB215 既有 Pin 系列区分）。
 *
 * 只钉既有行为，不引入新语义（W22）；既有 [AssociationOverlapResolverTest] 已覆盖两节点 / 链式 /
 * 压线推开、收敛、幂等与多数拒绝载荷，本件只补其未钉的闸门先后次序、配置零值、半径 / 线宽非有限、
 * 超上限载荷与无重叠稳定序等决策表角。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/association/AssociationOverlapState.kt
 *  - app/src/main/java/io/legado/app/ui/association/AssociationOverlapResolver.kt
 *
 * 纯 JVM，不引平台 / 视图类型；每条断言注释注明被 pin 的源码行号；节点 60 / 迭代 300 等阈值
 * 沿用既有实现现状，不新增口径。
 */
class AssocPin2OverlapContractTest {

    private fun node(id: String, x: Double, y: Double, radius: Double = 5.0) =
        AssociationOverlapNode(id, x, y, radius)

    private fun edge(id: String, from: String, to: String, width: Double = 2.0) =
        AssociationOverlapEdge(id, from, to, width)

    private fun rejected(state: AssociationOverlapResult): AssociationOverlapResult.Rejected =
        state as AssociationOverlapResult.Rejected

    private fun noOverlap(state: AssociationOverlapResult): AssociationOverlapResult.NoOverlap =
        state as AssociationOverlapResult.NoOverlap

    @Test
    fun `默认配置四项回源集中阈值常量`() {
        // State L142-151 默认字段回源 AssociationOverlapLimits；常量取值见 :110 MAX_NODES=60、
        // :117 MAX_ITERATIONS=300、:124 DEFAULT_NODE_MIN_GAP_PX=4.0、:130 DEFAULT_NODE_LINE_MIN_GAP_PX=2.0。
        val config = AssociationOverlapConfig.Default

        assertEquals(AssociationOverlapLimits.MAX_NODES, config.maxNodes)
        assertEquals(AssociationOverlapLimits.MAX_ITERATIONS, config.maxIterations)
        assertEquals(AssociationOverlapLimits.DEFAULT_NODE_MIN_GAP_PX, config.nodeMinGap, 1e-9)
        assertEquals(AssociationOverlapLimits.DEFAULT_NODE_LINE_MIN_GAP_PX, config.nodeLineMinGap, 1e-9)
    }

    @Test
    fun `闸门序非法配置先于节点键重复`() {
        // Resolver L34-42 闸门①（配置非法）先于 L52 闸门②（键重复）；两者同犯时应归非法配置。
        val nodes = listOf(node("A", 0.0, 0.0), node("A", 30.0, 0.0))
        val config = AssociationOverlapConfig(nodeMinGap = -1.0)

        val state = AssociationOverlapResolver.resolve(nodes, emptyList(), config)

        assertEquals(AssociationOverlapRejectReason.INVALID_CONFIG, rejected(state).reason)
    }

    @Test
    fun `闸门序键重复先于半径非正`() {
        // Resolver L52-59 闸门②（键重复）先于 L63 闸门③（半径非正）；两者同犯时应归键重复。
        val nodes = listOf(node("A", 0.0, 0.0), node("A", 30.0, 0.0, radius = 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.DUPLICATE_KEY, out.reason)
        assertEquals("A", out.badNodeKey)
    }

    @Test
    fun `闸门序半径非正先于坐标非有限`() {
        // Resolver L63-69 闸门③（半径非正）先于 L70-76 闸门④（坐标非有限）；两者同犯时应归半径非正。
        val nodes = listOf(node("A", Double.NaN, 0.0, radius = 0.0), node("B", 30.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        assertEquals(AssociationOverlapRejectReason.RADIUS_NON_POSITIVE, rejected(state).reason)
    }

    @Test
    fun `闸门序悬空边先于非法线宽`() {
        // Resolver L89-102 悬空端判定先于 L103 线宽合法性；两者同犯时应归悬空边。
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 30.0, 0.0))
        val edges = listOf(edge("e1", "ghost", "B", width = -2.0))

        val state = AssociationOverlapResolver.resolve(nodes, edges)

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.DANGLING_EDGE, out.reason)
        assertEquals("e1", out.danglingEdgeId)
        assertEquals("ghost", out.missingNodeKey)
    }

    @Test
    fun `节点数超硬上限拒绝并回带实际条数`() {
        // Resolver L80-86 闸门⑤：节点数 > maxNodes 整批拒绝，overLimitCount 回带实际节点条数。
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 40.0, 0.0), node("C", 80.0, 0.0))
        val config = AssociationOverlapConfig(maxNodes = 2)

        val state = AssociationOverlapResolver.resolve(nodes, emptyList(), config)

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.NODE_OVER_LIMIT, out.reason)
        assertEquals(3, out.overLimitCount)
    }

    @Test
    fun `半径非有限NaN拒绝归半径非正`() {
        // Resolver L63：radius.isFinite() 不成立即半径非正；NaN 半径归 RADIUS_NON_POSITIVE。
        val nodes = listOf(node("A", 0.0, 0.0, radius = Double.NaN), node("B", 30.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.RADIUS_NON_POSITIVE, out.reason)
        assertEquals("A", out.badNodeKey)
    }

    @Test
    fun `线宽非有限NaN拒绝归线宽非法`() {
        // Resolver L103：lineWidth.isFinite() 不成立即线宽非法；NaN 线宽归 LINE_WIDTH_INVALID。
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 30.0, 0.0))
        val edges = listOf(edge("e1", "A", "B", width = Double.NaN))

        val state = AssociationOverlapResolver.resolve(nodes, edges)

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.LINE_WIDTH_INVALID, out.reason)
        assertEquals("e1", out.danglingEdgeId)
    }

    @Test
    fun `上限配置零值拒绝`() {
        // Resolver L35：maxNodes ≤0 或 maxIterations ≤0 同属 INVALID_CONFIG，区别于设计内降级。
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 30.0, 0.0))

        val byNodesZero = AssociationOverlapResolver.resolve(
            nodes, emptyList(), AssociationOverlapConfig(maxNodes = 0),
        )
        val byIterZero = AssociationOverlapResolver.resolve(
            nodes, emptyList(), AssociationOverlapConfig(maxIterations = 0),
        )

        assertEquals(AssociationOverlapRejectReason.INVALID_CONFIG, rejected(byNodesZero).reason)
        assertEquals(AssociationOverlapRejectReason.INVALID_CONFIG, rejected(byIterZero).reason)
    }

    @Test
    fun `无重叠输出按键字典序稳定回带`() {
        // Resolver L113 稳定序排队；L160-161 无推动原样回 NoOverlap，输出顺序不依赖输入序。
        val shuffled = listOf(node("C", 80.0, 0.0), node("A", 0.0, 0.0), node("B", 40.0, 0.0))

        val state = AssociationOverlapResolver.resolve(shuffled, emptyList())

        assertEquals(listOf("A", "B", "C"), noOverlap(state).nodes.map { it.id })
    }
}
