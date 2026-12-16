package io.legado.app.core.text.layout.hyphen

/**
 * 断词统计：词数、各裁决 / 兜底口径次数、平均候选断点数、实际插入连字符数、整词下沉词数。
 *
 * 〔口径〕统计只汇总量级，不回写断词结果；不可变值对象，累加走 [Builder]。
 * 平均候选断点数按词数求均值，无词时为 0.0，不除零。
 */
data class HyphenStats(
    val wordCount: Int,
    val noBreakCount: Int,
    val tooShortCount: Int,
    val capGuardCount: Int,
    val nativeCount: Int,
    val doubleBreakCount: Int,
    val invalidCount: Int,
    val dupMarkCount: Int,
    val fitsCount: Int,
    val sinkCount: Int,
    val averageCandidateBreaks: Double,
    val insertedHyphenCount: Int,
    val sunkWordCount: Int,
) {

    /** 是否零统计（空输入兜底用）。 */
    val isEmpty: Boolean get() = wordCount == 0

    companion object {

        /** 零统计口径。 */
        val Empty: HyphenStats = HyphenStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0, 0, 0)

        /** 累加器：断词循环边排边记，[build] 出不可变快照。 */
        class Builder {
            private var words = 0
            private var candidateTotal = 0
            private var noBreaks = 0
            private var tooShort = 0
            private var capGuard = 0
            private var native = 0
            private var doubleBreak = 0
            private var invalid = 0
            private var dupMark = 0
            private var fits = 0
            private var sink = 0
            private var inserted = 0
            private var sunkWords = 0

            /** 喂入一个待断词及其候选断点数；负数候选按 0 计。 */
            fun addWord(candidateBreaks: Int) {
                words++
                candidateTotal += candidateBreaks.coerceAtLeast(0)
            }

            /** 记一次无断点机会（空串 / 单音节 / 纯非拉丁片段）。 */
            fun recordNoBreak() { noBreaks++ }

            /** 记一次规则裁决结果；[Rule.Verdict.ALLOW] 是放行口径，不计入拒绝次数。 */
            fun recordRuleVerdict(verdict: Rule.Verdict) {
                when (verdict) {
                    Rule.Verdict.TOO_SHORT -> tooShort++
                    Rule.Verdict.CAP_GUARD -> capGuard++
                    Rule.Verdict.NATIVE -> native++
                    Rule.Verdict.DOUBLE_BREAK -> doubleBreak++
                    Rule.Verdict.ALLOW -> Unit
                }
            }

            /** 记一次越界 / 非法输入（插入越界、兜底宽非法）。 */
            fun recordInvalid() { invalid++ }

            /** 记一次连字符邻接合并。 */
            fun recordDupMark() { dupMark++ }

            /** 记一次整词原词放下。 */
            fun recordFits() { fits++ }

            /** 记一次整词下沉；下沉词数同步累加。 */
            fun recordSink() {
                sink++
                sunkWords++
            }

            /** 记一次实际插入连字符。 */
            fun recordInsert() { inserted++ }

            /** 出不可变统计快照。 */
            fun build(): HyphenStats {
                val average = if (words == 0) 0.0 else candidateTotal.toDouble() / words
                return HyphenStats(
                    wordCount = words,
                    noBreakCount = noBreaks,
                    tooShortCount = tooShort,
                    capGuardCount = capGuard,
                    nativeCount = native,
                    doubleBreakCount = doubleBreak,
                    invalidCount = invalid,
                    dupMarkCount = dupMark,
                    fitsCount = fits,
                    sinkCount = sink,
                    averageCandidateBreaks = average,
                    insertedHyphenCount = inserted,
                    sunkWordCount = sunkWords,
                )
            }
        }
    }
}
