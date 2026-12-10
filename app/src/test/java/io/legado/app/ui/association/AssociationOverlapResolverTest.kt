package io.legado.app.ui.association

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关系图重叠检测与最小间距重排求解器单测：无重叠原样、两节点轻叠推开、三节点链式推开、
 * 中心重合拒绝、半径零拒绝、键重复拒绝、悬空边拒绝、节点压线推开、连线不重叠不动、迭代收敛、
 * 超迭代拒绝带残余对、稳定序、幂等、轻重叠推开量更小、二十节点大样本、确定序、非有限坐标拒绝、
 * 非法线宽拒绝、非法配置拒绝、空图原样。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断原因码、载荷键、间距守恒与回带坐标。
 */
class AssociationOverlapResolverTest {

    private fun node(id: String, x: Double, y: Double, radius: Double = 5.0) =
        AssociationOverlapNode(id, x, y, radius)

    private fun edge(id: String, from: String, to: String, width: Double = 2.0) =
        AssociationOverlapEdge(id, from, to, width)

    private fun resolved(state: AssociationOverlapResult): AssociationOverlapResult.Resolved =
        state as AssociationOverlapResult.Resolved

    private fun noOverlap(state: AssociationOverlapResult): AssociationOverlapResult.NoOverlap =
        state as AssociationOverlapResult.NoOverlap

    private fun rejected(state: AssociationOverlapResult): AssociationOverlapResult.Rejected =
        state as AssociationOverlapResult.Rejected

    private fun distance(a: AssociationOverlapNode, b: AssociationOverlapNode): Double =
        hypot(a.centerX - b.centerX, a.centerY - b.centerY)

    // ── 主路径：检测与推开 ──

