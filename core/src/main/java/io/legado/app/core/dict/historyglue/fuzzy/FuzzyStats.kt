package io.legado.app.core.dict.historyglue.fuzzy

/**
 * 近词召回统计画像：跨轮累计的只读快照；与单次召回回执解耦，不污染 [FuzzyOutcome]。
 *
 * 〔口径〕`hitCount` 为命中表条数，`outOfThresholdCount` + `hitCount` 约等于去重后候选数；
 * `clampedCount` 记录门槛被钳制的轮次，供上层识别放宽推定。
 */
data class FuzzyStats(
    val rounds: Int,
    val queryCount: Int,
    val termCount: Int,
    val hitCount: Int,
    val outOfThresholdCount: Int,
    val clampedCount: Int,
    val blankCandidateCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: FuzzyStats = FuzzyStats(0, 0, 0, 0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            queryCount: Int,
            termCount: Int,
            hitCount: Int,
            outOfThresholdCount: Int,
            clampedCount: Int,
            blankCandidateCount: Int,
        ): FuzzyStats = FuzzyStats(
            rounds,
            queryCount,
            termCount,
            hitCount,
            outOfThresholdCount,
            clampedCount,
            blankCandidateCount,
        )
    }
}

/**
 * 召回画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class FuzzyStatsRecorder {

    private var rounds: Int = 0
    private var queryCount: Int = 0
    private var termCount: Int = 0
    private var hitCount: Int = 0
    private var outOfThresholdCount: Int = 0
    private var clampedCount: Int = 0
    private var blankCandidateCount: Int = 0

    /** 记录一轮召回结论；空表态也计入轮次，不丢轮次。 */
    fun record(outcome: FuzzyOutcome, termCount: Int) {
        rounds += 1
        queryCount += 1
        this.termCount += termCount
        if (outcome is FuzzyOutcome.Hits) {
            hitCount += outcome.hits.size
            outOfThresholdCount += outcome.trace.outOfThreshold
            blankCandidateCount += outcome.trace.blankCandidates
            if (outcome.clamped) clampedCount += 1
        } else if (outcome is FuzzyOutcome.NoMatch) {
            blankCandidateCount += outcome.trace.blankCandidates
            if (outcome.clamped) clampedCount += 1
        }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): FuzzyStats = FuzzyStats.snapshot(
        rounds = rounds,
        queryCount = queryCount,
        termCount = termCount,
        hitCount = hitCount,
        outOfThresholdCount = outOfThresholdCount,
        clampedCount = clampedCount,
        blankCandidateCount = blankCandidateCount,
    )
}
