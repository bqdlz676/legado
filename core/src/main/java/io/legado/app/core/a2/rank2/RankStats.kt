package io.legado.app.core.a2.rank2

/**
 * 打分链路只读统计快照。
 *
 * @param scoredCount 打分次数
 * @param clampedCount 参数越界被钳制次数
 * @param degenerateCount 空文档兜底次数
 * @param cappedCount 融合分触上限次数
 * @param invalidCount 权重和为 0 兜底次数
 * @param avgScore 平均分 = 得分总和 / 打分次数；无记录为 0，不除零
 * @param bestDocId 最高分文档；无记录为 null，平手取最先记录者
 * @param bestScore 最高分；无记录为 0
 */
data class RankStats(
    val scoredCount: Int,
    val clampedCount: Int,
    val degenerateCount: Int,
    val cappedCount: Int,
    val invalidCount: Int,
    val avgScore: Double,
    val bestDocId: String?,
    val bestScore: Double,
) {

    companion object {

        /** 空基线：计数归零、均分 0、最高分文档为空。 */
        val Empty: RankStats = RankStats(0, 0, 0, 0, 0, 0.0, null, 0.0)

        /** 由累加器装快照；次数为零时均值与最高分交归零口径，堵住除零。 */
        fun snapshot(
            scoredCount: Int,
            clampedCount: Int,
            degenerateCount: Int,
            cappedCount: Int,
            invalidCount: Int,
            scoreSum: Double,
            bestDocId: String?,
            bestScore: Double,
        ): RankStats {
            val avg = if (scoredCount > 0) scoreSum / scoredCount else 0.0
            return RankStats(
                scoredCount = scoredCount,
                clampedCount = clampedCount,
                degenerateCount = degenerateCount,
                cappedCount = cappedCount,
                invalidCount = invalidCount,
                avgScore = avg,
                bestDocId = bestDocId,
                bestScore = bestScore,
            )
        }
    }
}

/**
 * 打分期统计累加器：只增不改，与只读快照分开。
 *
 * 为什么累加器独立成类：快照不能边打分边写；可变计数收进 recorder，读统计时取
 * 不可变快照，避免快照被后续打分污染。
 */
class RankStatsRecorder {

    private var scored = 0
    private var clamped = 0
    private var degenerate = 0
    private var capped = 0
    private var invalid = 0
    private var scoreSum = 0.0
    private var bestDocId: String? = null
    private var bestScore = Double.NEGATIVE_INFINITY

    /**
     * 上报一条打分记录。
     *
     * @param docId 被打分文档标识
     * @param score 该文档得分（钳制 / 兜底后的值计入平均）
     * @param clamped 参数越界钳制标记
     * @param degenerate 空文档标记
     * @param capped 融合触上限标记
     * @param invalid 权重和为 0 标记
     */
    fun record(
        docId: String,
        score: Double,
        clamped: Boolean,
        degenerate: Boolean,
        capped: Boolean,
        invalid: Boolean,
    ) {
        scored += 1
        if (clamped) this.clamped += 1
        if (degenerate) this.degenerate += 1
        if (capped) this.capped += 1
        if (invalid) this.invalid += 1
        scoreSum += score
        // 严格大于才替换：平手保留最先记录者，保证同输入快照可复现。
        if (bestDocId == null || score > bestScore) {
            bestDocId = docId
            bestScore = score
        }
    }

    /** 复制当前计数为只读快照；零记录时最高分文档与最高分交归零口径。 */
    fun snapshot(): RankStats {
        if (scored == 0) return RankStats.Empty
        return RankStats.snapshot(
            scoredCount = scored,
            clampedCount = clamped,
            degenerateCount = degenerate,
            cappedCount = capped,
            invalidCount = invalid,
            scoreSum = scoreSum,
            bestDocId = bestDocId,
            bestScore = bestScore,
        )
    }
}
