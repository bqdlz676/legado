package io.legado.app.core.a2.merge2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * merge2 三件（MergeKernel2 / Model / Merge2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：未改动取 base；单侧改动取改动侧；双方合意推定；两侧不一致
 * 落冲突区间；行表偏短补位收口；相邻重复行去重；同一输入两次逐行一致。
 */
class Merge2Test {

    /** 正例：三侧一致，逐行保留 base，自动合并干净 PLAIN。 */
    @Test
    fun mergeUnchangedKeepsBase() {
        val result = MergeKernel2.merge(listOf("a", "b"), listOf("a", "b"), listOf("a", "b"))
        assertEquals(listOf("a", "b"), result.lines)
        assertTrue(result.conflicts.isEmpty())
        assertEquals(0, result.paddedCount)
        assertEquals(Merge2Probe2.PLAIN, result.mark)
    }

    /** 正例：仅 ours 改动，取 ours 文本。 */
    @Test
    fun mergeOursOnlyKeepsOurs() {
        val result = MergeKernel2.merge(listOf("a", "b"), listOf("x", "b"), listOf("a", "b"))
        assertEquals(listOf("x", "b"), result.lines)
        assertEquals(Merge2Probe2.PLAIN, result.mark)
    }

    /** 正例：仅 theirs 改动，取 theirs 文本。 */
    @Test
    fun mergeTheirsOnlyKeepsTheirs() {
        val result = MergeKernel2.merge(listOf("a", "b"), listOf("a", "b"), listOf("a", "y"))
        assertEquals(listOf("a", "y"), result.lines)
        assertEquals(Merge2Probe2.PLAIN, result.mark)
    }

    /** 推定：两侧改成同一文本，双方合意取共同文本，标 ASSUMED。 */
    @Test
    fun mergeBothAgreeAssumed() {
        val result = MergeKernel2.merge(listOf("a"), listOf("z"), listOf("z"))
        assertEquals(listOf("z"), result.lines)
        assertTrue(result.conflicts.isEmpty())
        assertEquals(Merge2Probe2.ASSUMED, result.mark)
    }

    /** 非法：两侧同时改动且不一致，落冲突区间，留存两侧文本，标 INVALID。 */
    @Test
    fun mergeConflictAnnotatedInvalid() {
        val result = MergeKernel2.merge(listOf("a"), listOf("o"), listOf("t"))
        assertEquals(listOf("o", "t"), result.lines)
        assertEquals(1, result.conflicts.size)
        val c = result.conflicts[0]
        assertEquals(0, c.startLine)
        assertEquals(0, c.endLine)
        assertEquals("o", c.ours)
        assertEquals("t", c.theirs)
        assertEquals(Merge2Probe2.INVALID, result.mark)
    }

    /** 正例：相邻重复行去重，保留首次出现，剔除 3 行。 */
    @Test
    fun mergeDedupeConsecutiveExact() {
        val dedup = MergeKernel2.dedupeConsecutive(listOf("x", "x", "y", "y", "y"))
        assertEquals(listOf("x", "y"), dedup.lines)
        assertEquals(3, dedup.removed)
    }

    /** 边界：补位产生的相邻重复行在末尾去重，剔除 1 行；补位优先于合意标记。 */
    @Test
    fun mergeOverlapDuplicateRemoved() {
        val result = MergeKernel2.merge(listOf("a"), listOf("a", "a"), listOf("a", "a"))
        assertEquals(listOf("a"), result.lines)
        assertEquals(1, result.dedupRemoved)
        assertEquals(1, result.paddedCount)
        assertEquals(Merge2Probe2.CLAMPED, result.mark)
    }

    /** 边界：theirs 行表偏短，缺行按 ours 内容补位，标 CLAMPED。 */
    @Test
    fun mergeLengthPaddedClamped() {
        val result = MergeKernel2.merge(listOf("a"), listOf("a", "b"), listOf("a"))
        assertEquals(listOf("a", "b"), result.lines)
        assertEquals(1, result.paddedCount)
        assertEquals(Merge2Probe2.CLAMPED, result.mark)
    }

    /** 非法：单侧缺失下两侧补位内容仍不一致，落补位冲突区间，标 INVALID。 */
    @Test
    fun mergeMissingSideConflictInvalid() {
        val result = MergeKernel2.merge(listOf("a"), listOf("a", "o"), listOf("a", "t"))
        assertEquals(1, result.conflicts.size)
        assertEquals(1, result.paddedCount)
        assertEquals(Merge2Probe2.INVALID, result.mark)
    }

    /** 分类：三侧一致为 UNCHANGED。 */
    @Test
    fun classifyUnchanged() {
        assertEquals(Merge2Change2.UNCHANGED, MergeKernel2.classify("a", "a", "a"))
    }

    /** 分类：仅 ours 改动为 OURS_ONLY。 */
    @Test
    fun classifyOursOnly() {
        assertEquals(Merge2Change2.OURS_ONLY, MergeKernel2.classify("a", "x", "a"))
    }

    /** 分类：仅 theirs 改动为 THEIRS_ONLY。 */
    @Test
    fun classifyTheirsOnly() {
        assertEquals(Merge2Change2.THEIRS_ONLY, MergeKernel2.classify("a", "a", "y"))
    }

    /** 分类：两侧改成同一文本为 BOTH_AGREE。 */
    @Test
    fun classifyBothAgree() {
        assertEquals(Merge2Change2.BOTH_AGREE, MergeKernel2.classify("a", "z", "z"))
    }

    /** 分类：两侧改动不一致为 CONFLICT。 */
    @Test
    fun classifyConflict() {
        assertEquals(Merge2Change2.CONFLICT, MergeKernel2.classify("a", "o", "t"))
    }

    /** 正常：累加器对账行数 / 冲突 / 去重 / 补位与三态分桶；同输入两次可复现；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = Merge2Stats2Recorder()
        recorder.recordResult(MergeKernel2.merge(listOf("a", "b"), listOf("a", "b"), listOf("a", "b")))
        recorder.recordResult(MergeKernel2.merge(listOf("a"), listOf("z"), listOf("z")))
        recorder.recordResult(MergeKernel2.merge(listOf("a"), listOf("a", "b"), listOf("a")))
        recorder.recordResult(MergeKernel2.merge(listOf("a"), listOf("o"), listOf("t")))
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(4, snap.mergeCalls)
        assertEquals(7, snap.lineCount)
        assertEquals(1, snap.conflictCount)
        assertEquals(0, snap.dedupRemoved)
        assertEquals(1, snap.paddedCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, Merge2Stats2.Empty.lineCount)
        assertEquals(0, Merge2Stats2.Empty.invalidCount)

        val first = MergeKernel2.merge(listOf("a"), listOf("o"), listOf("t"))
        val second = MergeKernel2.merge(listOf("a"), listOf("o"), listOf("t"))
        assertEquals(first.lines, second.lines)
        assertEquals(first.conflicts, second.conflicts)
    }
}
