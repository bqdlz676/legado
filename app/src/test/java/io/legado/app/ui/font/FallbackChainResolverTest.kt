package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回退链指针图裁决状态机单测。
 *
 * 覆盖：单跳收束、多跳成链、空后备即终点、起点不存在、自引用、两节点环、三节点环回传最小环、
 * 带前缀环只回传环内键、深度恰好等于上限通过、深度超上限拒绝、节点键重复拒绝、链节点数超上限拒绝、
 * 终点唯一、幂等、确定序（与输入表次序无关）、菱形分歧不误判为环、20 跳长链抽样、悬空指针拒绝、事件封装。
 * 纯 JVM 驱动 [FallbackChainResolver]，不依赖 Robolectric 与 Android 框架。
 */
class FallbackChainResolverTest {

    private fun node(key: String, fallback: String?) = FallbackChainNode(key, fallback)

    private fun resolve(start: String, vararg nodes: FallbackChainNode) =
        FallbackChainResolver.resolve(start, nodes.toList())

    // 生成一条 n0 → n1 → … → n{hops} → null 的线性链；hops 为跳数。
    private fun chainNodes(hops: Int): List<FallbackChainNode> {
        val nodes = mutableListOf<FallbackChainNode>()
        for (i in 0..hops) {
            val fallback = if (i == hops) null else "n${i + 1}"
            nodes += node("n$i", fallback)
        }
        return nodes
    }

    private fun resolved(state: FallbackChainState) = state as FallbackChainState.Resolved

    private fun rejected(state: FallbackChainState) = state as FallbackChainState.Rejected

    // ---------- 主路径 ----------

    @Test
    fun `single node with null fallback resolves at depth zero`() {
        val state = resolve("A", node("A", null))

        assertTrue(state is FallbackChainState.Resolved)
        val resolved = resolved(state)
        assertEquals(listOf("A"), resolved.resolutionOrder)
        assertEquals(0, resolved.depth)
    }

    @Test
    fun `multi hop chain resolves in pointer order`() {
        val state = resolve(
            "A",
            node("A", "B"),
            node("B", "C"),
            node("C", null),
        )

        assertTrue(state is FallbackChainState.Resolved)
        val resolved = resolved(state)
        assertEquals(listOf("A", "B", "C"), resolved.resolutionOrder)
        assertEquals(2, resolved.depth)
    }

    @Test
    fun `null fallback is the terminal`() {
        val state = resolve("A", node("A", "B"), node("B", null))

        val resolved = resolved(state)
        assertEquals("B", resolved.resolutionOrder.last())
        assertFalse(resolved.resolutionOrder.last() == resolved.resolutionOrder.first())
    }

