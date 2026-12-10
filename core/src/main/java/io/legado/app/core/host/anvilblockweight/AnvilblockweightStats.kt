package io.legado.app.core.host.anvilblockweight

/**
 * 工位排序统计画像：跨多批累计，出参只读快照。
 * 排序器回答“这批谁先谁后”，画像回答“这些批整体排产重心落在哪套方案、条目质量如何”。
 */
data class AnvilblockweightStats(
    /** 累计排序批次数：每调一次 rank 记一批。 */
    val rounds: Int,

    /** 累计合法条目数：进入正式名次的工位合计。 */
    val rankedCount: Int,

    /** 累计非法条目数：坏参与重复标识合计。 */
    val invalidCount: Int,

    /** 含合法条目的批次数：整批全非法或空批不计入。 */
    val validBatches: Int,

    /** 方案使用计数：看两套权重方案各被用了多少批。 */
    val schemeBreakdown: Map<WeightScheme, Int>,

    /** 合法条目总分累计：供平均得分折算。 */
    val scoreSum: Double,

    /** 熔量段贡献累计：看排产重心偏熔炼还是偏锻打。 */
    val meltSegSum: Double,

    /** 锤次段贡献累计：与熔量段成对出，两段之和应等于总分累计。 */
    val hammerSegSum: Double,

    /** 单批最高总分：无合法条目时为 0.0。 */
    val topScore: Double,

    /** 重复标识条目数：单列便于发现录入重复工位。 */
    val duplicateCount: Int
) {
    companion object {
        /** 空画像：尚未记录时的确定初值，字段永不为 null。 */
        val Empty: AnvilblockweightStats = AnvilblockweightStats(
            rounds = 0,
            rankedCount = 0,
            invalidCount = 0,
            validBatches = 0,
            schemeBreakdown = emptyMap(),
            scoreSum = 0.0,
            meltSegSum = 0.0,
            hammerSegSum = 0.0,
            topScore = 0.0,
            duplicateCount = 0
        )

        /** 拼装快照：Map 拷贝为不可变，外部改动不影响累计器内部状态。 */
        fun snapshot(
            rounds: Int,
            rankedCount: Int,
            invalidCount: Int,
            validBatches: Int,
            schemeBreakdown: Map<WeightScheme, Int>,
            scoreSum: Double,
            meltSegSum: Double,
            hammerSegSum: Double,
            topScore: Double,
            duplicateCount: Int
        ): AnvilblockweightStats = AnvilblockweightStats(
            rounds = rounds,
            rankedCount = rankedCount,
            invalidCount = invalidCount,
            validBatches = validBatches,
            schemeBreakdown = schemeBreakdown.toMap(),
            scoreSum = scoreSum,
            meltSegSum = meltSegSum,
            hammerSegSum = hammerSegSum,
            topScore = topScore,
            duplicateCount = duplicateCount
        )
    }

    /** 平均条目得分：合法条目为分母；无合法条目回退 0.0，不做除零。 */
    val avgScore: Double
        get() = if (rankedCount == 0) 0.0 else scoreSum / rankedCount

    /** 非法占比：按条目计；无条目时回退 0.0。 */
    val invalidRatio: Double
        get() {
            val total = rankedCount + invalidCount
            return if (total == 0) 0.0 else invalidCount.toDouble() / total
        }
}

/**
 * 累计器：逐批回执喂入，内部可变状态，对外只出只读快照。
 */
class AnvilblockweightStatsRecorder {

    private var rounds: Int = 0
    private var rankedCount: Int = 0
    private var invalidCount: Int = 0
    private var validBatches: Int = 0
    private var scoreSum: Double = 0.0
    private var meltSegSum: Double = 0.0
    private var hammerSegSum: Double = 0.0
    private var topScore: Double = 0.0
    private var duplicateCount: Int = 0
    private val schemeBreakdown: MutableMap<WeightScheme, Int> = mutableMapOf()

    /**
     * 记录一批排序回执。
     * 重复标识在非法条目里再单列一次：非法计数看总量，重复计数看录入质量，两个口径不互相替代。
     */
    fun record(result: WeightRankResult) {
        rounds += 1
        rankedCount += result.validCount
        invalidCount += result.invalidCount
        if (result.validCount > 0) validBatches += 1
        schemeBreakdown[result.scheme] = (schemeBreakdown[result.scheme] ?: 0) + 1
        for (score in result.all) {
            if (score.errorCode == WeightErrorCode.OK) {
                scoreSum += score.totalScore
                meltSegSum += score.meltSegment
                hammerSegSum += score.hammerSegment
                if (score.totalScore > topScore) topScore = score.totalScore
            } else if (score.errorCode == WeightErrorCode.DUPLICATE_ID) {
                duplicateCount += 1
            }
        }
    }

    /** 出快照：内部可变状态拷成 [AnvilblockweightStats]，之后再记录不影响旧快照。 */
    fun snapshot(): AnvilblockweightStats = AnvilblockweightStats.snapshot(
        rounds = rounds,
        rankedCount = rankedCount,
        invalidCount = invalidCount,
        validBatches = validBatches,
        schemeBreakdown = schemeBreakdown,
        scoreSum = scoreSum,
        meltSegSum = meltSegSum,
        hammerSegSum = hammerSegSum,
        topScore = topScore,
        duplicateCount = duplicateCount
    )
}
