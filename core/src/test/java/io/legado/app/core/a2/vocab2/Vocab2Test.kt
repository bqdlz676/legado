package io.legado.app.core.a2.vocab2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * vocab2 三件（VocabPruner2 裁剪 / VocabScore2 打分 / Vocab2Stats2 画像）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：阈值按 freq 下界截断；覆盖率按惩罚得分降序累计到目标占比；
 * 长词按长度硬切；空词 / 负频次标 INVALID；空输入标 ASSUMED；参数越界钳制标 CLAMPED。
 * 固定期望值由手工频次与长度回算。
 */
class Vocab2Test {

    // —— 正例 ——

    /** 正例：阈值 2 保留高频二词，低频词按 THRESHOLD 剔除，覆盖率 8/9。 */
    @Test
    fun thresholdKeepsFrequentTerms() {
        val entries = listOf(
            VocabEntry2("书", 5),
            VocabEntry2("读", 3),
            VocabEntry2("籍", 1),
        )
        val r = VocabPruner2.pruneByThreshold(entries, 2)
        assertEquals(listOf("书", "读"), r.kept.map { it.term })
        assertEquals(listOf(5, 3), r.kept.map { it.freq })
        assertEquals(CutReason2.THRESHOLD, r.dropped[0].reason)
        assertEquals(3, r.beforeCount)
        assertEquals(2, r.afterCount)
        assertEquals(9, r.beforeTokens)
        assertEquals(8, r.afterTokens)
        assertEquals(8.0 / 9.0, r.coverageKept, 1e-9)
        assertEquals(VocabMark2.PLAIN, r.mark)
    }

    /** 正例：频次恰等于阈值的条目保留（下界含等号）。 */
    @Test
    fun thresholdBoundaryKeepsEqual() {
        val entries = listOf(VocabEntry2("文", 2), VocabEntry2("章", 2))
        val r = VocabPruner2.pruneByThreshold(entries, 2)
        assertEquals(2, r.afterCount)
        assertEquals(4, r.afterTokens)
    }

    /** 正例：覆盖率 0.75 截断，累计 16/20 达标，长词长词与低频表字先剔除。 */
    @Test
    fun coveragePrefixByScore() {
        val entries = listOf(
            VocabEntry2("词", 10),
            VocabEntry2("语", 6),
            VocabEntry2("表", 3),
            VocabEntry2("长词长词", 1),
        )
        val r = VocabPruner2.pruneByCoverage(entries, 0.75, 1.0)
        assertEquals(listOf("词", "语"), r.kept.map { it.term })
        assertEquals(16, r.afterTokens)
        assertEquals(16.0 / 20.0, r.coverageKept, 1e-9)
        assertTrue(r.dropped.all { it.reason == CutReason2.COVERAGE })
    }

    /** 正例：目标覆盖率 1.0 时全部条目保留。 */
    @Test
    fun coverageFullTargetKeepsAll() {
        val entries = listOf(
            VocabEntry2("词", 10),
            VocabEntry2("语", 6),
            VocabEntry2("表", 3),
            VocabEntry2("长词长词", 1),
        )
        val r = VocabPruner2.pruneByCoverage(entries, 1.0, 1.0)
        assertEquals(4, r.afterCount)
        assertEquals(20, r.afterTokens)
    }

    /** 正例：长词惩罚得分手工回算：9/3²=1.0，4/2¹=2.0。 */
    @Test
    fun longWordPenaltyRanking() {
        assertEquals(1.0, VocabScore2.penalizedScore(9, 3, 2.0), 1e-9)
        assertEquals(2.0, VocabScore2.penalizedScore(4, 2, 1.0), 1e-9)
    }

    /** 正例：长词硬裁剪，长度 2 以内保留，三字词按 LENGTH 剔除。 */
    @Test
    fun maxLengthDropsLongWords() {
        val entries = listOf(
            VocabEntry2("书", 5),
            VocabEntry2("读书", 4),
            VocabEntry2("文言文", 3),
        )
        val r = VocabPruner2.pruneByMaxLength(entries, 2)
        assertEquals(listOf("书", "读书"), r.kept.map { it.term })
        assertEquals(CutReason2.LENGTH, r.dropped[0].reason)
    }

