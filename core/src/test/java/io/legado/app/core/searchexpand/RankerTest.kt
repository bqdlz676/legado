package io.legado.app.core.searchexpand

import io.legado.app.core.searchexpand.ranker.HitRanker
import io.legado.app.core.searchexpand.ranker.RankCandidate
import io.legado.app.core.searchexpand.ranker.RankOutcome
import io.legado.app.core.searchexpand.ranker.RankerStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HitRanker] 命中排序单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：得分高者在前、头部位次加分、同分按词长破并列、同分同长按下标保序、
 * 负下标钳 0、负词长钳 0、空白候选剔除留痕、全空白落空态、空输入落空态、位次从 1 起、
 * 确定性、画像累计、并列分流计数；每条用例标注改坏哪条规则会红。
 */
class RankerTest {

    /** 取 Ranked 分支；非该态直接红，避免空断言。 */
    private fun ranked(result: RankOutcome): RankOutcome.Ranked {
        assertTrue(result is RankOutcome.Ranked)
        return result as RankOutcome.Ranked
    }

    /** 取 Empty 分支；非该态直接红。 */
    private fun empty(result: RankOutcome): RankOutcome.Empty {
        assertTrue(result is RankOutcome.Empty)
        return result as RankOutcome.Empty
    }

    private fun cand(index: Int, surface: String, position: Int, length: Int) =
        RankCandidate(originalIndex = index, surface = surface, hitPosition = position, matchLength = length)

    // ---- 位置加权 ----

    /** 同词长下靠前命中得分更高、排在前面；改坏位置加权会红。 */
    @Test
    fun earlierHitOutranksLaterAtSameLength() {
        val result = ranked(
            HitRanker.rank(
                listOf(cand(0, "后位", 5, 2), cand(1, "前位", 0, 2)),
            ),
        )
        assertEquals("前位", result.items.first().surface)
        assertTrue(result.trace.positionBoosted >= 1)
    }

    /** 头部档候选拿到位次加分，加分计数可回源；改坏头部位次口径会红。 */
    @Test
    fun headPositionGetsBoostCounted() {
        val result = ranked(
            HitRanker.rank(listOf(cand(0, "甲", 0, 1), cand(1, "乙", 3, 1), cand(2, "丙", 6, 1))),
        )
        assertEquals(2, result.trace.positionBoosted)
    }

    // ---- 同分破并列 ----

    /** 同分按词长降序破并列，长词在前；改坏长度破并列会红。 */
    @Test
    fun sameScoreBrokenByLengthDesc() {
        val result = ranked(
            HitRanker.rank(
                listOf(cand(0, "短词", 1, 2), cand(1, "长词长长", 5, 4)),
            ),
        )
        // 两者得分同为 12：短词 6+6，长词 12+0；长度降序时长词在前。
        assertEquals("长词长长", result.items.first().surface)
        assertEquals(1, result.trace.tieBrokenByLength)
    }

    /** 同分同词长按原始下标升序稳定保序；改坏稳定兜底键会红。 */
    @Test
    fun sameScoreSameLengthKeptByOriginalIndex() {
        val result = ranked(
            HitRanker.rank(listOf(cand(0, "甲", 5, 2), cand(1, "乙", 5, 2))),
        )
        assertEquals(listOf("甲", "乙"), result.items.map { it.surface })
        assertEquals(1, result.trace.stableTieKept)
    }

    // ---- 无效值钳制 ----

    /** 负命中下标钳 0，仍享头部加分；改坏负值钳制会红。 */
    @Test
    fun negativePositionClampedToZero() {
        val result = ranked(HitRanker.rank(listOf(cand(0, "甲", -3, 1))))
        assertEquals(0, result.items.first().position)
        assertTrue(result.items.first().score > HitRanker.LENGTH_WEIGHT)
    }

    /** 负词长钳 0，不产生负分；改坏词长钳制会红。 */
    @Test
    fun negativeLengthClampedToZero() {
        val result = ranked(HitRanker.rank(listOf(cand(0, "甲", 5, -2))))
        assertEquals(0, result.items.first().matchLength)
        assertEquals(0, result.items.first().score)
    }

    // ---- 空白与空态 ----

    /** 空白文面候选剔入留痕、不占位；改坏空白剔除会红。 */
    @Test
    fun blankCandidatesDroppedWithTrace() {
        val result = ranked(
            HitRanker.rank(listOf(cand(0, "春秋", 0, 2), cand(1, "　 ", 1, 1))),
        )
        assertEquals(1, result.items.size)
        assertEquals(1, result.trace.blankCount)
    }

    /** 候选文面全空白落空态并回传空白计数；改坏全空白兜底会红。 */
    @Test
    fun allBlankCandidatesGoEmpty() {
        val result = empty(
            HitRanker.rank(listOf(cand(0, "", 0, 0), cand(1, "　 ", 0, 0))),
        )
        assertTrue(result.reason.isNotEmpty())
        assertEquals(2, result.blankCount)
    }

    /** 空输入落空态，空白计数为 0；改坏空输入口径会红。 */
    @Test
    fun emptyInputGoesEmptyWithNoBlanks() {
        val result = empty(HitRanker.rank(emptyList()))
        assertEquals(0, result.blankCount)
    }

    // ---- 位次、确定性与画像 ----

    /** 输出位次从 1 起连续编号；改坏位次编号会红。 */
    @Test
    fun ranksNumberedFromOne() {
        val result = ranked(
            HitRanker.rank(listOf(cand(0, "甲", 5, 1), cand(1, "乙", 5, 1), cand(2, "丙", 5, 1))),
        )
        assertEquals(listOf(1, 2, 3), result.items.map { it.rank })
    }

    /** 同输入两次调用结论逐字段一致；改坏确定性排序会红。 */
    @Test
    fun repeatedRankDeterministic() {
        val candidates = listOf(cand(0, "甲", 1, 2), cand(1, "乙", 5, 4), cand(2, "丙", 0, 1))
        val first = HitRanker.rank(candidates)
        val second = HitRanker.rank(candidates)
        val f = first as RankOutcome.Ranked
        val s = second as RankOutcome.Ranked
        assertEquals(f.items.map { it.surface }, s.items.map { it.surface })
        assertEquals(f.items.map { it.score }, s.items.map { it.score })
    }

    /** 画像累计：排序态 / 空态两轮分别入账；改坏 recorder 口径会红。 */
    @Test
    fun statsRecorderAccumulatesRounds() {
        val recorder = RankerStatsRecorder()
        recorder.record(HitRanker.rank(listOf(cand(0, "甲", 0, 2))))
        recorder.record(HitRanker.rank(listOf(cand(0, "　 ", 0, 0))))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.rankedCount)
        assertEquals(1, snap.boostedCount)
        assertEquals(1, snap.blankCount)
    }

    /** 混合链路：加分、破并列、空白剔除同轮入账；改坏混合口径会红。 */
    @Test
    fun mixedChainCountsAllBranches() {
        val result = ranked(
            HitRanker.rank(
                listOf(
                    cand(0, "甲", 0, 2),
                    cand(1, "乙", 5, 4),
                    cand(2, "　 ", 2, 1),
                ),
            ),
        )
        assertEquals(2, result.items.size)
        assertEquals(1, result.trace.blankCount)
        assertTrue(result.trace.positionBoosted >= 1)
    }
}
