package io.legado.app.core.a2.sampler2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sampler2 三件（SamplerKernel2 / Model / SamplerStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：等距首尾落点固定、间距不均 ASSUMED；k>n 钳制 CLAMPED；
 * 分层层内偏移由注入种子决定、同种子复现；分片余数前置、闭开区间边界；非正参数 INVALID。
 */
class Sampler2Test {

    /** 正例：n=5、k=3 等距落点 [0,2,4]，间距均匀 PLAIN，种子留 0。 */
    @Test
    fun equispaceEvenPlain() {
        val report = SamplerKernel2.equispace(5, 3)
        assertEquals(listOf(0, 2, 4), report.slots.map { it.sourceIndex })
        assertEquals(SampleMark2.PLAIN, report.mark)
        assertEquals(0L, report.seed)
    }

    /** 边界：k=1 取中点 n/2，n=5 落点 2。 */
    @Test
    fun equispaceSingleMiddle() {
        val report = SamplerKernel2.equispace(5, 1)
        assertEquals(listOf(2), report.slots.map { it.sourceIndex })
        assertEquals(SampleMark2.PLAIN, report.mark)
    }

    /** 推定：n=4、k=3 间距不可整除，落点 [0,1,3]，标 ASSUMED。 */
    @Test
    fun equispaceUnevenAssumed() {
        val report = SamplerKernel2.equispace(4, 3)
        assertEquals(listOf(0, 1, 3), report.slots.map { it.sourceIndex })
        assertEquals(SampleMark2.ASSUMED, report.mark)
    }

    /** 钳制：k=5 超过 n=3，钳制为 3，落点全部源位置 [0,1,2]，CLAMPED。 */
    @Test
    fun equispaceClampedKGreaterThanN() {
        val report = SamplerKernel2.equispace(3, 5)
        assertEquals(listOf(0, 1, 2), report.slots.map { it.sourceIndex })
        assertEquals(SampleMark2.CLAMPED, report.mark)
    }

    /** 非法：n=0 空源，空回执 INVALID。 */
    @Test
    fun equispaceEmptyInvalid() {
        val report = SamplerKernel2.equispace(0, 2)
        assertTrue(report.slots.isEmpty())
        assertEquals(SampleMark2.INVALID, report.mark)
    }

    /** 非法：k=0 与 k=-2 均非正，空回执 INVALID。 */
    @Test
    fun equispaceNonPositiveKInvalid() {
        assertTrue(SamplerKernel2.equispace(5, 0).slots.isEmpty())
        assertEquals(SampleMark2.INVALID, SamplerKernel2.equispace(5, 0).mark)
        assertTrue(SamplerKernel2.equispace(5, -2).slots.isEmpty())
        assertEquals(SampleMark2.INVALID, SamplerKernel2.equispace(5, -2).mark)
    }

    /** 正例：同一种子两次分层采样逐位复现；落点互不重复且落在 [0,10)。 */
    @Test
    fun stratifiedReproducibleSameSeed() {
        val first = SamplerKernel2.stratified(10, 3, 7L)
        val second = SamplerKernel2.stratified(10, 3, 7L)
        assertEquals(first.slots.map { it.sourceIndex }, second.slots.map { it.sourceIndex })
        assertEquals(3, first.slots.size)
        assertEquals(3, first.slots.distinct().size)
        assertTrue(first.slots.all { it.sourceIndex in 0 until 10 })
        assertEquals(SampleMark2.PLAIN, first.mark)
    }

    /** 钳制：k=5 超过 n=3，分层钳制为 3 层，每层一名，落点 [0,1,2]，CLAMPED。 */
    @Test
    fun stratifiedClampedKGreaterThanN() {
        val report = SamplerKernel2.stratified(3, 5, 11L)
        assertEquals(listOf(0, 1, 2), report.slots.map { it.sourceIndex })
        assertEquals(SampleMark2.CLAMPED, report.mark)
    }

    /** 非法：n=0、k=0、n=-2 三种非正组合均空回执 INVALID，种子原样带回。 */
    @Test
    fun stratifiedInvalidNonPositive() {
        assertEquals(SampleMark2.INVALID, SamplerKernel2.stratified(0, 3, 7L).mark)
        assertEquals(SampleMark2.INVALID, SamplerKernel2.stratified(4, 0, 7L).mark)
        assertEquals(SampleMark2.INVALID, SamplerKernel2.stratified(-2, 1, 7L).mark)
        assertEquals(7L, SamplerKernel2.stratified(-2, 1, 7L).seed)
    }

