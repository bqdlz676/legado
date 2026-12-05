package io.legado.app.core.a2.rrm2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rrm2 三件（RrmKernel2 / Model / Rrm2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：RRF 贡献 w/(k+rank)；同 id 跨榜累加、最优名次取最小；
 * 得分降序、同分按首次出现来源序号与名次稳定保序；空榜钳制、全空 / k 非正 / 负权重非法。
 */
class Rrm2Test {

    /** 正例：单榜直出，名次 1/2/3 保留，得分严格递减，PLAIN。 */
    @Test
    fun mergeSingleSourcePlain() {
        val result = RrmKernel2.merge(listOf(Rrm2Source2(listOf("a", "b", "c"), 1.0)))
        assertEquals(listOf("a", "b", "c"), result.hits.map { it.id })
        assertEquals(1, result.hits[0].bestRank)
        assertEquals(2, result.hits[1].bestRank)
        assertEquals(3, result.hits[2].bestRank)
        assertTrue(result.hits[0].score > result.hits[1].score)
        assertTrue(result.hits[1].score > result.hits[2].score)
        assertEquals(Rrm2Mark2.PLAIN, result.mark)
    }

    /** 正例：两榜同序，同 id 跨榜合并，来源数 2，标 ASSUMED。 */
    @Test
    fun mergeTwoSourcesAgreeAssumed() {
        val result = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("a", "b"), 1.0), Rrm2Source2(listOf("a", "b"), 1.0))
        )
        assertEquals(listOf("a", "b"), result.hits.map { it.id })
        assertEquals(2, result.hits[0].sources)
        assertEquals(2, result.hits[1].sources)
        assertEquals(2, result.mergedCount)
        assertEquals(Rrm2Mark2.ASSUMED, result.mark)
    }

    /** 公式：rank=1、weight=1、k=60，贡献 1/61 ≈ 0.0163934。 */
    @Test
    fun reciprocalContributionFormula() {
        assertEquals(1.0 / 61.0, RrmKernel2.reciprocal(1, 1.0, 60), 1e-9)
    }

    /** 正例：高权重路的榜首压过低权重路榜首，顺序 [a, b]。 */
    @Test
    fun mergeWeightedSourceBoost() {
        val result = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("b"), 1.0), Rrm2Source2(listOf("a"), 3.0))
        )
        assertEquals(listOf("a", "b"), result.hits.map { it.id })
        assertEquals(3.0 / 61.0, result.hits[0].score, 1e-9)
        assertEquals(1.0 / 61.0, result.hits[1].score, 1e-9)
    }

    /** 名次查询：在位返 1 起名次，缺席返 null。 */
    @Test
    fun rankOfPresentAndAbsent() {
        assertEquals(1, RrmKernel2.rankOf(listOf("a", "b"), "a"))
        assertEquals(2, RrmKernel2.rankOf(listOf("a", "b"), "b"))
        assertEquals(null, RrmKernel2.rankOf(listOf("a", "b"), "z"))
    }

    /** 跨榜最优名次：a 在一路第 2、一路第 1，最优名次记 1。 */
    @Test
    fun mergeBestRankAcrossSources() {
        val result = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("x", "a"), 1.0), Rrm2Source2(listOf("a", "y"), 1.0))
        )
        val a = result.hits.first { it.id == "a" }
        assertEquals(1, a.bestRank)
        assertEquals(2, a.sources)
    }

    /** 去重：同 id 跨榜只出现在一条命中里，来源数累加。 */
    @Test
    fun mergeDedupeKeepsHitOnce() {
        val result = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("a", "b"), 1.0), Rrm2Source2(listOf("a", "c"), 1.0))
        )
        assertEquals(3, result.hits.size)
        val a = result.hits.first { it.id == "a" }
        assertEquals(2, a.sources)
    }

    /** 边界：一路为空（缺侧），在位候选保留，空榜计数 1，标 CLAMPED。 */
    @Test
    fun mergeOneEmptySourceClamped() {
        val result = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("a", "b"), 1.0), Rrm2Source2(emptyList(), 1.0))
        )
        assertEquals(listOf("a", "b"), result.hits.map { it.id })
        assertEquals(1, result.missingSources)
        assertEquals(Rrm2Mark2.CLAMPED, result.mark)
    }

    /** 稳定保序：两路镜像并列同分，按首次出现来源序号、名次排 p 先于 q。 */
    @Test
    fun mergeTieBreaksStableOrder() {
        val result = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("p", "q"), 1.0), Rrm2Source2(listOf("q", "p"), 1.0))
        )
        assertEquals(listOf("p", "q"), result.hits.map { it.id })
        assertEquals(result.hits[0].score, result.hits[1].score, 1e-12)
    }

    /** 边界：自定义 k=10，榜首贡献 1/(10+1)=1/11。 */
    @Test
    fun mergeCustomKConstant() {
        val result = RrmKernel2.merge(listOf(Rrm2Source2(listOf("a"), 1.0)), k = 10)
        assertEquals(10, result.k)
        assertEquals(1.0 / 11.0, result.hits[0].score, 1e-9)
    }

    /** 正例：五人单榜名次序列 1..5，得分严格递减。 */
    @Test
    fun mergeLongListRanksMonotonic() {
        val ids = listOf("i1", "i2", "i3", "i4", "i5")
        val result = RrmKernel2.merge(listOf(Rrm2Source2(ids, 1.0)))
        assertEquals(ids, result.hits.map { it.id })
        assertEquals(listOf(1, 2, 3, 4, 5), result.hits.map { it.bestRank })
        for (i in 0 until result.hits.size - 1) {
            assertTrue(result.hits[i].score > result.hits[i + 1].score)
        }
    }

    /** 来源留痕：同 id 两路出现，sourceRanks 按来源序号记 (0,1)、(1,1)。 */
    @Test
    fun sourceRanksRecordsOrigin() {
        val result = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("a"), 1.0), Rrm2Source2(listOf("a"), 1.0))
        )
        assertEquals(listOf(0 to 1, 1 to 1), result.hits[0].sourceRanks)
    }

    /** 非法：两路全空，回执空命中，INVALID。 */
    @Test
    fun mergeAllEmptyInvalid() {
        val result = RrmKernel2.merge(
            listOf(Rrm2Source2(emptyList(), 1.0), Rrm2Source2(emptyList(), 1.0))
        )
        assertTrue(result.hits.isEmpty())
        assertEquals(Rrm2Mark2.INVALID, result.mark)
    }

    /** 非法：负权重判 INVALID；k 非正判 INVALID。 */
    @Test
    fun mergeNegativeWeightAndNonPositiveKInvalid() {
        val byWeight = RrmKernel2.merge(listOf(Rrm2Source2(listOf("a"), -1.0)))
        assertEquals(Rrm2Mark2.INVALID, byWeight.mark)
        assertTrue(byWeight.hits.isEmpty())

        val byK = RrmKernel2.merge(listOf(Rrm2Source2(listOf("a"), 1.0)), k = 0)
        assertEquals(Rrm2Mark2.INVALID, byK.mark)
        assertTrue(byK.hits.isEmpty())
    }

    /** 正常：累加器对账轮次 / 路数 / 命中 / 合并 / 空榜与三态分桶；同输入两次可复现；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = Rrm2Stats2Recorder()
        recorder.recordResult(RrmKernel2.merge(listOf(Rrm2Source2(listOf("a", "b"), 1.0))))
        recorder.recordResult(
            RrmKernel2.merge(
                listOf(Rrm2Source2(listOf("a", "b"), 1.0), Rrm2Source2(listOf("a", "b"), 1.0))
            )
        )
        recorder.recordResult(
            RrmKernel2.merge(
                listOf(Rrm2Source2(listOf("a", "b"), 1.0), Rrm2Source2(emptyList(), 1.0))
            )
        )
        recorder.recordResult(RrmKernel2.merge(listOf(Rrm2Source2(emptyList(), 1.0))))

        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(6, snap.sourceCount)
        assertEquals(6, snap.hitCount)
        assertEquals(2, snap.mergedCount)
        assertEquals(2, snap.missingSources)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, Rrm2Stats2.Empty.hitCount)
        assertEquals(0, Rrm2Stats2.Empty.invalidCount)

        val first = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("p", "q"), 1.0), Rrm2Source2(listOf("q", "p"), 1.0))
        )
        val second = RrmKernel2.merge(
            listOf(Rrm2Source2(listOf("p", "q"), 1.0), Rrm2Source2(listOf("q", "p"), 1.0))
        )
        assertEquals(first.hits.map { it.id }, second.hits.map { it.id })
        assertEquals(first.hits.map { it.score }, second.hits.map { it.score }, 1e-12)
    }
}
