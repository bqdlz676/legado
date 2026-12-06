package io.legado.app.ui.components.graph

import io.legado.app.help.person.graph.Appearance
import io.legado.app.help.person.graph.Edge
import io.legado.app.help.person.graph.Graph
import io.legado.app.help.person.graph.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D14 力导向模型验收（路线 §三.6：JVM 层测力模型收敛与截断规则；状态迁移纯函数）。
 *
 * 覆盖：① 力模型收敛（Verlet + 阻尼，节点不飞散、末步位移趋小）；
 * ② 60 节点上限按共现权重截断、中心必留；③ 点击换中心状态迁移（旧一层收回、新一层展开）；
 * ④ 空图谱兜底不崩。夹具人名用单字母标识，不依赖语料种子。
 */
class RelationForceModelTest {

    private fun node(id: String, count: Int): Node = Node(
        id = id,
        name = id,
        faction = "other",
        count = count,
        appearances = emptyList<Appearance>(),
        identity = "",
        lifeSpan = "",
        aliases = emptyList(),
    )

    private fun edge(source: String, target: String, weight: Int, label: String = "co"): Edge =
        Edge(source = source, target = target, weight = weight, label = label, chapters = emptyList())

    // ---------- 力模型收敛 ----------

    @Test
    fun `收敛后节点留在画布内且末步位移趋小`() {
        val nodes = (1..6).map { node("n$it", count = it) }
        val links = listOf(
            ForceLink("n1", "n2", 3, "co"),
            ForceLink("n2", "n3", 3, "co"),
            ForceLink("n3", "n4", 3, "co"),
            ForceLink("n4", "n5", 3, "co"),
            ForceLink("n5", "n6", 3, "co"),
            ForceLink("n6", "n1", 3, "co"),
        )
        val view = RelationView(
            centerId = "n1",
            nodes = nodes.map { it.toForceNode() },
            links = links,
            truncatedCount = 0,
        ).initialLayout(W, H)

        val converged = ForcePhysics.settle(view.nodes, view.links, W, H)
        assertTrue("300 步内应达到收敛判据", converged)

        // 边界兜底：所有节点夹在画布范围内，不飞散出界。
        view.nodes.forEach { n ->
            assertTrue(n.x in 0f..W)
            assertTrue(n.y in 0f..H)
        }

        // 收敛后再走一步，最大位移应落在小位移阈值内（不再大幅振荡）。
        val displace = ForcePhysics.step(view.nodes, view.links, W, H)
        assertTrue(displace < ForcePhysics.CONVERGENCE_MAX_DISPLACE_PX)
    }

    // ---------- 截断规则 ----------

    @Test
    fun `超上限按共现权重截断且中心保留`() {
        // 中心 A + 65 个邻居；邻居连边权重随序号递增，高权重者优先保留。
        val center = node("A", count = 20)
        val neighbors = (1..65).map { node("N$it", count = it) }
        val nodes = listOf(center) + neighbors
        val edges = neighbors.map { edge("A", it.id, weight = it.id.removePrefix("N").toInt()) }
        val graph = Graph(nodes, edges, "src")

        val view = RelationLayerSelect.select(graph, "A")

        assertEquals(RelationLayerSelect.MAX_NODES, view.nodes.size)
        assertTrue("截断人数应为 65 - 59 = 6", view.truncatedCount == 6)
        assertTrue("中心必留", view.nodes.any { it.id == "A" })

        // 保留的 59 个邻居是权重最高的一档：权重 7..65 保留，权重 1..6 被截。
        val keptNeighborIds = view.nodes.filter { it.id != "A" }.map { it.id }.toSet()
        assertTrue(keptNeighborIds.contains("N65"))
        assertTrue(keptNeighborIds.contains("N7"))
        assertFalse(keptNeighborIds.contains("N1"))
        assertFalse(keptNeighborIds.contains("N6"))
    }

    // ---------- 状态迁移：点击换中心 ----------

    @Test
    fun `点击换中心后旧一层收回并展开新直连一层`() {
        // A 连 B、A 连 C；B 连 D；C 与 D 不相连。
        val nodes = listOf(node("A", 10), node("B", 8), node("C", 6), node("D", 4))
        val edges = listOf(
            edge("A", "B", 5),
            edge("A", "C", 4),
            edge("B", "D", 3),
        )
        val graph = Graph(nodes, edges, "src")

        val first = RelationLayerSelect.select(graph, "A")
        assertEquals("A", first.centerId)
        assertTrue(first.nodes.map { it.id }.containsAll(listOf("A", "B", "C")))
        assertFalse(first.nodes.map { it.id }.contains("D"))

        // 单击 B → 新中心 B；旧一层里只与 A 相连的 C 收回，B 的直连 D 展开。
        val switched = RelationLayerSelect.switchCenter(graph, "B")
        assertEquals("B", switched.centerId)
        assertTrue(switched.nodes.map { it.id }.containsAll(listOf("B", "A", "D")))
        assertFalse("旧节点 C 应收回", switched.nodes.map { it.id }.contains("C"))
    }

    // ---------- 空态兜底 ----------

    @Test
    fun `空图谱返回空视图不崩`() {
        val empty = Graph(emptyList(), emptyList(), "src")
        val view = RelationLayerSelect.select(empty, null)
        assertTrue(view.nodes.isEmpty())
        assertTrue(view.links.isEmpty())
        assertEquals(0, view.truncatedCount)
    }

    private fun Node.toForceNode(): ForceNode = ForceNode(
        id = id,
        name = name,
        faction = faction,
        count = count,
        identity = identity,
        lifeSpan = lifeSpan,
        aliases = aliases,
        x = 0f,
        y = 0f,
        prevX = 0f,
        prevY = 0f,
    )

    private companion object {
        const val W: Float = 360f
        const val H: Float = 640f
    }
}