    @Test
    fun `无重叠节点原样返回NoOverlap`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 30.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = noOverlap(state)
        assertEquals(listOf("A", "B"), out.nodes.map { it.id })
        assertEquals(0.0, out.nodes.first { it.id == "A" }.centerX, 1e-9)
        assertEquals(0.0, out.nodes.first { it.id == "A" }.centerY, 1e-9)
        assertEquals(30.0, out.nodes.first { it.id == "B" }.centerX, 1e-9)
    }

    @Test
    fun `两节点轻微重叠被推开至满足最小间距`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = resolved(state)
        assertEquals(listOf("A", "B"), out.pushedIds)
        val a = out.nodes.first { it.id == "A" }
        val b = out.nodes.first { it.id == "B" }
        assertTrue(distance(a, b) >= 14.0 - 1e-6)
        assertTrue(out.totalDisplacement > 0.0)
    }

    @Test
    fun `三节点链式推开两端与中间均落位`() {
        val nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 10.0, 0.0),
            node("C", 20.0, 0.0),
        )

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = resolved(state)
        // 中间节点受两侧等量对推净位移为零，不进被推动清单；两端节点外推落位。
        assertEquals(listOf("A", "C"), out.pushedIds)
        val byId = out.nodes.associateBy { it.id }
        assertTrue(distance(byId.getValue("A"), byId.getValue("B")) >= 14.0 - 1e-6)
        assertTrue(distance(byId.getValue("B"), byId.getValue("C")) >= 14.0 - 1e-6)
    }

    @Test
    fun `迭代收敛输出已重排态`() {
        val nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 10.0, 0.0),
            node("C", 5.0, 9.0),
        )

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        assertTrue(state is AssociationOverlapResult.Resolved)
        val out = resolved(state)
        val byId = out.nodes.associateBy { it.id }
        assertTrue(distance(byId.getValue("A"), byId.getValue("B")) >= 14.0 - 1e-6)
        assertTrue(distance(byId.getValue("A"), byId.getValue("C")) >= 14.0 - 1e-6)
        assertTrue(distance(byId.getValue("B"), byId.getValue("C")) >= 14.0 - 1e-6)
    }

    @Test
    fun `节点压线被推离连线`() {
        val nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 100.0, 0.0),
            node("C", 50.0, 3.0),
        )
        val edges = listOf(edge("e1", "A", "B"))

        val state = AssociationOverlapResolver.resolve(nodes, edges)

        val out = resolved(state)
        assertTrue(out.pushedIds.contains("C"))
        val c = out.nodes.first { it.id == "C" }
        // 边为水平线段；推开后节点到边的距离 ≥ 半径5 + 半线宽1 + 连线留白2 = 8。
        assertTrue(kotlin.math.abs(c.centerY) >= 8.0 - 1e-6)
        assertTrue(c.centerX in 0.0..100.0)
    }

    @Test
    fun `连线不重叠节点保持不动`() {
        val nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 100.0, 0.0),
            node("C", 50.0, 20.0),
        )
        val edges = listOf(edge("e1", "A", "B"))

        val state = AssociationOverlapResolver.resolve(nodes, edges)

        val out = noOverlap(state)
        val c = out.nodes.first { it.id == "C" }
        assertEquals(50.0, c.centerX, 1e-9)
        assertEquals(20.0, c.centerY, 1e-9)
    }

    // ── 拒绝出口 ──

    @Test
    fun `中心完全重合拒绝并携带键对`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 0.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.COINCIDENT_CENTERS, out.reason)
        assertEquals("A" to "B", out.coincidentPair)
    }

    @Test
    fun `半径为零拒绝`() {
        val nodes = listOf(node("A", 0.0, 0.0, 0.0), node("B", 30.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.RADIUS_NON_POSITIVE, out.reason)
        assertEquals("A", out.badNodeKey)
    }

    @Test
    fun `半径为负拒绝`() {
        val nodes = listOf(node("A", 0.0, 0.0, -1.0), node("B", 30.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.RADIUS_NON_POSITIVE, out.reason)
    }

    @Test
    fun `节点键重复拒绝`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("A", 30.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.DUPLICATE_KEY, out.reason)
        assertEquals("A", out.badNodeKey)
    }

    @Test
    fun `连线端键不存在拒绝并携带连线与缺失键`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 30.0, 0.0))
        val edges = listOf(edge("e1", "A", "ghost"))

        val state = AssociationOverlapResolver.resolve(nodes, edges)

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.DANGLING_EDGE, out.reason)
        assertEquals("e1", out.danglingEdgeId)
        assertEquals("ghost", out.missingNodeKey)
    }

    @Test
    fun `非有限坐标拒绝`() {
        val nodes = listOf(node("A", Double.NaN, 0.0), node("B", 30.0, 0.0))

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.NON_FINITE_COORD, out.reason)
        assertEquals("A", out.badNodeKey)
    }

    @Test
    fun `非法线宽拒绝`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 30.0, 0.0))
        val edges = listOf(edge("e1", "A", "B", -2.0))

        val state = AssociationOverlapResolver.resolve(nodes, edges)

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.LINE_WIDTH_INVALID, out.reason)
        assertEquals("e1", out.danglingEdgeId)
    }

    @Test
    fun `非法间距配置拒绝`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 30.0, 0.0))
        val config = AssociationOverlapConfig(nodeMinGap = -1.0)

        val state = AssociationOverlapResolver.resolve(nodes, emptyList(), config)

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.INVALID_CONFIG, out.reason)
    }

    @Test
    fun `超迭代拒绝并回带残余重叠对`() {
        val nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 10.0, 0.0),
            node("C", 20.0, 0.0),
            node("D", 30.0, 0.0),
        )
        val config = AssociationOverlapConfig(maxIterations = 1)

        val state = AssociationOverlapResolver.resolve(nodes, emptyList(), config)

        val out = rejected(state)
        assertEquals(AssociationOverlapRejectReason.ITERATION_LIMIT_UNCONVERGED, out.reason)
        assertTrue(out.residualPairs.isNotEmpty())
        assertTrue(out.residualPairs.all { it.kind == AssociationOverlapPairKind.NODE_NODE })
    }

    // ── 确定性与幂等 ──

    @Test
    fun `输出按节点键字典序稳定回带`() {
        val shuffled = listOf(
            node("C", 20.0, 0.0),
            node("A", 0.0, 0.0),
            node("B", 10.0, 0.0),
        )

        val state = AssociationOverlapResolver.resolve(shuffled, emptyList())

        val out = resolved(state)
        assertEquals(listOf("A", "B", "C"), out.nodes.map { it.id })
        // 链式三点中间节点受两侧等量对推净位移为零，不进被推动清单（同「三节点链式推开」用例口径）。
        assertEquals(listOf("A", "C"), out.pushedIds)
    }

    @Test
    fun `幂等：重排结果再求解落NoOverlap`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 0.0))

        val first = resolved(AssociationOverlapResolver.resolve(nodes, emptyList()))
        val second = AssociationOverlapResolver.resolve(first.nodes, emptyList())

        assertTrue(second is AssociationOverlapResult.NoOverlap)
        val secondOut = noOverlap(second)
        assertEquals(first.nodes.map { it.id }, secondOut.nodes.map { it.id })
        first.nodes.forEach { original ->
            val after = secondOut.nodes.first { it.id == original.id }
            assertEquals(original.centerX, after.centerX, 1e-9)
            assertEquals(original.centerY, after.centerY, 1e-9)
        }
    }

    @Test
    fun `同输入两次求解逐字段一致`() {
        val nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 10.0, 0.0),
            node("C", 5.0, 9.0),
        )

        val first = AssociationOverlapResolver.resolve(nodes, emptyList())
        val second = AssociationOverlapResolver.resolve(nodes.reversed(), emptyList())

        val f = resolved(first)
        val s = resolved(second)
        assertEquals(f.nodes.map { it.id }, s.nodes.map { it.id })
        f.nodes.zip(s.nodes).forEach { (x, y) ->
            assertEquals(x.centerX, y.centerX, 1e-9)
            assertEquals(x.centerY, y.centerY, 1e-9)
        }
        assertEquals(f.totalDisplacement, s.totalDisplacement, 1e-9)
    }

    @Test
    fun `轻重叠对推开量小于强重叠对`() {
        // P 对圆心距 13（穿透 1），Q 对圆心距 6（穿透 8），两对相距足够远互不干扰。
        val nodes = listOf(
            node("P1", 0.0, 0.0),
            node("P2", 13.0, 0.0),
            node("Q1", 100.0, 0.0),
            node("Q2", 106.0, 0.0),
        )

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        val out = resolved(state)
        val byId = out.nodes.associateBy { it.id }
        val p1Move = hypot(byId.getValue("P1").centerX, byId.getValue("P1").centerY)
        val q1Move = hypot(byId.getValue("Q1").centerX - 100.0, byId.getValue("Q1").centerY)
        assertTrue(p1Move < q1Move)
    }

    @Test
    fun `二十节点网格大样本无残余重叠`() {
        val nodes = buildList {
            var index = 0
            for (row in 0 until 4) {
                for (col in 0 until 5) {
                    add(node("N$index", col * 40.0, row * 40.0))
                    index += 1
                }
            }
        }

        val state = AssociationOverlapResolver.resolve(nodes, emptyList())

        assertFalse(state is AssociationOverlapResult.Rejected)
        val out = when (state) {
            is AssociationOverlapResult.Resolved -> state.nodes
            is AssociationOverlapResult.NoOverlap -> state.nodes
            is AssociationOverlapResult.Rejected -> fail("大样本不应被拒绝")
        }
        for (i in out.indices) {
            for (j in i + 1 until out.size) {
                assertTrue(distance(out[i], out[j]) >= 14.0 - 1e-6)
            }
        }
    }

    @Test
    fun `空图原样返回空NoOverlap`() {
        val state = AssociationOverlapResolver.resolve(emptyList(), emptyList())

        val out = noOverlap(state)
        assertTrue(out.nodes.isEmpty())
    }

    private fun fail(message: String): Nothing = throw AssertionError(message)
}
