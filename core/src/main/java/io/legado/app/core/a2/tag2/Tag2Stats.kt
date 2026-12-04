package io.legado.app.core.a2.tag2

/**
 * 标签匹配域只读统计快照。
 *
 * 为什么做成不可变快照：统计件被分类层与埋点层随时读取，字段全只读，避免上层顺手改计数
 * 造成显示值与匹配记录脱节；空批归 [EMPTY]，各计数归零、均值为 0。
 *
 * @param policyCount 上报策略条数
 * @param matchCount 命中条目数
 * @param conflictCount 多规则同时命中、走仲裁取舍的次数
 * @param invalidCount 非法兜底（invalid）次数
 * @param avgScore 命中条目平均得分（按命中条数摊，零命中为 0）
 */
data class Tag2Stats(
    val policyCount: Int,
    val matchCount: Int,
    val conflictCount: Int,
    val invalidCount: Int,
    val avgScore: Double,
) {

    companion object {
        /** 空批基线：全部归零，供空态与兜底直接复用。 */
        val EMPTY = Tag2Stats(
            policyCount = 0,
            matchCount = 0,
            conflictCount = 0,
            invalidCount = 0,
            avgScore = 0.0,
        )
    }

    /** 是否有任何上报条目；空态上层可直接走兜底展示。 */
    val nonEmpty: Boolean
        get() = matchCount > 0

    /** 冲突率：仲裁次数占命中条目比；零命中为 0，不除零。 */
    fun conflictRatio(): Double =
        if (matchCount == 0) 0.0 else conflictCount.toDouble() / matchCount
}

/**
 * 标签统计累加器：逐条上报匹配结论，冻结一帧只读快照。
 *
 * 为什么冲突单独计数：单规则命中与多规则仲裁是两类成本，混在命中数里看不出仲裁
 * 压力；这里冲突次数独立累计，供上层评估策略集重叠度。
 */
class Tag2StatsRecorder {

    private var policyCount = 0
    private var matchCount = 0
    private var conflictCount = 0
    private var invalidCount = 0
    private var scoreSum = 0.0

    /**
     * 上报一条匹配结论；[conflict] 表示该条是否来自多规则仲裁。
     */
    fun record(match: TagMatch, policyCount: Int, conflict: Boolean) {
        this.policyCount += policyCount
        if (match.matched) {
            matchCount++
            scoreSum += match.score
            if (conflict) {
                conflictCount++
            }
        }
        if (match.verdict == Tag2Verdict.Invalid) {
            invalidCount++
        }
    }

    /** 取当前计数只读快照；平均得分按命中条数摊，零命中返 0，不除零。 */
    fun snapshot(): Tag2Stats {
        val avg = if (matchCount == 0) 0.0 else scoreSum / matchCount
        return Tag2Stats(
            policyCount = policyCount,
            matchCount = matchCount,
            conflictCount = conflictCount,
            invalidCount = invalidCount,
            avgScore = avg,
        )
    }
}
