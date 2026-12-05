package io.legado.app.core.text.layout.graph

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关系图圈层分配 / 环形布局 / 力导向单帧 / 重叠避让 / 边剪枝 / 统计口径单测。
 * 纯 JVM 夹具，不读资产、不联网、不依赖兄弟包。
 */
class GraphLayoutKernelTest {

    private fun node(
        id: String,
        weight: Double,
        ring: GraphRing,
        x: Double = 0.0,
        y: Double = 0.0,
    ): GraphNode = GraphNode.create(id, weight, ring, x, y)

    /** ① 权重越 [0,1] 钳到边界并标 clamped；区间内不标。 */
    @Test
    fun `weight out of range clamped and marked`() {
        val low = node("L", -0.2, GraphRing.OUTER)
        assertTrue(low.clamped)
        assertEquals(0.0, low.weight, 1e-9)

        val high = node("H", 1.5, GraphRing.CORE)
        assertTrue(high.clamped)
        assertEquals(1.0, high.weight, 1e-9)

        val mid = node("M", 0.5, GraphRing.NEAR)
        assertFalse(mid.clamped)
        assertEquals(0.5, mid.weight, 1e-9)
    }

    /** ② 阈值逆序（coreCut > nearCut）判 invalid，回落默认外圈；合法序按高低落档。 */
    @Test
    fun `reversed thresholds invalid and fall back to default ring`() {
        val reversed = GraphNode.ringOf(0.9, coreCut = 0.7, nearCut = 0.4)
        assertTrue(reversed.invalid)
        assertEquals(GraphRing.OUTER, reversed.ring)

        assertEquals(GraphRing.CORE, GraphNode.ringOf(0.9, 0.4, 0.7).ring)
        assertEquals(GraphRing.NEAR, GraphNode.ringOf(0.5, 0.4, 0.7).ring)
        assertEquals(GraphRing.OUTER, GraphNode.ringOf(0.1, 0.4, 0.7).ring)
        assertFalse(GraphNode.ringOf(0.5, 0.4, 0.7).invalid)
    }

    /** ③ 圈层分配落在对应半径圆环上：到圆心距离等于本圈半径。 */
    @Test
    fun `rings land on their assigned radii`() {
        val nodes = listOf(
            node("c", 0.9, GraphRing.CORE),
            node("n", 0.5, GraphRing.NEAR),
            node("o", 0.2, GraphRing.OUTER),
        )
        val result = RingLayout.assign(nodes, centerX = 100.0, centerY = 120.0, radii = listOf(40.0, 90.0, 150.0))
        assertFalse(result.invalid)
        val byId = result.nodes.associateBy { it.id }
        assertEquals(40.0, hypot(byId.getValue("c").x - 100.0, byId.getValue("c").y - 120.0), 1e-9)
        assertEquals(90.0, hypot(byId.getValue("n").x - 100.0, byId.getValue("n").y - 120.0), 1e-9)
        assertEquals(150.0, hypot(byId.getValue("o").x - 100.0, byId.getValue("o").y - 120.0), 1e-9)
    }

    /** ④ 同圈按权重降序排布，角度均匀分布：相邻夹角相等，最重节点落正上方。 */
    @Test
    fun `same ring sorted by weight desc and evenly spaced`() {
        val nodes = listOf(
            node("low", 0.3, GraphRing.NEAR),
            node("high", 0.9, GraphRing.NEAR),
            node("mid", 0.6, GraphRing.NEAR),
        )
        val result = RingLayout.assign(nodes, 0.0, 0.0, listOf(40.0, 90.0, 150.0))
        val byId = result.nodes.associateBy { it.id }
        // 最重节点 i=0 落 -π/2 正上方。
        assertEquals(-90.0, byId.getValue("high").y, 1e-9)
        assertEquals(0.0, byId.getValue("high").x, 1e-9)

        val angles = result.nodes
            .map { atan2(it.y, it.x) }
            .sorted()
        val gap = 2.0 * PI / 3.0
        assertEquals(gap, angles[1] - angles[0], 1e-9)
        assertEquals(gap, angles[2] - angles[1], 1e-9)
    }

    /** ⑤ 半径表不足三档判 invalid，回落默认半径，节点坐标照常产出。 */
    @Test
    fun `short radii table invalid and falls back to defaults`() {
        val nodes = listOf(node("a", 0.8, GraphRing.CORE))
        val result = RingLayout.assign(nodes, 0.0, 0.0, radii = listOf(40.0, 90.0))
        assertTrue(result.invalid)
        assertEquals(1, result.nodes.size)
        assertEquals(80.0, hypot(result.nodes.first().x, result.nodes.first().y), 1e-9)
    }

    /** ⑥ 一帧斥力后：相离节点被推开，间距大于初始。 */
    @Test
    fun `repulsion pushes apart in one frame`() {
        val nodes = listOf(
            node("a", 0.8, GraphRing.CORE, 0.0, 0.0),
            node("b", 0.7, GraphRing.CORE, 0.1, 0.1),
        )
        val before = hypot(0.1, 0.1)
        val result = ForceStep.step(nodes, emptyList(), dtMs = 16.0, repelK = 10.0, springK = 0.0, damping = 1.0)
        val after = hypot(result.nodes[0].x - result.nodes[1].x, result.nodes[0].y - result.nodes[1].y)
        assertTrue(after > before)
        assertTrue(result.totalDisplacement > 0.0)
        assertFalse(result.repelSkipped)
    }

