package io.legado.app.core.settingsdeepen

import io.legado.app.core.settingsdeepen.deps.DepsBuildOutcome
import io.legado.app.core.settingsdeepen.deps.DepsCascade
import io.legado.app.core.settingsdeepen.deps.DepsEdge
import io.legado.app.core.settingsdeepen.deps.DepsGraph
import io.legado.app.core.settingsdeepen.deps.DepsNode
import io.legado.app.core.settingsdeepen.deps.DepsTopology
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * settingsdeepen/deps 单测（纯 JVM，只用 org.junit）。
 * 覆盖：节点 / 边构造校验、建图通过与三类驳回、拓扑序父先于子与稳定序、成环回带路径、
 * 级联禁用闭包与启用态落地、未知根键驳回。
 */
class DepsTest {

    private fun node(key: String, children: List<String> = emptyList()) =
        DepsNode(key = key, category = "reader", directChildren = children)

    // ---- 构造校验 ----

    @Test
    fun `节点空白键构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            node("   ")
        }
    }

    @Test
    fun `边自环构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            DepsEdge("reader.a", "reader.a")
        }
    }

    // ---- 建图 ----

    @Test
    fun `正常节点与边建图通过`() {
        val outcome = DepsGraph.build(
            nodes = listOf(node("reader.a", listOf("reader.b")), node("reader.b")),
            edges = listOf(DepsEdge("reader.a", "reader.b")),
        )
        assertTrue(outcome is DepsBuildOutcome.Built)
        val built = outcome as DepsBuildOutcome.Built
        assertEquals(2, built.nodes.size)
        assertEquals(1, built.edges.size)
        assertTrue(built.contains("reader.a"))
        assertEquals(listOf("reader.b"), built.childrenOf("reader.a"))
        assertTrue(built.childrenOf("reader.missing").isEmpty())
    }

    @Test
    fun `边端点未知记原因驳回`() {
        val outcome = DepsGraph.build(
            nodes = listOf(node("reader.a")),
            edges = listOf(DepsEdge("reader.a", "reader.b")),
        )
        assertTrue(outcome is DepsBuildOutcome.Rejected)
        val rejected = outcome as DepsBuildOutcome.Rejected
        assertEquals(1, rejected.reasons.size)
        assertTrue(rejected.reasons.first().contains("子端点未知"))
    }

    @Test
    fun `节点重名记原因驳回`() {
        val outcome = DepsGraph.build(
            nodes = listOf(node("reader.a"), node("reader.a")),
            edges = emptyList(),
        )
        val rejected = outcome as DepsBuildOutcome.Rejected
        assertTrue(rejected.reasons.any { it.contains("节点重名") })
    }

    @Test
    fun `重复边记原因驳回`() {
        val outcome = DepsGraph.build(
            nodes = listOf(node("reader.a"), node("reader.b")),
            edges = listOf(
                DepsEdge("reader.a", "reader.b"),
                DepsEdge("reader.a", "reader.b"),
            ),
        )
        val rejected = outcome as DepsBuildOutcome.Rejected
        assertTrue(rejected.reasons.any { it.contains("边重复") })
    }

    // ---- 拓扑序 ----

    @Test
    fun `拓扑序父先于子且同层按键名稳定`() {
        val graph = DepsGraph.build(
            nodes = listOf(
                node("reader.a", listOf("reader.b", "reader.c")),
                node("reader.b"),
                node("reader.c"),
            ),
            edges = listOf(
                DepsEdge("reader.a", "reader.b"),
                DepsEdge("reader.a", "reader.c"),
            ),
        )
        val outcome = DepsTopology.order(graph)
        assertTrue(outcome is DepsTopology.Outcome.Ordered)
        val ordered = (outcome as DepsTopology.Outcome.Ordered).ordered
        assertEquals(listOf("reader.a", "reader.b", "reader.c"), ordered)
        assertTrue(ordered.indexOf("reader.a") < ordered.indexOf("reader.b"))
    }

    @Test
    fun `双向依赖成环驳回并回带路径`() {
        val graph = DepsGraph.build(
            nodes = listOf(node("reader.a"), node("reader.b")),
            edges = listOf(DepsEdge("reader.a", "reader.b"), DepsEdge("reader.b", "reader.a")),
        )
        val outcome = DepsTopology.order(graph)
        assertTrue(outcome is DepsTopology.Outcome.Cyclic)
        val cyclic = outcome as DepsTopology.Outcome.Cyclic
        assertTrue(cyclic.cycle.isNotEmpty())
        assertTrue(cyclic.reason.contains("成环"))
    }

    @Test
    fun `图未建成时拓扑序按驳回处理`() {
        val broken = DepsGraph.build(
            nodes = listOf(node("reader.a")),
            edges = listOf(DepsEdge("reader.a", "reader.b")),
        )
        val outcome = DepsTopology.order(broken)
        assertTrue(outcome is DepsTopology.Outcome.Cyclic)
        assertTrue((outcome as DepsTopology.Outcome.Cyclic).reason.contains("未建成"))
    }

    // ---- 级联禁用 ----

    @Test
    fun `未知根键级联驳回`() {
        val graph = DepsGraph.build(
            nodes = listOf(node("reader.a", listOf("reader.b")), node("reader.b")),
            edges = listOf(DepsEdge("reader.a", "reader.b")),
        )
        val outcome = DepsCascade.disableDownstream("reader.z", graph, emptyMap())
        assertTrue(outcome is DepsCascade.Outcome.MissingRoot)
        assertEquals("reader.z", (outcome as DepsCascade.Outcome.MissingRoot).key)
    }

    @Test
    fun `级联闭包含根与隔代下游并区分本已禁用`() {
        val graph = DepsGraph.build(
            nodes = listOf(
                node("reader.a", listOf("reader.b")),
                node("reader.b", listOf("reader.c")),
                node("reader.c"),
            ),
            edges = listOf(
                DepsEdge("reader.a", "reader.b"),
                DepsEdge("reader.b", "reader.c"),
            ),
        )
        val outcome = DepsCascade.disableDownstream(
            root = "reader.a",
            graph = graph,
            enabled = mapOf("reader.a" to true, "reader.b" to true, "reader.c" to false),
        )
        val cascaded = outcome as DepsCascade.Outcome.Cascaded
        assertEquals(listOf("reader.a", "reader.b"), cascaded.disabled)
        assertEquals(listOf("reader.c"), cascaded.alreadyOff)
    }

    @Test
    fun `级联落地只翻转闭包内键其余保留`() {
        val graph = DepsGraph.build(
            nodes = listOf(node("reader.a", listOf("reader.b")), node("reader.b"), node("reader.d")),
            edges = listOf(DepsEdge("reader.a", "reader.b")),
        )
        val outcome = DepsCascade.disableDownstream(
            root = "reader.a",
            graph = graph,
            enabled = mapOf("reader.a" to true, "reader.b" to true, "reader.d" to true),
        )
        val next = DepsCascade.applyToEnabled(outcome, mapOf("reader.a" to true, "reader.b" to true, "reader.d" to true))
        assertFalse(next.getValue("reader.a"))
        assertFalse(next.getValue("reader.b"))
        assertTrue(next.getValue("reader.d"))
        assertNull(next["reader.missing"])
    }
}