    /** 正例：打分辅助件已知值与非法口径归零。 */
    @Test
    fun scoreHelperKnownValues() {
        assertEquals(4.0, VocabScore2.penalizedScore(8, 2, 1.0), 1e-9)
        assertEquals(1.0, VocabScore2.penalizedScore(4, 2, 2.0), 1e-9)
        assertEquals(0.0, VocabScore2.penalizedScore(-1, 2, 1.0), 1e-9)
        assertEquals(0.0, VocabScore2.penalizedScore(4, 0, 1.0), 1e-9)
        assertEquals(0.0, VocabScore2.penalizedScore(4, 2, -1.0), 1e-9)
    }

    /** 正例：同频条目按词形升序，频次降序在前。 */
    @Test
    fun keptOrderFreqDescTermAsc() {
        val entries = listOf(
            VocabEntry2("乙", 3),
            VocabEntry2("甲", 3),
            VocabEntry2("丙", 5),
        )
        val r = VocabPruner2.pruneByThreshold(entries, 1)
        assertEquals(listOf("丙", "甲", "乙"), r.kept.map { it.term })
    }

    // —— 边界 ——

    /** 边界：空输入标 ASSUMED，快照为 Empty 基线，覆盖率记 0.0。 */
    @Test
    fun emptyInputAssumed() {
        val r = VocabPruner2.pruneByThreshold(emptyList(), 2)
        assertEquals(VocabMark2.ASSUMED, r.mark)
        assertTrue(r.kept.isEmpty())
        assertTrue(r.dropped.isEmpty())
        assertEquals(0, r.beforeCount)
        assertEquals(0.0, r.coverageKept, 1e-9)
        assertEquals(Vocab2Stats2.Empty, Vocab2Stats2Recorder().snapshot())
    }

    /** 边界：负阈值钳到 0；同词重复条目合并频次，全部合法条目保留，标 CLAMPED。 */
    @Test
    fun negativeThresholdClamped() {
        val entries = listOf(
            VocabEntry2("a", 1),
            VocabEntry2("a", 2),
            VocabEntry2("b", 0),
        )
        val r = VocabPruner2.pruneByThreshold(entries, -3)
        assertEquals(VocabMark2.CLAMPED, r.mark)
        assertEquals(2, r.afterCount)
        assertEquals(3, r.afterTokens)
        assertEquals(3, r.kept.first { it.term == "a" }.freq)
    }

    /** 边界：覆盖率目标 1.5 钳到 1.0，全部保留，标 CLAMPED。 */
    @Test
    fun coverageOutOfRangeClamped() {
        val entries = listOf(VocabEntry2("词", 10), VocabEntry2("语", 6))
        val r = VocabPruner2.pruneByCoverage(entries, 1.5, 1.0)
        assertEquals(VocabMark2.CLAMPED, r.mark)
        assertEquals(2, r.afterCount)
    }

    /** 边界：maxLength 为 0 时无合法长度条目保留，剔除原因 LENGTH。 */
    @Test
    fun maxLengthZeroKeepsNothing() {
        val entries = listOf(VocabEntry2("书", 5))
        val r = VocabPruner2.pruneByMaxLength(entries, 0)
        assertEquals(0, r.afterCount)
        assertEquals(CutReason2.LENGTH, r.dropped[0].reason)
    }

    /** 边界：惩罚指数 0 时得分等于频次，长词不因长度被摊薄，按频次优先保留。 */
    @Test
    fun exponentZeroNoPenalty() {
        val entries = listOf(
            VocabEntry2("长词长词长词", 5),
            VocabEntry2("短", 4),
        )
        val r = VocabPruner2.pruneByCoverage(entries, 0.5, 0.0)
        assertEquals("长词长词长词", r.kept[0].term)
        assertEquals(5.0, VocabScore2.penalizedScore(5, 6, 0.0), 1e-9)
    }

    // —— 非法 ——

    /** 非法：空词条目剔除标 INVALID，其余合法条目保留。 */
    @Test
    fun blankTermInvalid() {
        val entries = listOf(VocabEntry2("", 5), VocabEntry2("词", 2))
        val r = VocabPruner2.pruneByThreshold(entries, 1)
        assertEquals(VocabMark2.INVALID, r.mark)
        assertEquals(listOf("词"), r.kept.map { it.term })
        assertEquals(CutReason2.INVALID, r.dropped[0].reason)
    }

    /** 非法：负频次条目剔除标 INVALID，辅助件合法性判定同步落空。 */
    @Test
    fun negativeFreqInvalid() {
        val entries = listOf(VocabEntry2("词", -2))
        val r = VocabPruner2.pruneByThreshold(entries, 0)
        assertEquals(VocabMark2.INVALID, r.mark)
        assertEquals(0, r.afterCount)
        assertTrue(!VocabScore2.isValid("词", -2))
    }
}
