package io.legado.app.core.host.bambooform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竹族形态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 覆盖：正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值/退化兜底。
 */
class BambooformHostTest {

    private fun host() = BambooformHost()

    private fun inspect(h: BambooformHost, nodes: List<BranchNode>, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(nodes = nodes, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal fork reports fork count and crown box`() {
        val h = host()
        val nodes = listOf(
            BranchNode(0.0, 0.0, 10.0, -1),
            BranchNode(1.0, 0.0, 6.0, 0),
            BranchNode(0.0, 1.0, 6.0, 0),
        )
        inspect(h, nodes)
        assertTrue(h.state.resolved)
        assertEquals(3, h.state.nodeCount)
        assertEquals(1, h.state.forkCount)
        assertEquals(0.0, h.state.minX, 1e-9)
        assertEquals(1.0, h.state.maxX, 1e-9)
        assertEquals(0.0, h.state.minY, 1e-9)
        assertEquals(1.0, h.state.maxY, 1e-9)
        assertEquals(1.0, h.state.crownWidth, 1e-9)
        assertEquals(1.0, h.state.crownHeight, 1e-9)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `three segment chain measures ninety degree bend`() {
        val h = host()
        val nodes = listOf(
            BranchNode(0.0, 0.0, 10.0, -1),
            BranchNode(1.0, 0.0, 8.0, 0),
            BranchNode(1.0, 1.0, 6.0, 1),
        )
        inspect(h, nodes)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.forkCount)
        assertEquals(90.0, h.state.bendDegrees, 1e-4)
    }

    @Test
    fun `chain without fork has zero forks`() {
        val h = host()
        val nodes = listOf(
            BranchNode(0.0, 0.0, 10.0, -1),
            BranchNode(1.0, 1.0, 8.0, 0),
            BranchNode(2.0, 2.0, 6.0, 1),
        )
        inspect(h, nodes)
        assertEquals(0, h.state.forkCount)
        assertEquals(0.0, h.state.bendDegrees, 1e-4)
    }

    @Test
    fun `single node degrades with zero box`() {
        val h = host()
        inspect(h, listOf(BranchNode(3.0, 4.0, 5.0, -1)))
        assertFalse(h.state.resolved)
        assertEquals(FormReason.SINGLE_NODE, h.state.reason)
        assertEquals(FormMark.SINGLE_NODE, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(1, h.state.nodeCount)
        assertEquals(0, h.state.forkCount)
        assertEquals(0.0, h.state.crownWidth, 1e-9)
        assertEquals(3.0, h.state.minX, 1e-9)
    }

    @Test
    fun `empty skeleton reports empty`() {
        val h = host()
        inspect(h, emptyList())
        assertFalse(h.state.resolved)
        assertEquals(FormReason.EMPTY, h.state.reason)
        assertEquals("bambooform-skeleton-empty", h.state.messageKey)
        assertEquals(FormMark.EMPTY, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.state.validNodeCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        inspect(h, listOf(BranchNode(0.0, 0.0, -1.0, -1)))
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("bambooform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `nan coordinate fails`() {
        val h = host()
        inspect(h, listOf(BranchNode(Double.NaN, 0.0, 5.0, -1)))
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `parent index out of range fails`() {
        val h = host()
        inspect(h, listOf(BranchNode(0.0, 0.0, 5.0, 7)))
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `cycle in parent chain fails`() {
        val h = host()
        val nodes = listOf(
            BranchNode(0.0, 0.0, 5.0, 1),
            BranchNode(1.0, 1.0, 5.0, 0),
        )
        inspect(h, nodes)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `self parent fails`() {
        val h = host()
        inspect(h, listOf(BranchNode(0.0, 0.0, 5.0, 0)))
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `large coordinates do not overflow`() {
        val h = host()
        val nodes = listOf(
            BranchNode(0.0, 0.0, 100.0, -1),
            BranchNode(100000.0, 80000.0, 60.0, 0),
        )
        inspect(h, nodes)
        assertTrue(h.state.resolved)
        assertEquals(100000.0, h.state.crownWidth, 1e-6)
        assertEquals(80000.0, h.state.crownHeight, 1e-6)
    }

    @Test
    fun `repeat inspect is idempotent`() {
        val h = host()
        val nodes = listOf(
            BranchNode(0.0, 0.0, 10.0, -1),
            BranchNode(1.0, 0.0, 6.0, 0),
        )
        inspect(h, nodes)
        val first = h.state
        inspect(h, nodes)
        assertEquals(first.forkCount, h.state.forkCount)
        assertEquals(first.bendDegrees, h.state.bendDegrees, 1e-9)
        assertEquals(first.crownWidth, h.state.crownWidth, 1e-9)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, listOf(BranchNode(0.0, 0.0, 10.0, -1)))
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.singleCount)
    }

    @Test
    fun `degenerate zero length segment skipped in bend`() {
        val h = host()
        val nodes = listOf(
            BranchNode(0.0, 0.0, 10.0, -1),
            BranchNode(0.0, 0.0, 8.0, 0),
            BranchNode(0.0, 1.0, 6.0, 1),
        )
        inspect(h, nodes)
        assertEquals(0.0, h.state.bendDegrees, 1e-4)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, listOf(BranchNode(0.0, 0.0, 10.0, -1)))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["singleCount"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `snapshot keys tally ready single empty invalid fork and nodes`() {
        val h = host()
        inspect(
            h, listOf(
                BranchNode(0.0, 0.0, 10.0, -1),
                BranchNode(1.0, 0.0, 6.0, 0),
                BranchNode(0.0, 1.0, 6.0, 0),
            )
        )
        inspect(h, listOf(BranchNode(3.0, 4.0, 5.0, -1)))
        inspect(h, emptyList())
        inspect(h, listOf(BranchNode(0.0, 0.0, -1.0, -1)))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["singleCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["forkSeenTotal"])
        assertEquals(3, snap["nodeSeenTotal"])
        // 末节点直径 -1.0 落 invalid，reasonCode=CODE_INVALID_INPUT=1（BambooformHost:88-93/:253）。
        assertEquals(1, h.reasonCode)
    }
}