    /** 边界：n=10、k=4 层大小 [3,3,2,2]，每层代表点落在各自层区间内。 */
    @Test
    fun stratifiedPartitionCoversRange() {
        val report = SamplerKernel2.stratified(10, 4, 20261205L)
        val bounds = listOf(0 until 3, 3 until 6, 6 until 8, 8 until 10)
        report.slots.forEach { slot ->
            assertTrue(slot.sourceIndex in bounds[slot.ordinal])
        }
        assertEquals(4, report.slots.size)
        assertEquals(4, report.slots.distinct().size)
    }

    /** 正例：不同种子各自复现；位次 ordinal 与层号一致，按层升序。 */
    @Test
    fun stratifiedSeedDeterministicAndOrdered() {
        val a = SamplerKernel2.stratified(20, 5, 1L)
        val a2 = SamplerKernel2.stratified(20, 5, 1L)
        val b = SamplerKernel2.stratified(20, 5, 2L)
        assertEquals(a.slots.map { it.sourceIndex }, a2.slots.map { it.sourceIndex })
        assertEquals(a.slots.map { it.ordinal }, listOf(0, 1, 2, 3, 4))
        assertTrue(b.slots.all { it.sourceIndex in 0 until 20 })
    }

    /** 正例：n=10、m=3 分片大小 [4,3,3]，余数前置，首片承载余数。 */
    @Test
    fun shardPlanRemainderFrontLoaded() {
        val plan = SamplerKernel2.shardPlan(10, 3)
        assertEquals(listOf(4, 3, 3), plan.shards.map { it.size })
        assertEquals(listOf(0, 4, 7), plan.shards.map { it.start })
        assertEquals(listOf(4, 7, 10), plan.shards.map { it.endExclusive })
        assertEquals(listOf(true, false, false), plan.shards.map { it.carriesRemainder })
        assertEquals(10, plan.total)
    }

    /** 正例：n=9、m=3 整除，三等分 [0,3)、[3,6)、[6,9)，无余数片。 */
    @Test
    fun shardPlanEvenSplit() {
        val plan = SamplerKernel2.shardPlan(9, 3)
        assertEquals(listOf(0, 3, 6), plan.shards.map { it.start })
        assertEquals(listOf(3, 6, 9), plan.shards.map { it.endExclusive })
        assertTrue(plan.shards.all { !it.carriesRemainder })
        assertEquals(SampleMark2.PLAIN, plan.mark)
    }

    /** 边界：n=1、m=3 尾部两片为空片；n=0、m=0、m=-1 均 INVALID。 */
    @Test
    fun shardPlanZeroSizeShardsAndInvalid() {
        val plan = SamplerKernel2.shardPlan(1, 3)
        assertEquals(listOf(1, 0, 0), plan.shards.map { it.size })
        assertEquals(listOf(0, 1, 1), plan.shards.map { it.start })
        assertEquals(listOf(1, 1, 1), plan.shards.map { it.endExclusive })
        assertEquals(SampleMark2.INVALID, SamplerKernel2.shardPlan(0, 2).mark)
        assertEquals(SampleMark2.INVALID, SamplerKernel2.shardPlan(5, 0).mark)
        assertEquals(SampleMark2.INVALID, SamplerKernel2.shardPlan(5, -1).mark)
    }

    /** 统计快照三态分桶对账：equi 4、stratified 2、plan 2，落点 12、分片 6。 */
    @Test
    fun snapshotBuckets() {
        val recorder = SamplerStats2Recorder()
        recorder.recordEqui(SamplerKernel2.equispace(5, 3))
        recorder.recordEqui(SamplerKernel2.equispace(4, 3))
        recorder.recordEqui(SamplerKernel2.equispace(3, 5))
        recorder.recordEqui(SamplerKernel2.equispace(0, 2))
        recorder.recordStratified(SamplerKernel2.stratified(10, 3, 7L))
        recorder.recordStratified(SamplerKernel2.stratified(0, 3, 7L))
        recorder.recordShard(SamplerKernel2.shardPlan(10, 3))
        recorder.recordShard(SamplerKernel2.shardPlan(9, 3))
        val snap = recorder.snapshot()
        assertEquals(8, snap.rounds)
        assertEquals(4, snap.equiCount)
        assertEquals(2, snap.stratifiedCount)
        assertEquals(2, snap.shardPlanCount)
        assertEquals(12, snap.slotCount)
        assertEquals(6, snap.shardCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(2, snap.invalidCount)
    }
}