    @Test
    fun `resolved chain has a single terminal`() {
        val nodes = listOf(node("A", "B"), node("B", "C"), node("C", null))
        val state = resolve("A", *nodes.toTypedArray())

        val resolved = resolved(state)
        val terminals = nodes.filter { it.fallbackKey == null }
        assertEquals(1, terminals.size)
        assertEquals("C", terminals.first().key)
        assertEquals(resolved.resolutionOrder.last(), terminals.first().key)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `start missing is rejected`() {
        val state = resolve("X", node("A", null))

        assertTrue(state is FallbackChainState.Rejected.StartMissing)
        val rejected = rejected(state)
        assertEquals("X", (rejected as FallbackChainState.Rejected.StartMissing).startKey)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `self reference is rejected`() {
        val state = resolve("A", node("A", "A"))

        assertTrue(state is FallbackChainState.Rejected.SelfReference)
        assertEquals("A", (rejected(state) as FallbackChainState.Rejected.SelfReference).key)
    }

    @Test
    fun `two node cycle rejected with minimal cycle`() {
        val state = resolve(
            "A",
            node("A", "B"),
            node("B", "A"),
        )

        assertTrue(state is FallbackChainState.Rejected.CycleFound)
        val cycle = rejected(state) as FallbackChainState.Rejected.CycleFound
        assertEquals(listOf("A", "B"), cycle.cycleKeys)
        assertTrue(cycle.reason.isNotBlank())
    }

    @Test
    fun `three node cycle returns minimal cycle keys`() {
        val state = resolve(
            "A",
            node("A", "B"),
            node("B", "C"),
            node("C", "A"),
        )

        val cycle = rejected(state) as FallbackChainState.Rejected.CycleFound
        assertEquals(listOf("A", "B", "C"), cycle.cycleKeys)
    }

    @Test
    fun `cycle with prefix returns only cycle keys`() {
        val state = resolve(
            "A",
            node("A", "B"),
            node("B", "C"),
            node("C", "B"),
        )

        val cycle = rejected(state) as FallbackChainState.Rejected.CycleFound
        assertEquals(listOf("B", "C"), cycle.cycleKeys)
        assertFalse(cycle.cycleKeys.contains("A"))
    }

    @Test
    fun `depth exactly at limit resolves`() {
        val nodes = chainNodes(FallbackChainLimits.MAX_DEPTH)

        val state = FallbackChainResolver.resolve("n0", nodes)

        assertTrue(state is FallbackChainState.Resolved)
        val resolved = resolved(state)
        assertEquals(FallbackChainLimits.MAX_DEPTH, resolved.depth)
        assertEquals(FallbackChainLimits.MAX_DEPTH + 1, resolved.resolutionOrder.size)
    }

    @Test
    fun `depth over limit is rejected`() {
        val nodes = chainNodes(FallbackChainLimits.MAX_DEPTH + 1)

        val state = FallbackChainResolver.resolve("n0", nodes)

        assertTrue(state is FallbackChainState.Rejected.DepthExceeded)
        val depth = rejected(state) as FallbackChainState.Rejected.DepthExceeded
        assertEquals(FallbackChainLimits.MAX_DEPTH + 1, depth.depth)
        assertTrue(depth.reason.isNotBlank())
    }

    @Test
    fun `duplicate node key is rejected`() {
        val state = resolve(
            "A",
            node("A", null),
            node("A", "B"),
        )

        assertTrue(state is FallbackChainState.Rejected.DuplicateKey)
        assertEquals("A", (rejected(state) as FallbackChainState.Rejected.DuplicateKey).key)
    }

    @Test
    fun `node count over limit is rejected`() {
        val nodes = (0..FallbackChainLimits.MAX_NODE_COUNT).map { node("n$it", null) }

        val state = FallbackChainResolver.resolve("n0", nodes)

        assertTrue(state is FallbackChainState.Rejected.NodeCountExceeded)
        val count = rejected(state) as FallbackChainState.Rejected.NodeCountExceeded
        assertEquals(FallbackChainLimits.MAX_NODE_COUNT + 1, count.nodeCount)
    }

    @Test
    fun `dangling target is rejected`() {
        val state = resolve("A", node("A", "X"))

        assertTrue(state is FallbackChainState.Rejected.DanglingTarget)
        assertEquals("X", (rejected(state) as FallbackChainState.Rejected.DanglingTarget).targetKey)
    }

    // ---------- 确定性 / 幂等 / 分歧 ----------

    @Test
    fun `resolve is idempotent`() {
        val nodes = listOf(node("A", "B"), node("B", "C"), node("C", null))

        val first = FallbackChainResolver.resolve("A", nodes)
        val second = FallbackChainResolver.resolve("A", nodes)

        assertEquals(first, second)
    }

    @Test
    fun `result order is independent of input table order`() {
        val forward = listOf(node("A", "B"), node("B", "C"), node("C", null))
        val reversed = forward.reversed()

        val first = FallbackChainResolver.resolve("A", forward)
        val second = FallbackChainResolver.resolve("A", reversed)

        assertEquals(first, second)
        assertEquals(listOf("A", "B", "C"), resolved(first).resolutionOrder)
    }

    @Test
    fun `diamond convergence is not misjudged as cycle`() {
        val state = resolve(
            "A",
            node("A", "B"),
            node("B", "D"),
            node("C", "D"),
            node("D", null),
        )

        assertTrue(state is FallbackChainState.Resolved)
        assertEquals(listOf("A", "B", "D"), resolved(state).resolutionOrder)
    }

    @Test
    fun `long chain twenty hops sampled`() {
        val nodes = chainNodes(20)

        val state = FallbackChainResolver.resolve("n0", nodes)

        assertTrue(state is FallbackChainState.Resolved)
        val resolved = resolved(state)
        assertEquals(20, resolved.depth)
        assertEquals(21, resolved.resolutionOrder.size)
        assertEquals("n0", resolved.resolutionOrder.first())
        assertEquals("n20", resolved.resolutionOrder.last())
    }

    // ---------- 事件封装 ----------

    @Test
    fun `events carry resolution and rejection`() {
        val nodes = listOf(node("A", null))
        val resolvedState = FallbackChainResolver.resolve("A", nodes)
        val rejectionState = FallbackChainResolver.resolve("X", nodes)

        val requested = FallbackChainEvent.ResolveRequested("A", nodes)
        val onResolved = FallbackChainEvent.ChainResolved(resolvedState as FallbackChainState.Resolved)
        val onRejected = FallbackChainEvent.ChainRejected(rejectionState as FallbackChainState.Rejected)

        assertEquals("A", requested.startKey)
        assertEquals(resolvedState, onResolved.state)
        assertEquals(rejectionState, onRejected.rejection)
    }
}
