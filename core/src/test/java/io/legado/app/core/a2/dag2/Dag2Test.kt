package io.legado.app.core.a2.dag2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dag2 三件（DagTopo2 / Model / Dag2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：Kahn 入度归零队列按号升序稳定出队；无环 cycle 为空；
 * 有环回首尾相接环路径；平行重复边钳重标 CLAMPED；端点越界标 INVALID；空图标 ASSUMED。
 */
class Dag2Test {

    /** 正例：链式 0→1→2，拓扑序 [0,1,2]，无环。 */
    @Test
    fun topoChainOrder() {
        val r = DagTopo2.topoSort(3, listOf(DagEdge2(0, 1), DagEdge2(1, 2)))
        assertEquals(listOf(0, 1, 2), r.order)
        assertTrue(r.cycle.isEmpty())
        assertTrue(r.remaining.isEmpty())
        assertEquals(DagMark2.PLAIN, r.mark)
    }

    /** 正例：分叉 0→1、0→2、1→3、2→3，拓扑序 [0,1,2,3]。 */
    @Test
    fun topoBranchingStable() {
        val r = DagTopo2.topoSort(
            4,
            listOf(DagEdge2(0, 1), DagEdge2(0, 2), DagEdge2(1, 3), DagEdge2(2, 3)),
        )
        assertEquals(listOf(0, 1, 2, 3), r.order)
        assertTrue(r.cycle.isEmpty())
    }

    /** 边界：三节点无边，入度全零按号升序 [0,1,2]。 */
    @Test
    fun topoIndependentAscending() {
        val r = DagTopo2.topoSort(3, emptyList())
        assertEquals(listOf(0, 1, 2), r.order)
        assertEquals(DagMark2.PLAIN, r.mark)
    }

    /** 正例：反向链 2→1→0，拓扑序 [2,1,0]。 */
    @Test
    fun topoReverseChain() {
        val r = DagTopo2.topoSort(3, listOf(DagEdge2(2, 1), DagEdge2(1, 0)))
        assertEquals(listOf(2, 1, 0), r.order)
    }

    /** 稳定序：0→2、1→3，零入度候选 {0,1} 按号升序，序 [0,1,2,3]。 */
    @Test
    fun topoDiamondTieBrokenById() {
        val r = DagTopo2.topoSort(4, listOf(DagEdge2(0, 2), DagEdge2(1, 3)))
        assertEquals(listOf(0, 1, 2, 3), r.order)
    }

    /** 环检测：三角 0→1→2→0，序空，环路径 [0,1,2,0]。 */
    @Test
    fun cycleTrianglePath() {
        val r = DagTopo2.topoSort(
            3,
            listOf(DagEdge2(0, 1), DagEdge2(1, 2), DagEdge2(2, 0)),
        )
        assertTrue(r.order.isEmpty())
        assertEquals(listOf(0, 1, 2), r.remaining)
        assertEquals(listOf(0, 1, 2, 0), r.cycle)
    }

    /** 环检测：自环 0→0，残留 [0]，环路径 [0,0]。 */
    @Test
    fun cycleSelfLoopPath() {
        val r = DagTopo2.topoSort(1, listOf(DagEdge2(0, 0)))
        assertTrue(r.order.isEmpty())
        assertEquals(listOf(0), r.remaining)
        assertEquals(listOf(0, 0), r.cycle)
    }

    /** 环检测：DAG 段 0→1 与环段 2→3→2 并存，可排出 [0,1]，环 [2,3,2]。 */
    @Test
    fun cyclePartialMixed() {
        val r = DagTopo2.topoSort(
            4,
            listOf(DagEdge2(0, 1), DagEdge2(2, 3), DagEdge2(3, 2)),
        )
        assertEquals(listOf(0, 1), r.order)
        assertEquals(listOf(2, 3), r.remaining)
        assertEquals(listOf(2, 3, 2), r.cycle)
    }

    /** 边界：单节点无边，序 [0]，PLAIN。 */
    @Test
    fun singleNodePlain() {
        val r = DagTopo2.topoSort(1, emptyList())
        assertEquals(listOf(0), r.order)
        assertEquals(DagMark2.PLAIN, r.mark)
    }

    /** 钳制：0→1 重复两次，边钳重为一条，序 [0,1]，标 CLAMPED。 */
    @Test
    fun duplicateEdgeClamped() {
        val r = DagTopo2.topoSort(
            2,
            listOf(DagEdge2(0, 1), DagEdge2(0, 1)),
        )
        assertEquals(listOf(0, 1), r.order)
        assertEquals(DagMark2.CLAMPED, r.mark)
    }

    /** 钳制口径：重复边不计入两次入度，节点 1 入度仍为 1，序不被卡。 */
    @Test
    fun parallelEdgeSingleEffect() {
        val r = DagTopo2.topoSort(
            3,
            listOf(DagEdge2(0, 1), DagEdge2(0, 1), DagEdge2(1, 2)),
        )
        assertEquals(listOf(0, 1, 2), r.order)
        assertEquals(DagMark2.CLAMPED, r.mark)
    }

    /** 推定：节点总数 0，回执空基线，标 ASSUMED。 */
    @Test
    fun emptyGraphAssumed() {
        val r = DagTopo2.topoSort(0, emptyList())
        assertTrue(r.order.isEmpty())
        assertTrue(r.cycle.isEmpty())
        assertTrue(r.remaining.isEmpty())
        assertEquals(DagMark2.ASSUMED, r.mark)
    }

    /** 非法：源端点 5 越界（节点总数 3），回执空表，标 INVALID。 */
    @Test
    fun invalidSourceOutOfRange() {
        val r = DagTopo2.topoSort(3, listOf(DagEdge2(5, 0)))
        assertTrue(r.order.isEmpty())
        assertTrue(r.cycle.isEmpty())
        assertEquals(DagMark2.INVALID, r.mark)
    }

    /** 非法：目标端点 7 越界（节点总数 3），标 INVALID。 */
    @Test
    fun invalidTargetOutOfRange() {
        val r = DagTopo2.topoSort(3, listOf(DagEdge2(0, 7)))
        assertTrue(r.order.isEmpty())
        assertEquals(DagMark2.INVALID, r.mark)
    }

    /** 统计快照三态分桶对账：plain 链 1、含环 1、钳制 1、非法 1、推定 1；边累计 8。 */
    @Test
    fun snapshotBuckets() {
        val rec = Dag2Stats2Recorder()
        rec.recordTopo(DagMark2.PLAIN, 3, 2, cyclic = false)
        rec.recordTopo(DagMark2.PLAIN, 3, 3, cyclic = true)
        rec.recordTopo(DagMark2.CLAMPED, 2, 2, cyclic = false)
        rec.recordTopo(DagMark2.INVALID, 3, 1, cyclic = false)
        rec.recordTopo(DagMark2.ASSUMED, 0, 0, cyclic = false)
        val snap = rec.snapshot()
        assertEquals(5, snap.rounds)
        assertEquals(5, snap.topoOps)
        assertEquals(3, snap.nodePeak)
        assertEquals(8, snap.edgeCount)
        assertEquals(1, snap.cyclicGraphs)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(Dag2Stats2.Empty, Dag2Stats2.Empty)
    }
}
