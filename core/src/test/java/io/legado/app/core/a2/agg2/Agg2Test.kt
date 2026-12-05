package io.legado.app.core.a2.agg2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * agg2 三件（AggKernel2 / Model / Agg2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：加权求和 Σw·v；Borda 名次 r、票长 n 得 n-r 分；
 * 并列走竞赛名次（1224 口径）；topK 截断尾部；空票 / 长度不符 / 负权 / topK 非正非法。
 */
class Agg2Test {

    /** 正例：单票 [a,b,c]，Borda 得分 2/1/0，名次 1/2/3，PLAIN。 */
    @Test
    fun bordaSingleBallotPlain() {
        val result = AggKernel2.borda(listOf(listOf("a", "b", "c")))
        assertEquals(listOf("a", "b", "c"), result.items.map { it.id })
        assertEquals(2.0, result.items[0].score, 1e-12)
        assertEquals(1.0, result.items[1].score, 1e-12)
        assertEquals(0.0, result.items[2].score, 1e-12)
        assertEquals(1, result.items[0].rank)
        assertEquals(2, result.items[1].rank)
        assertEquals(3, result.items[2].rank)
        assertEquals(Agg2Mark2.PLAIN, result.mark)
    }

    /** 推定：两票镜像，a/b 各积 1 分并列，同组 2 人、并列 1 组，ASSUMED。 */
    @Test
    fun bordaMultiBallotTieAssumed() {
        val result = AggKernel2.borda(listOf(listOf("a", "b"), listOf("b", "a")))
        assertEquals(2, result.items.size)
        assertEquals(1, result.items[0].rank)
        assertEquals(1, result.items[1].rank)
        assertEquals(2, result.items[0].tieGroup)
        assertEquals(2, result.items[1].tieGroup)
        assertEquals(1, result.tieGroups)
        assertEquals(Agg2Mark2.ASSUMED, result.mark)
    }

    /** 正例：等权加权求和 1+2+3=6，权重和 3，PLAIN。 */
    @Test
    fun weightedSumPlain() {
        val result = AggKernel2.weightedSum(listOf(1.0, 2.0, 3.0), listOf(1.0, 1.0, 1.0))
        assertEquals(6.0, result.total, 1e-12)
        assertEquals(3.0, result.weightSum, 1e-12)
        assertEquals(Agg2Mark2.PLAIN, result.mark)
    }

    /** 正例：加权求和 2·3 + 3·1 = 9，权重和 4。 */
    @Test
    fun weightedSumWeighted() {
        val result = AggKernel2.weightedSum(listOf(2.0, 3.0), listOf(3.0, 1.0))
        assertEquals(9.0, result.total, 1e-12)
        assertEquals(4.0, result.weightSum, 1e-12)
    }

    /** 非法：值与权重长度不符，INVALID 回执，占位 0。 */
    @Test
    fun weightedSumLengthMismatchInvalid() {
        val result = AggKernel2.weightedSum(listOf(1.0, 2.0), listOf(1.0))
        assertEquals(Agg2Mark2.INVALID, result.mark)
        assertEquals(0.0, result.total, 1e-12)
        assertEquals(0.0, result.weightSum, 1e-12)
    }

    /** 非法：权重为负，INVALID 回执，占位 0。 */
    @Test
    fun weightedSumNegativeWeightInvalid() {
        val result = AggKernel2.weightedSum(listOf(1.0), listOf(-1.0))
        assertEquals(Agg2Mark2.INVALID, result.mark)
        assertEquals(0.0, result.total, 1e-12)
    }

    /** 钳制：四票取 topK=2，保留前 2 条，截除 2 条，CLAMPED。 */
    @Test
    fun bordaTruncateTopKClamped() {
        val result = AggKernel2.borda(listOf(listOf("a", "b", "c", "d")), topK = 2)
        assertEquals(2, result.items.size)
        assertEquals(listOf("a", "b"), result.items.map { it.id })
        assertEquals(2, result.truncated)
        assertEquals(Agg2Mark2.CLAMPED, result.mark)
    }

