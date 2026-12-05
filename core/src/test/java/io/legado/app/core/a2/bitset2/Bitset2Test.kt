package io.legado.app.core.a2.bitset2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bitset2 三件（SegBitSet2 / BitSeg2 / Bitset2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：64 位一词分段；交 AND / 并 OR / 差 DIFF；rank 前缀计数；
 * select 第 k 置位；密度 ≥ 阈值落 DENSE；负下标 INVALID；越界 rank 夹回标 CLAMPED；
 * 空集密度 ASSUMED 落 SPARSE。
 */
class Bitset2Test {

    /** 正例：置位后取值命中，未置位为 false，基数 1。 */
    @Test
    fun setAndGet() {
        val set = SegBitSet2(3)
        assertTrue(set.get(3))
        assertFalse(set.get(4))
        assertEquals(1, set.cardinality())
    }

    /** 正例：并集去重，{1,3} ∪ {3,5} = {1,3,5}。 */
    @Test
    fun union() {
        val a = SegBitSet2(1, 3)
        val b = SegBitSet2(3, 5)
        val out = a.or(b)
        assertEquals(listOf(1, 3, 5), out.indices())
        assertEquals(3, out.cardinality())
    }

    /** 正例：交集只留双端共有的 {3,5}。 */
    @Test
    fun intersection() {
        val a = SegBitSet2(1, 3, 5)
        val b = SegBitSet2(3, 5, 7)
        assertEquals(listOf(3, 5), a.and(b).indices())
    }

    /** 正例：差集 {1,3,5} − {3} = {1,5}。 */
    @Test
    fun difference() {
        val a = SegBitSet2(1, 3, 5)
        val b = SegBitSet2(3)
        assertEquals(listOf(1, 5), a.diff(b).indices())
    }

    /** 正例：前缀 rank：[0,3] 内 2 位，[0,5] 内 3 位，[0,0] 内 0 位。 */
    @Test
    fun rankPrefix() {
        val set = SegBitSet2(1, 3, 5)
        assertEquals(2, set.rank(3).rank)
        assertEquals(3, set.rank(5).rank)
        assertEquals(0, set.rank(0).rank)
    }

    /** 正例：select 按位次取第 0/1/2 个置位。 */
    @Test
    fun selectKth() {
        val set = SegBitSet2(1, 3, 5)
        assertEquals(1, set.select(0).index)
        assertEquals(3, set.select(1).index)
        assertEquals(5, set.select(2).index)
    }

    /** 正例：连续低位密度 1.0，阈值 0.5 落 DENSE，跨度 4。 */
    @Test
    fun densityDense() {
        val set = SegBitSet2(0, 1, 2, 3)
        val d = set.density(0.5)
        assertEquals(BitForm2.DENSE, d.form)
        assertEquals(4, d.cardinality)
        assertEquals(4, d.span)
        assertEquals(1.0, d.density, 1e-9)
        assertEquals(BitMark2.PLAIN, d.mark)
    }

    /** 正例：乱序置位枚举为升序序号列表。 */
    @Test
    fun indicesSorted() {
        assertEquals(listOf(2, 7, 9), SegBitSet2(9, 2, 7).indices())
    }

    /** 边界：rank 越出词表容量，夹回末位计数，标 CLAMPED。 */
    @Test
    fun rankBeyondCapacityClamped() {
        val set = SegBitSet2(1)
        val r = set.rank(200)
        assertEquals(BitMark2.CLAMPED, r.mark)
        assertEquals(1, r.rank)
    }

    /** 边界：select 位次 ≥ 基数，回 -1 标 INVALID。 */
    @Test
    fun selectBeyondCardinalityInvalid() {
        val s = SegBitSet2(1).select(1)
        assertEquals(BitMark2.INVALID, s.mark)
        assertEquals(-1, s.index)
    }

    /** 边界：空集基数 0、序号空；密度无跨度标 ASSUMED 落 SPARSE。 */
    @Test
    fun emptySetBaseline() {
        val set = SegBitSet2()
        assertEquals(0, set.cardinality())
        assertTrue(set.indices().isEmpty())
        val d = set.density(0.5)
        assertEquals(BitMark2.ASSUMED, d.mark)
        assertEquals(BitForm2.SPARSE, d.form)
        assertEquals(0, d.span)
    }

    /** 边界：密度恰等于阈值仍落 DENSE（≥ 口径）；低于阈值落 SPARSE。 */
    @Test
    fun densityThresholdBoundary() {
        val onEdge = SegBitSet2(0, 2, 4)
        assertEquals(BitForm2.DENSE, onEdge.density(0.6).form)
        val sparse = SegBitSet2(0, 9)
        assertEquals(BitForm2.SPARSE, sparse.density(0.5).form)
    }

    /** 边界：清不存在的位不扩词表，回执 PLAIN，基数不变。 */
    @Test
    fun clearAbsentBitPlain() {
        val set = SegBitSet2()
        assertEquals(BitMark2.PLAIN, set.clear(99))
        assertEquals(0, set.cardinality())
    }

    /** 非法：负下标置位标 INVALID，取值回 false。 */
    @Test
    fun negativeSetInvalid() {
        val set = SegBitSet2()
        assertEquals(BitMark2.INVALID, set.set(-1))
        assertFalse(set.get(-1))
    }

    /** 非法：负 rank / 负 select 标 INVALID；统计快照三态分桶对账。 */
    @Test
    fun negativeRankAndSelectInvalid() {
        val set = SegBitSet2(1, 3)
        val recorder = Bitset2Stats2Recorder()
        recorder.recordSet(BitMark2.PLAIN)
        recorder.recordSet(BitMark2.INVALID)
        recorder.recordOp(BitOp2("OR", set.cardinality(), BitMark2.PLAIN))
        recorder.recordRank(set.rank(3))
        recorder.recordRank(set.rank(-2))
        recorder.recordSelect(set.select(1))
        recorder.recordSelect(set.select(-1))
        recorder.recordDensity(set.density(1.5))
        recorder.recordDensity(SegBitSet2().density(0.5))
        val snap = recorder.snapshot()
        assertEquals(BitMark2.INVALID, set.rank(-2).mark)
        assertEquals(0, set.rank(-2).rank)
        assertEquals(BitMark2.INVALID, set.select(-1).mark)
        assertEquals(-1, set.select(-1).index)
        assertEquals(9, snap.rounds)
        assertEquals(2, snap.setCount)
        assertEquals(1, snap.opCount)
        assertEquals(2, snap.rankCount)
        assertEquals(2, snap.selectCount)
        assertEquals(2, snap.densityCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(3, snap.invalidCount)
    }
}
