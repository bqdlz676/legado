package io.legado.app.core.a2.markov2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * markov2 三件（MarkovChain2 / Model / Markov2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：一阶转移计数；NONE 行内 c/total；LAPLACE (c+1)/(total+V)；
 * ADD_K (c+k)/(total+kV)；空链 INVALID；单 token ASSUMED；加 k 越界 CLAMPED；
 * 词表外查询 INVALID 回 0；零边链合法性不通过。
 */
class Markov2Test {

    /** 正例：A B A B A 两对转移各计 2，词表 [A,B]。 */
    @Test
    fun countsFirstOrderPairs() {
        val chain = MarkovChain2(listOf("A", "B", "A", "B", "A"))
        assertEquals(listOf("A", "B"), chain.states())
        assertEquals(2L, chain.transitionCount("A", "B"))
        assertEquals(2L, chain.transitionCount("B", "A"))
        assertEquals(0L, chain.transitionCount("A", "A"))
    }

    /** 正例：NONE 平滑下 A→B 概率 1.0，A→A 概率 0.0。 */
    @Test
    fun noneSmoothingRowProbability() {
        val chain = MarkovChain2(listOf("A", "B", "A", "B", "A"))
        assertEquals(1.0, chain.probability("A", "B"), 1e-12)
        assertEquals(0.0, chain.probability("A", "A"), 1e-12)
        assertEquals(1.0, chain.row("A").rowProbabilitySum, 1e-12)
    }

    /** 正例：LAPLACE 平滑 V=2、total=2，P(A→A)=1/4，P(A→B)=3/4。 */
    @Test
    fun laplaceSmoothingProbability() {
        val chain = MarkovChain2(listOf("A", "B", "A", "B", "A"), MarkovSmooth2.LAPLACE)
        assertEquals(0.25, chain.probability("A", "A"), 1e-12)
        assertEquals(0.75, chain.probability("A", "B"), 1e-12)
    }

    /** 正例：ADD_K k=0.5，分母 3.0，P(A→A)=1/6，P(A→B)=5/6。 */
    @Test
    fun addKSmoothingProbability() {
        val chain = MarkovChain2(listOf("A", "B", "A", "B", "A"), MarkovSmooth2.ADD_K, 0.5)
        assertEquals(1.0 / 6.0, chain.probability("A", "A"), 1e-12)
        assertEquals(5.0 / 6.0, chain.probability("A", "B"), 1e-12)
    }

    /** 正例：两行概率和均归 1。 */
    @Test
    fun rowProbabilitySumsToOne() {
        val chain = MarkovChain2(listOf("A", "B", "A", "B", "A"))
        assertEquals(1.0, chain.row("A").rowProbabilitySum, 1e-12)
        assertEquals(1.0, chain.row("B").rowProbabilitySum, 1e-12)
    }

    /** 正例：同概率按目标字典序兜底，predict 顺序 B 先于 C。 */
    @Test
    fun predictTieBreakByTarget() {
        val chain = MarkovChain2(listOf("A", "B", "A", "C"))
        val top = chain.predict("A", 2)
        assertEquals(listOf("B", "C"), top.map { it.to })
    }

    /** 正例：双链两边，合法性通过，理由表为空。 */
    @Test
    fun legalityValidChain() {
        val chain = MarkovChain2(listOf("A", "B", "A", "B", "A"))
        val leg = chain.legality()
        assertTrue(leg.valid)
        assertEquals(2, leg.stateCount)
        assertEquals(2, leg.edgeCount)
        assertTrue(leg.reasons.isEmpty())
    }

    /** 边界：单 token 无转移，标 ASSUMED；零边链合法性不通过。 */
    @Test
    fun singleTokenAssumed() {
        val chain = MarkovChain2(listOf("X"))
        assertEquals(MarkovMark2.ASSUMED, chain.mark())
        assertEquals(1, chain.states().size)
        val leg = chain.legality()
        assertTrue(!leg.valid)
        assertTrue(leg.reasons.any { it.contains("no transition edge") })
    }

    /** 边界：空序列标 INVALID，词表为空，合法性不通过并给出空链理由。 */
    @Test
    fun emptySequenceInvalid() {
        val chain = MarkovChain2(emptyList())
        assertEquals(MarkovMark2.INVALID, chain.mark())
        assertTrue(chain.states().isEmpty())
        val leg = chain.legality()
        assertTrue(!leg.valid)
        assertTrue(leg.reasons.any { it.contains("chain empty") })
    }

    /** 边界：目标态 B 无出度，记吸收态提示；A 行仍合法。 */
    @Test
    fun absorbingStateReasonRecorded() {
        val chain = MarkovChain2(listOf("A", "A", "B"))
        val leg = chain.legality()
        assertTrue(leg.valid)
        assertTrue(leg.reasons.any { it.contains("'B' has no outgoing") })
        assertEquals(1, leg.edgeCount)
    }

    /** 边界：加 k 为负夹到 0 并标 CLAMPED；k=0 时退化为 NONE 口径。 */
    @Test
    fun negativeAddKClamped() {
        val chain = MarkovChain2(listOf("A", "B", "A", "B", "A"), MarkovSmooth2.ADD_K, -1.0)
        assertEquals(MarkovMark2.CLAMPED, chain.mark())
        assertEquals(1.0, chain.probability("A", "B"), 1e-12)
        assertEquals(0.0, chain.probability("A", "A"), 1e-12)
    }

    /** 边界：出度为零的行标 ASSUMED，单点概率回 0.0。 */
    @Test
    fun zeroOutgoingRowAssumed() {
        val chain = MarkovChain2(listOf("A", "A", "B"))
        val rowB = chain.row("B")
        assertEquals(MarkovMark2.ASSUMED, rowB.mark)
        assertEquals(0.0, chain.probability("B", "A"), 1e-12)
    }

    /** 非法：词表外源状态查询回 INVALID 空行，概率 0.0。 */
    @Test
    fun unknownSourceInvalid() {
        val chain = MarkovChain2(listOf("A", "B", "A"))
        assertEquals(MarkovMark2.INVALID, chain.row("Z").mark)
        assertEquals(0.0, chain.probability("Z", "A"), 1e-12)
        assertTrue(chain.predict("Z", 3).isEmpty())
    }

    /** 非法：词表外目标状态计数与概率均回 0。 */
    @Test
    fun unknownTargetZero() {
        val chain = MarkovChain2(listOf("A", "B", "A"))
        assertEquals(0L, chain.transitionCount("A", "Z"))
        assertEquals(0.0, chain.probability("A", "Z"), 1e-12)
    }

    /** 统计：快照三态分桶对账；Empty 基线全零。 */
    @Test
    fun statsSnapshotBuckets() {
        val recorder = Markov2Stats2Recorder()
        recorder.recordBuild(MarkovMark2.PLAIN)
        recorder.recordRow(MarkovMark2.ASSUMED)
        recorder.recordQuery(MarkovMark2.INVALID)
        recorder.recordPredict(MarkovMark2.PLAIN)
        recorder.recordLegality(MarkovMark2.PLAIN)
        val snap = recorder.snapshot()
        assertEquals(5, snap.rounds)
        assertEquals(1, snap.buildCount)
        assertEquals(1, snap.rowCount)
        assertEquals(1, snap.queryCount)
        assertEquals(1, snap.predictCount)
        assertEquals(1, snap.legalityCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, Markov2Stats2.Empty.rounds)
        assertEquals(0, Markov2Stats2.Empty.invalidCount)
    }
}
