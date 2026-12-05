package io.legado.app.core.a2.chlen2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * chlen2 三件（ChLenKernel2 / Model / ChLen2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：贪心装章在段末落切点；超重章 CLAMPED；短章 / 残章合并 ASSUMED；
 * 空段表、非正目标、负约束、负段重 INVALID；同一输入两次方案逐字段一致。
 */
class ChLen2Test {

    /** 正例：四段各 3 字、目标 6，均衡成两章，各 6 字、两段。 */
    @Test
    fun splitBalancedTwoChapters() {
        val plan = ChLenKernel2.split(listOf(3, 3, 3, 3), targetWeight = 6, minWeight = 3)
        assertEquals(2, plan.chapters.size)
        assertEquals(ChLen2Chapter2(0, 1, 6, 2), plan.chapters[0])
        assertEquals(ChLen2Chapter2(2, 3, 6, 2), plan.chapters[1])
        assertEquals(ChLen2Probe2.PLAIN, plan.mark)
    }

    /** 正例：相邻章节首尾段衔接，切点只落在段间，不落在段内。 */
    @Test
    fun splitRespectsParagraphBoundary() {
        val plan = ChLenKernel2.split(listOf(3, 3, 3, 3, 3), targetWeight = 7, minWeight = 3)
        plan.chapters.zipWithNext { a, b -> assertEquals(a.endIndex + 1, b.startIndex) }
        assertTrue(plan.chapters.all { it.endIndex >= it.startIndex })
    }

    /** 钳制：单段 10 字即超目标 6，独立成章超重，标 CLAMPED。 */
    @Test
    fun splitOversizedParagraphClamped() {
        val plan = ChLenKernel2.split(listOf(10), targetWeight = 6, minWeight = 3)
        assertEquals(1, plan.chapters.size)
        assertEquals(10, plan.chapters[0].weight)
        assertEquals(1, plan.oversizedCount)
        assertEquals(ChLen2Probe2.CLAMPED, plan.mark)
    }

    /** 边界：末章 2 字低于最短约束 4，残章并入前一章，合并 1 次，标 ASSUMED。 */
    @Test
    fun splitTrailingRemainderMerged() {
        val plan = ChLenKernel2.split(listOf(4, 4, 2), targetWeight = 8, minWeight = 4)
        assertEquals(1, plan.chapters.size)
        assertEquals(ChLen2Chapter2(0, 2, 10, 3), plan.chapters[0])
        assertEquals(1, plan.mergedRemainderCount)
        assertEquals(ChLen2Probe2.ASSUMED, plan.mark)
    }

    /** 边界：首章与末章均偏短，先向前并入、残章再并前章，合并 2 次。 */
    @Test
    fun splitShortChapterMergedForward() {
        val plan = ChLenKernel2.split(listOf(2, 5, 2), targetWeight = 6, minWeight = 4)
        assertEquals(1, plan.chapters.size)
        assertEquals(9, plan.chapters[0].weight)
        assertEquals(3, plan.chapters[0].paragraphCount)
        assertEquals(2, plan.mergedRemainderCount)
        assertEquals(ChLen2Probe2.ASSUMED, plan.mark)
    }

    /** 正例：单段 5 字未超目标 10，独立成章 PLAIN。 */
    @Test
    fun splitSingleParagraphPlain() {
        val plan = ChLenKernel2.split(listOf(5), targetWeight = 10, minWeight = 3)
        assertEquals(ChLen2Chapter2(0, 0, 5, 1), plan.chapters[0])
        assertEquals(ChLen2Probe2.PLAIN, plan.mark)
    }

    /** 边界：两段各 6 字、目标 6，逐段成章，不跨段合并。 */
    @Test
    fun splitTargetExactlyFits() {
        val plan = ChLenKernel2.split(listOf(6, 6), targetWeight = 6, minWeight = 3)
        assertEquals(2, plan.chapters.size)
        assertEquals(6, plan.chapters[0].weight)
        assertEquals(6, plan.chapters[1].weight)
    }