    /** 并列：竞赛名次 1/1/3，同组人数 2/2/1。 */
    @Test
    fun rankTiesCompetitionRanking() {
        val ranked = AggKernel2.rankTies(listOf("a" to 10.0, "b" to 10.0, "c" to 5.0))
        assertEquals(1, ranked[0].rank)
        assertEquals(1, ranked[1].rank)
        assertEquals(3, ranked[2].rank)
        assertEquals(2, ranked[0].tieGroup)
        assertEquals(2, ranked[1].tieGroup)
        assertEquals(1, ranked[2].tieGroup)
    }

    /** 可复现：同输入连算两次，条目 id 与得分逐字段一致。 */
    @Test
    fun bordaDeterministicOrder() {
        val ballots = listOf(listOf("x", "y", "z"), listOf("y", "z", "x"))
        val first = AggKernel2.borda(ballots)
        val second = AggKernel2.borda(ballots)
        assertEquals(first.items.map { it.id }, second.items.map { it.id })
        assertEquals(first.items.map { it.score }, second.items.map { it.score }, 1e-12)
    }

    /** Borda 公式：票长 4、名次 1 得 3 分。 */
    @Test
    fun bordaBallotSizeScoring() {
        assertEquals(3.0, AggKernel2.bordaScore(1, 4), 1e-12)
        assertEquals(0.0, AggKernel2.bordaScore(4, 4), 1e-12)
    }

    /** 非法：选票列表为空，INVALID。 */
    @Test
    fun bordaEmptyBallotsInvalid() {
        val result = AggKernel2.borda(emptyList())
        assertTrue(result.items.isEmpty())
        assertEquals(Agg2Mark2.INVALID, result.mark)
    }

    /** 非法：单张选票为空，INVALID。 */
    @Test
    fun bordaInnerEmptyInvalid() {
        val result = AggKernel2.borda(listOf(emptyList()))
        assertTrue(result.items.isEmpty())
        assertEquals(Agg2Mark2.INVALID, result.mark)
    }

    /** 截断辅助：保留前 K 条；K<1 返空列表。 */
    @Test
    fun truncateHelperKeepsHead() {
        val ranked = AggKernel2.rankTies(listOf("a" to 9.0, "b" to 7.0, "c" to 5.0))
        val kept = AggKernel2.truncate(ranked, 2)
        assertEquals(listOf("a", "b"), kept.map { it.id })
        assertTrue(AggKernel2.truncate(ranked, 0).isEmpty())
    }

    /** 计数：并列组与截断数在累加器上分账留痕。 */
    @Test
    fun recorderTieGroupAndTruncateCounts() {
        val recorder = Agg2Stats2Recorder()
        recorder.recordResult(AggKernel2.borda(listOf(listOf("a", "b"), listOf("b", "a"))))
        recorder.recordResult(AggKernel2.borda(listOf(listOf("a", "b", "c", "d")), topK = 2))
        val snap = recorder.snapshot()
        assertEquals(1, snap.tieGroupCount)
        assertEquals(2, snap.truncatedCount)
    }

    /** 正常：累加器对账选票 / 条目 / 截断 / 并列与三态分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = Agg2Stats2Recorder()
        recorder.recordResult(AggKernel2.borda(listOf(listOf("a", "b", "c"))))
        recorder.recordResult(AggKernel2.borda(listOf(listOf("a", "b"), listOf("b", "a"))))
        recorder.recordResult(AggKernel2.borda(listOf(listOf("a", "b", "c", "d")), topK = 2))
        recorder.recordResult(AggKernel2.borda(emptyList()))

        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(4, snap.ballotCount)
        assertEquals(7, snap.itemCount)
        assertEquals(2, snap.truncatedCount)
        assertEquals(1, snap.tieGroupCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, Agg2Stats2.Empty.itemCount)
        assertEquals(0, Agg2Stats2.Empty.invalidCount)
    }
}
