package io.legado.app.core.text.layout.hyphen

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [HyphenStats] 统计单测：各口径次数与喂入记录一致；平均候选断点数按词数均值；
 * 插入连字符数、整词下沉词数单独累计；零统计全 0；ALLOW 不计拒绝口径。
 */
class HyphenStatsTest {

    /** ⑪统计与输入一致：两条词、候选 2 与 0、各裁决 / 兜底口径各记一次。 */
    @Test
    fun `stats match recorded inputs`() {
        val builder = HyphenStats.Companion.Builder()
        builder.addWord(candidateBreaks = 2)
        builder.addWord(candidateBreaks = 0)
        builder.recordNoBreak()
        builder.recordRuleVerdict(Rule.Verdict.TOO_SHORT)
        builder.recordRuleVerdict(Rule.Verdict.CAP_GUARD)
        builder.recordRuleVerdict(Rule.Verdict.NATIVE)
        builder.recordRuleVerdict(Rule.Verdict.DOUBLE_BREAK)
        builder.recordRuleVerdict(Rule.Verdict.ALLOW)
        builder.recordInvalid()
        builder.recordDupMark()
        builder.recordFits()
        builder.recordSink()
        builder.recordInsert()

        val stats = builder.build()
        assertEquals(2, stats.wordCount)
        assertEquals(1, stats.noBreakCount)
        assertEquals(1, stats.tooShortCount)
        assertEquals(1, stats.capGuardCount)
        assertEquals(1, stats.nativeCount)
        assertEquals(1, stats.doubleBreakCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.dupMarkCount)
        assertEquals(1, stats.fitsCount)
        assertEquals(1, stats.sinkCount)
        assertEquals(1.0, stats.averageCandidateBreaks, 1e-9)
        assertEquals(1, stats.insertedHyphenCount)
        assertEquals(1, stats.sunkWordCount)
    }

    /** 边界：无词时平均候选断点数为 0.0，不除零；Empty 快照全 0。 */
    @Test
    fun `empty stats average is zero without division`() {
        val stats = HyphenStats.Companion.Builder().build()
        assertEquals(HyphenStats.Empty, stats)
        assertEquals(0.0, stats.averageCandidateBreaks, 1e-9)
        assertEquals(0, stats.wordCount)
    }
}
