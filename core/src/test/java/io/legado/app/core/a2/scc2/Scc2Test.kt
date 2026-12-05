package io.legado.app.core.a2.scc2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * scc2 三件（SccTarjan2 / Model / Scc2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：Tarjan 迭代版求强连通分量；分量按弹栈次序稳定编号；
 * 分量内部按号升序；单点分量计数；平行重复边钳重标 CLAMPED；端点越界标 INVALID；
 * 空图标 ASSUMED。
 */
class Scc2Test {

    /** 正例：单节点无边，单点分量 [[0]]，编号 0。 */
    @Test
    fun singleNodeNoEdge() {
        val r = SccTarjan2.solve(1, emptyList())
        assertEquals(listOf(listOf(0)), r.components)
        assertEquals(0, r.componentOf[0])
        assertEquals(1, r.singletonCount)
        assertEquals(SccMark2.PLAIN, r.mark)
    }

    /** 正例：两节点不连通，两个单点分量 [[0],[1]]，单点计数 2。 */
    @Test
    fun twoDisconnected() {
        val r = SccTarjan2.solve(2, emptyList())
        assertEquals(listOf(listOf(0), listOf(1)), r.components)
        assertEquals(2, r.singletonCount)
        assertEquals(0, r.componentOf[0])
        assertEquals(1, r.componentOf[1])
    }

    /** 正例：三角 0→1→2→0 互为可达，单一分量 [0,1,2]，单点计数 0。 */
    @Test
    fun triangleScc() {
        val r = SccTarjan2.solve(
            3,
            listOf(SccEdge2(0, 1), SccEdge2(1, 2), SccEdge2(2, 0)),
        )
        assertEquals(listOf(listOf(0, 1, 2)), r.components)
        assertEquals(0, r.singletonCount)
    }

    /** 正例：成对互达 0→1、1→0，分量 [0,1]。 */
    @Test
    fun mutualPair() {
        val r = SccTarjan2.solve(2, listOf(SccEdge2(0, 1), SccEdge2(1, 0)))
        assertEquals(listOf(listOf(0, 1)), r.components)
        assertEquals(0, r.singletonCount)
    }

    /** 正例：分量 {0,1} 单向连到单点 2；Tarjan 先吐汇点分量 [2]，再吐 [0,1]，2 编号 0。 */
    @Test
    fun twoSccChain() {
        val r = SccTarjan2.solve(
            3,
            listOf(SccEdge2(0, 1), SccEdge2(1, 0), SccEdge2(1, 2)),
        )
        assertEquals(listOf(listOf(2), listOf(0, 1)), r.components)
        assertEquals(0, r.componentOf[2])
        assertEquals(1, r.singletonCount)
    }

    /** 边界：有向链 0→1→2 无回路，三个单点分量；Tarjan 自汇点向上吐，序 [[2],[1],[0]]。 */
    @Test
    fun dfaChainAllSingleton() {
        val r = SccTarjan2.solve(3, listOf(SccEdge2(0, 1), SccEdge2(1, 2)))
        assertEquals(listOf(listOf(2), listOf(1), listOf(0)), r.components)
        assertEquals(3, r.singletonCount)
    }

    /** 边界：自环 0→0 自成一分量 [0]，单点计数 1。 */
    @Test
    fun selfLoopComponent() {
        val r = SccTarjan2.solve(1, listOf(SccEdge2(0, 0)))
        assertEquals(listOf(listOf(0)), r.components)
        assertEquals(1, r.singletonCount)
    }

    /** 稳定口径：分量内部节点按号升序，互达对 {1,2} 回 [1,2]，不随边序颠倒。 */
    @Test
    fun componentInternalAscending() {
        val r = SccTarjan2.solve(3, listOf(SccEdge2(1, 2), SccEdge2(2, 1)))
        assertEquals(listOf(listOf(0), listOf(1, 2)), r.components)
    }

    /** 稳定编号：根扫描先遇 {0,1} 后遇 {2,3}，编号 0 / 1 与节点号无关。 */
    @Test
    fun stableNumberingAcrossRoots() {
        val r = SccTarjan2.solve(
            4,
            listOf(
                SccEdge2(2, 3), SccEdge2(3, 2),
                SccEdge2(0, 1), SccEdge2(1, 0),
            ),
        )
        assertEquals(listOf(listOf(0, 1), listOf(2, 3)), r.components)
        assertEquals(0, r.componentOf[0])
        assertEquals(1, r.componentOf[2])
    }

    /** 单点计数：互达对 {0,1} 加孤立 2、3，单点分量 2 个。 */
    @Test
    fun singletonCountMixed() {
        val r = SccTarjan2.solve(
            4,
            listOf(SccEdge2(0, 1), SccEdge2(1, 0)),
        )
        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3)), r.components)
        assertEquals(2, r.singletonCount)
    }

    /** 钳制：0→1 重复两次，边钳重，仍两个单点分量；自汇点向上吐，序 [[1],[0]]，标 CLAMPED。 */
    @Test
    fun duplicateEdgeClamped() {
        val r = SccTarjan2.solve(2, listOf(SccEdge2(0, 1), SccEdge2(0, 1)))
        assertEquals(listOf(listOf(1), listOf(0)), r.components)
        assertEquals(SccMark2.CLAMPED, r.mark)
    }

    /** 正例：两个互达块 {0,1}、{2,3} 互不连通，分量数 2，单点 0。 */
    @Test
    fun twoSccBlocks() {
        val r = SccTarjan2.solve(
            4,
            listOf(
                SccEdge2(0, 1), SccEdge2(1, 0),
                SccEdge2(2, 3), SccEdge2(3, 2),
            ),
        )
        assertEquals(2, r.components.size)
        assertEquals(0, r.singletonCount)
    }

    /** 统计快照三态分桶对账：plain 1、clamped 1、invalid 1、assumed 1；分量累计 4。 */
    @Test
    fun snapshotBuckets() {
        val rec = Scc2Stats2Recorder()
        rec.recordScc(SccMark2.PLAIN, 3, componentCount = 3, singletonCount = 1)
        rec.recordScc(SccMark2.CLAMPED, 2, componentCount = 1, singletonCount = 1)
        rec.recordScc(SccMark2.INVALID, 3, componentCount = 0, singletonCount = 0)
        rec.recordScc(SccMark2.ASSUMED, 0, componentCount = 0, singletonCount = 0)
        val snap = rec.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(4, snap.sccOps)
        assertEquals(3, snap.nodePeak)
        assertEquals(4, snap.componentCount)
        assertEquals(2, snap.singletonCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(Scc2Stats2.Empty, Scc2Stats2.Empty)
    }

    /** 非法：源端点 9 越界（节点总数 3），回执空划分，标 INVALID。 */
    @Test
    fun invalidOutOfRange() {
        val r = SccTarjan2.solve(3, listOf(SccEdge2(9, 0)))
        assertTrue(r.components.isEmpty())
        assertTrue(r.componentOf.isEmpty())
        assertEquals(0, r.singletonCount)
        assertEquals(SccMark2.INVALID, r.mark)
    }

    /** 推定：节点总数 0，回执空基线，标 ASSUMED。 */
    @Test
    fun emptyAssumed() {
        val r = SccTarjan2.solve(0, emptyList())
        assertTrue(r.components.isEmpty())
        assertEquals(SccMark2.ASSUMED, r.mark)
        assertEquals(Scc2Stats2.Empty, Scc2Stats2.Empty)
    }
}
