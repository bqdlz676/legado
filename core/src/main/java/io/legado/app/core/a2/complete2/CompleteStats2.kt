package io.legado.app.core.a2.complete2

/**
 * 补全排序统计画像（统计画像件）。
 *
 * 单次回执是即时结论，画像是跨轮累计回显；累计放 [Recorder]，快照拷出后外部拿不到
 * 可变状态，避免上层读到半更新计数。纯数据、不可变。
 */
data class CompleteStats2(
    val rounds: Int,
    val candidateCount: Int,
    val matchedCount: Int,
    val droppedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val avgScore: Double,
) {

    companion object {

        /** 空基线：各桶归零、均分 0，避免下游对 null 快照拆字段。 */
        val Empty: CompleteStats2 = CompleteStats2(0, 0, 0, 0, 0, 0, 0, 0.0)

        /**
         * 由累加器装快照；无命中时均分交归零口径，堵住除零。
         *
         * @param scoreSum 命中分数累计和；均分 = 分数和 / 命中条数。
         */
        fun snapshot(
            rounds: Int,
            candidateCount: Int,
            matchedCount: Int,
            droppedCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            scoreSum: Double,
        ): CompleteStats2 {
            val avgScore = if (matchedCount > 0) scoreSum / matchedCount else 0.0
            return CompleteStats2(
                rounds = rounds,
                candidateCount = candidateCount,
                matchedCount = matchedCount,
                droppedCount = droppedCount,
                assumedCount = assumedCount,
                clampedCount = clampedCount,
                invalidCount = invalidCount,
                avgScore = avgScore,
            )
        }
    }
}

/**
 * 补全排序累计记录器：逐轮吃排序回执，就地递增后取快照冻结一帧。
 * 实例独立累计，勿改全局单例避免串账。
 */
class CompleteStats2Recorder {

    private var rounds = 0
    private var candidateCount = 0
    private var matchedCount = 0
    private var droppedCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var scoreSum = 0.0

    /** 记一轮排序回执：分桶累计三态标记与命中分数。 */
    fun record(result: CompleteResult) {
        rounds += 1
        candidateCount += result.totalCandidates
        matchedCount += result.hits.size
        droppedCount += result.dropped
        assumedCount += result.hits.count { it.mark == Mark2.ASSUMED }
        clampedCount += result.hits.count { it.mark == Mark2.CLAMPED }
        if (result.invalid) invalidCount += 1
        scoreSum += result.hits.sumOf { it.score }
    }

    /** 复制当前计数为只读快照；无记录时交归零口径。 */
    fun snapshot(): CompleteStats2 {
        if (rounds == 0) return CompleteStats2.Empty
        return CompleteStats2.snapshot(
            rounds = rounds,
            candidateCount = candidateCount,
            matchedCount = matchedCount,
            droppedCount = droppedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            scoreSum = scoreSum,
        )
    }
}
