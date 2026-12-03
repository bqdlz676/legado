package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 人物关系图投影单测：主路径（单点居中 / 两点等比 / 留边 / 档位吸附 / 聚簇 / 代表选取 /
 * 标签避让 / 边宽分段）+ 边界（空图 / NaN / 视窗 0 / 簇阈值 ≤0 / 缩放越界 / 越界边）
 * + 机制项（超密降级 / 确定性）。
 */
class RelationGraphProjectionTest {

    private fun node(id: String, x: Double, y: Double, label: String = id) =
        RelationGraphNode(id, label, x, y)

    private fun edge(a: Int, b: Int, strength: Double = 0.5) =
        RelationGraphEdge(a, b, strength)

    private fun projected(result: RelationGraphProjected): RelationGraphProjected.Projected {
        assertTrue(result is RelationGraphProjected.Projected)
        return result as RelationGraphProjected.Projected
    }

    @Test
    fun `empty graph returns Empty branch`() {
        val result = RelationGraphProjection.project(emptyList(), emptyList(), 400.0, 300.0)

        assertTrue(result is RelationGraphProjected.Empty)
    }

    @Test
    fun `single node maps to viewport center`() {
        val nodes = listOf(node("A", 0.0, 0.0))

        val result = projected(RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0))

        assertEquals(200.0, result.nodes.single().x.toDouble(), 1e-9)
        assertEquals(150.0, result.nodes.single().y.toDouble(), 1e-9)
    }

    @Test
    fun `two nodes keep uniform aspect ratio after fit scale`() {
        val nodes = listOf(node("A", -50.0, -30.0), node("B", 50.0, 30.0))

        val result = projected(RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0))

        val a = result.nodes[0]
        val b = result.nodes[1]
        val dx = b.x - a.x
        val dy = b.y - a.y
        // 等比缩放：屏幕纵横比必须等于世界纵横比 60/100 = 0.6。
        assertEquals(0.6, kotlin.math.abs(dy / dx), 1e-9)
        assertTrue(dx > 0.0 && kotlin.math.abs(dy) > 0.0)
    }

    @Test
    fun `fit scale keeps every node inside the margin band`() {
        val nodes = listOf(node("A", -1000.0, -500.0), node("B", 1000.0, 500.0))
        val cfg = RelationProjectionConfig.Default

        val result = projected(
            RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0, cfg),
        )

        for (p in result.nodes) {
            assertTrue(p.x >= cfg.margin - 1e-9 && p.x <= 400.0 - cfg.margin + 1e-9)
            assertTrue(p.y >= cfg.margin - 1e-9 && p.y <= 300.0 - cfg.margin + 1e-9)
        }
    }

    @Test
    fun `continuous zoom snaps to nearest discrete step`() {
        // 请求 1.24，步长 0.5、下限 0.25：最近档位为 1.25。
        val cfg = RelationProjectionConfig.Default.copy(zoom = 1.24, zoomStep = 0.5, minZoom = 0.25)
        val nodes = listOf(node("A", -50.0, -30.0), node("B", 50.0, 30.0))

        val result = projected(RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0, cfg))

        assertEquals(1.25, result.effectiveZoom.toDouble(), 1e-9)
    }

    @Test
    fun `nearby nodes merge into one cluster`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 0.0, 0.05), node("C", 100.0, 0.0))

        val result = projected(RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0))

        assertEquals(2, result.clusters.size)
        val cluster = result.clusters.first { it.size == 2 }
        assertEquals(2, cluster.size)
        assertEquals(2, result.nodes[0].clusterSize)
        assertEquals(2, result.nodes[1].clusterSize)
        assertEquals(1, result.nodes[2].clusterSize)
    }

    @Test
    fun `cluster representative picks strongest member with deterministic tie break`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 0.0, 0.05), node("C", 100.0, 0.0))
        val edges = listOf(edge(0, 1, 0.9))

        val result = projected(RelationGraphProjection.project(nodes, edges, 400.0, 300.0))

        val cluster = result.clusters.first { it.size == 2 }
        // A/B 加权度同为 0.9，平局按原下标升序 → 代表为 A。
        assertEquals("A", cluster.representativeId(result.nodes))
    }

    @Test
    fun `label collision shifts node to alternate slot`() {
        // 两节点水平贴近：A 占右上后，B 的右上矩形与之相交，必须换到下一候选位。
        val nodes = listOf(node("A", 100.0, 150.0), node("B", 110.0, 150.0))

        val result = projected(RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0))

        val aPlacement = result.nodes[0].labelPlacement
        val bPlacement = result.nodes[1].labelPlacement
        assertEquals(LabelSlot.TOP_RIGHT, aPlacement?.slot)
        assertFalse(bPlacement?.hidden == true)
        assertTrue(bPlacement?.slot != LabelSlot.TOP_RIGHT)
    }

    @Test
    fun `over dense graph degrades to representative-only labels`() {
        val nodes = (0 until 5).map { node("N$it", it * 50.0, 0.0) }
        val cfg = RelationProjectionConfig.Default.copy(maxLabeledNodes = 2)

        val result = RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0, cfg)

        assertTrue(result is RelationGraphProjected.Degraded)
        val degraded = result as RelationGraphProjected.Degraded
        assertEquals(ProjectionDegradationReason.TOO_DENSE_LABELS, degraded.reason)
        assertEquals(5, degraded.partial.nodes.size)
        assertTrue(degraded.partial.nodes.all { it.labelPlacement?.hidden == true })
    }

    @Test
    fun `non finite coordinates are rejected up front`() {
        val nanNodes = listOf(node("A", Double.NaN, 0.0), node("B", 1.0, 1.0))
        val nanResult = RelationGraphProjection.project(nanNodes, emptyList(), 400.0, 300.0)
        assertTrue(nanResult is RelationGraphProjected.InsufficientData)
        assertEquals(
            InsufficientDataReason.NON_FINITE_INPUT,
            (nanResult as RelationGraphProjected.InsufficientData).reason,
        )

        val infNodes = listOf(node("A", 0.0, Double.POSITIVE_INFINITY), node("B", 1.0, 1.0))
        val infResult = RelationGraphProjection.project(infNodes, emptyList(), 400.0, 300.0)
        assertTrue(infResult is RelationGraphProjected.InsufficientData)
        assertEquals(
            InsufficientDataReason.NON_FINITE_INPUT,
            (infResult as RelationGraphProjected.InsufficientData).reason,
        )
    }

    @Test
    fun `zero viewport size is rejected`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 10.0))

        val result = RelationGraphProjection.project(nodes, emptyList(), 0.0, 300.0)

        assertTrue(result is RelationGraphProjected.InsufficientData)
        assertEquals(
            InsufficientDataReason.INVALID_VIEWPORT,
            (result as RelationGraphProjected.InsufficientData).reason,
        )
    }

    @Test
    fun `zoom out of range is clamped to configured bounds`() {
        val nodes = listOf(node("A", -50.0, -30.0), node("B", 50.0, 30.0))
        val high = RelationProjectionConfig.Default.copy(zoom = 100.0, maxZoom = 4.0)
        val low = RelationProjectionConfig.Default.copy(zoom = -10.0, minZoom = 0.25)

        val highResult = projected(RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0, high))
        val lowResult = projected(RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0, low))

        assertEquals(4.0, highResult.effectiveZoom.toDouble(), 1e-9)
        assertEquals(0.25, lowResult.effectiveZoom.toDouble(), 1e-9)
    }

    @Test
    fun `cluster threshold non positive is rejected`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 10.0))
        val cfg = RelationProjectionConfig.Default.copy(clusterThresholdPx = 0.0)

        val result = RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0, cfg)

        assertTrue(result is RelationGraphProjected.InsufficientData)
        assertEquals(
            InsufficientDataReason.INVALID_CLUSTER_THRESHOLD,
            (result as RelationGraphProjected.InsufficientData).reason,
        )
    }

    @Test
    fun `edge width is segmented by strength bucket`() {
        val nodes = listOf(
            node("A", 0.0, 0.0),
            node("B", 60.0, 0.0),
            node("C", 120.0, 0.0),
            node("D", 180.0, 0.0),
        )
        val edges = listOf(edge(0, 1, 0.9), edge(1, 2, 0.5), edge(2, 3, 0.1))

        val result = projected(RelationGraphProjection.project(nodes, edges, 400.0, 300.0))

        assertEquals(3.0, result.edges[0].width.toDouble(), 1e-9)
        assertEquals(2.0, result.edges[1].width.toDouble(), 1e-9)
        assertEquals(1.0, result.edges[2].width.toDouble(), 1e-9)
    }

    @Test
    fun `edge index out of range is rejected`() {
        val nodes = listOf(node("A", 0.0, 0.0), node("B", 10.0, 0.0))

        val result = RelationGraphProjection.project(nodes, listOf(edge(0, 5)), 400.0, 300.0)

        assertTrue(result is RelationGraphProjected.InsufficientData)
        assertEquals(
            InsufficientDataReason.EDGE_INDEX_OUT_OF_RANGE,
            (result as RelationGraphProjected.InsufficientData).reason,
        )
    }

    @Test
    fun `same input projects to identical output deterministically`() {
        val nodes = listOf(
            node("A", 0.0, -60.0),
            node("B", 52.0, 30.0),
            node("C", -52.0, 30.0),
        )
        val edges = listOf(edge(0, 1, 0.8), edge(1, 2, 0.4), edge(2, 0, 0.2))

        val first = projected(RelationGraphProjection.project(nodes, edges, 400.0, 300.0))
        val second = projected(RelationGraphProjection.project(nodes, edges, 400.0, 300.0))

        assertEquals(first.nodes, second.nodes)
        assertEquals(first.edges, second.edges)
        assertEquals(first.clusters, second.clusters)
        assertEquals(first.effectiveZoom, second.effectiveZoom, 1e-9)
    }

    @Test
    fun `spread nodes project inside viewport diagonal and stay finite`() {
        val nodes = listOf(node("A", -200.0, 120.0), node("B", 200.0, -120.0))

        val result = projected(RelationGraphProjection.project(nodes, emptyList(), 400.0, 300.0))

        val halfDiagonal = hypot(200.0, 150.0)
        for (p in result.nodes) {
            assertTrue(p.x.isFinite() && p.y.isFinite())
            // 等比适配后任一节点到视窗中心的距离不得超过半对角线。
            assertTrue(hypot(p.x - 200.0, p.y - 150.0) <= halfDiagonal + 1e-9)
        }
    }
}