    /** ⑦ 帧长越 [0,64]ms 被钳制并留 dtClamped 痕；负值同样钳制。 */
    @Test
    fun `dt outside 0 to 64 is clamped`() {
        val nodes = listOf(
            node("a", 0.8, GraphRing.CORE, 0.0, 0.0),
            node("b", 0.7, GraphRing.CORE, 1.0, 0.0),
        )
        val over = ForceStep.step(nodes, emptyList(), dtMs = 200.0, repelK = 1.0, springK = 0.0, damping = 1.0)
        assertTrue(over.dtClamped)
        val under = ForceStep.step(nodes, emptyList(), dtMs = -5.0, repelK = 1.0, springK = 0.0, damping = 1.0)
        assertTrue(under.dtClamped)
        val ok = ForceStep.step(nodes, emptyList(), dtMs = 16.0, repelK = 1.0, springK = 0.0, damping = 1.0)
        assertFalse(ok.dtClamped)
    }

    /** ⑧ 力参数 ≤0 判跳过并留痕：斥力跳过则重合点不分离，弹簧 / 阻尼跳过各自标痕。 */
    @Test
    fun `nonpositive force parameter skips that force`() {
        val nodes = listOf(
            node("a", 0.8, GraphRing.CORE, 0.0, 0.0),
            node("b", 0.7, GraphRing.CORE, 0.0, 0.0),
        )
        val noRepel = ForceStep.step(nodes, emptyList(), 16.0, repelK = 0.0, springK = 0.0, damping = 1.0)
        assertTrue(noRepel.repelSkipped)
        assertEquals(0.0, noRepel.totalDisplacement, 1e-9)

        val edge = ForceEdge(0, 1, 0.8)
        val noSpring = ForceStep.step(nodes, listOf(edge), 16.0, repelK = 0.0, springK = 0.0, damping = 1.0)
        assertTrue(noSpring.springSkipped)

        val noDamping = ForceStep.step(nodes, emptyList(), 16.0, repelK = 0.0, springK = 0.0, damping = 0.0)
        assertTrue(noDamping.dampingSkipped)
    }

    /** ⑨ 重合重叠节点沿连线方向被推开，达到最小间距且不记 piled。 */
    @Test
    fun `overlapping nodes are separated`() {
        val nodes = listOf(
            node("a", 0.8, GraphRing.NEAR, 0.0, 0.0),
            node("b", 0.7, GraphRing.NEAR, 0.0, 0.0),
        )
        val result = OverlapShift.separate(nodes, minGapPx = 20.0, maxRounds = 3)
        val distance = hypot(result.nodes[0].x - result.nodes[1].x, result.nodes[0].y - result.nodes[1].y)
        assertTrue(distance >= 20.0 - 1e-6)
        assertFalse(result.piled)
        assertFalse(result.clamped)
    }

    /** ⑩ 边剪枝按强度降序保留；超上限标 thinned，弱边标 weakDropped。 */
    @Test
    fun `edges pruned by strength with thinned and dropped marks`() {
        val edges = listOf(
            ForceEdge(0, 1, 0.3),
            ForceEdge(0, 2, 0.9),
            ForceEdge(1, 2, 0.5),
            ForceEdge(2, 3, 0.1),
            ForceEdge(0, 3, 0.7),
        )
        val result = EdgePrune.prune(edges, maxEdges = 3, minStrength = 0.2)
        assertTrue(result.thinned)
        assertTrue(result.weakDropped)
        assertEquals(listOf(0.9, 0.7, 0.5), result.kept.map { it.strength })
        assertEquals(2, result.dropped.size)
        assertEquals(3, result.kept.size)
    }

    /** ⑪ 统计与输入一致：节点 / 边 / 分圈 / 保留边数 / 留痕计数逐项对账。 */
    @Test
    fun `stats match input`() {
        val nodes = listOf(
            node("a", 0.9, GraphRing.CORE),
            node("b", 0.5, GraphRing.NEAR),
            node("c", 0.2, GraphRing.OUTER),
            node("bad", 1.5, GraphRing.OUTER),
        )
        val edges = listOf(ForceEdge(0, 1, 0.8), ForceEdge(1, 2, 0.4), ForceEdge(2, 3, 0.1))
        val pruned = EdgePrune.prune(edges, maxEdges = 2, minStrength = 0.2)
        val stats = GraphStatsFactory.summarize(
            nodes = nodes,
            edges = edges,
            retainedEdges = pruned.kept,
            frameDisplacement = 12.5,
            extraClamped = 1,
            invalidCount = 2,
            piled = true,
        )
        assertEquals(4, stats.nodeCount)
        assertEquals(3, stats.edgeCount)
        assertEquals(1, stats.coreCount)
        assertEquals(1, stats.nearCount)
        assertEquals(2, stats.outerCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(2, stats.invalidCount)
        assertEquals(1, stats.piledCount)
        assertEquals(12.5, stats.frameDisplacement, 1e-9)
        assertEquals(2, stats.retainedEdgeCount)
    }
}