    /** 边界：最短约束为 0 时不触发合并，保留贪心三章。 */
    @Test
    fun splitMinWeightZeroKeepsGreedy() {
        val plan = ChLenKernel2.split(listOf(2, 5, 2), targetWeight = 6, minWeight = 0)
        assertEquals(3, plan.chapters.size)
        assertEquals(0, plan.mergedRemainderCount)
        assertEquals(ChLen2Probe2.PLAIN, plan.mark)
    }

    /** 非法：空段落表返空方案，标 INVALID。 */
    @Test
    fun splitEmptyInvalid() {
        val plan = ChLenKernel2.split(emptyList(), targetWeight = 6, minWeight = 3)
        assertTrue(plan.chapters.isEmpty())
        assertEquals(ChLen2Probe2.INVALID, plan.mark)
    }

    /** 非法：段落权重为负，整份方案判 INVALID。 */
    @Test
    fun splitNegativeWeightInvalid() {
        val plan = ChLenKernel2.split(listOf(3, -1, 3), targetWeight = 6, minWeight = 3)
        assertTrue(plan.chapters.isEmpty())
        assertEquals(ChLen2Probe2.INVALID, plan.mark)
    }

    /** 非法：目标章长非正判 INVALID，回写目标收口为 0。 */
    @Test
    fun splitNonPositiveTargetInvalid() {
        val plan = ChLenKernel2.split(listOf(3, 3), targetWeight = 0, minWeight = 3)
        assertEquals(0, plan.targetWeight)
        assertEquals(ChLen2Probe2.INVALID, plan.mark)
    }

    /** 非法：最短章约束为负判 INVALID，回写约束收口为 0。 */
    @Test
    fun splitNegativeMinWeightInvalid() {
        val plan = ChLenKernel2.split(listOf(3, 3), targetWeight = 6, minWeight = -1)
        assertEquals(0, plan.minWeight)
        assertEquals(ChLen2Probe2.INVALID, plan.mark)
    }

    /** 正例：章权重与段落数对账，两段合成一章、单段成章。 */
    @Test
    fun chapterWeightAndCount() {
        val plan = ChLenKernel2.split(listOf(2, 2, 2), targetWeight = 5, minWeight = 2)
        assertEquals(2, plan.chapters.size)
        assertEquals(ChLen2Chapter2(0, 1, 4, 2), plan.chapters[0])
        assertEquals(ChLen2Chapter2(2, 2, 2, 1), plan.chapters[1])
    }

    /** 正例：同一输入连算两次，成章区间 / 权重 / 段落数逐字段一致（可复现）。 */
    @Test
    fun splitDeterministicReproducible() {
        val first = ChLenKernel2.split(listOf(2, 5, 2, 4, 3), targetWeight = 7, minWeight = 3)
        val second = ChLenKernel2.split(listOf(2, 5, 2, 4, 3), targetWeight = 7, minWeight = 3)
        assertEquals(first.chapters, second.chapters)
        assertEquals(first.mark, second.mark)
    }

    /** 正常：累加器对账段落 / 章节 / 超重 / 残章合并与三态分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = ChLen2Stats2Recorder()
        recorder.recordPlan(ChLenKernel2.split(listOf(3, 3, 3, 3), 6, 3))
        recorder.recordPlan(ChLenKernel2.split(listOf(10), 6, 3))
        recorder.recordPlan(ChLenKernel2.split(listOf(4, 4, 2), 8, 4))
        recorder.recordPlan(ChLenKernel2.split(emptyList(), 6, 3))
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(4, snap.splitCalls)
        assertEquals(8, snap.paragraphCount)
        assertEquals(4, snap.chapterCount)
        assertEquals(1, snap.oversizedCount)
        assertEquals(1, snap.mergedRemainderCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, ChLen2Stats2.Empty.chapterCount)
        assertEquals(0, ChLen2Stats2.Empty.invalidCount)
    }
}
