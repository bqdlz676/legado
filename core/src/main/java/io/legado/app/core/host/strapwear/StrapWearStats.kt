package io.legado.app.core.host.strapwear

/**
 * 双权重排序统计快照：累计排序轮次、两套方案各跑次数、空表与非法条目支路计数。
 * 比率派生值分母先判零，空态返 0.0，不除零。
 */
data class StrapWearStats(
    val rankedCount: Int,
    val balancedCount: Int,
    val woodSaverCount: Int,
    val emptyInputCount: Int,
    val invalidItemCount: Int,
    val badTopKCount: Int,
    val topScoreSum: Double
) {
    /** 有效排序占比：分母为累计排序轮次；零轮次返 0.0。 */
    val validRatio: Double
        get() = if (rankedCount == 0) 0.0 else (rankedCount - emptyInputCount - invalidItemCount - badTopKCount).toDouble() / rankedCount

    /** 均衡方案占比：分母为累计排序轮次；空态返 0.0。 */
    val balancedRatio: Double
        get() = if (rankedCount == 0) 0.0 else balancedCount.toDouble() / rankedCount

    /** 省木优先方案占比：分母为累计排序轮次；空态返 0.0。 */
    val woodSaverRatio: Double
        get() = if (rankedCount == 0) 0.0 else woodSaverCount.toDouble() / rankedCount

    /** 历次榜首平均得分：分母为累计排序轮次；空态返 0.0，不除零。 */
    val avgTopScore: Double
        get() = if (rankedCount == 0) 0.0 else topScoreSum / rankedCount

    /** 异常支路合计：空表、非法条目、坏 K 三路并账，供一眼看排障压力。 */
    val invalidBranchCount: Int
        get() = emptyInputCount + invalidItemCount + badTopKCount

    /** 有效排序件数：总轮次扣三路异常，与 validRatio 分子对账一致。 */
    val okCount: Int
        get() = rankedCount - invalidBranchCount

    /** 记录仪：逐条吃排序回执，按方案与支路分别挂账。 */
    class Recorder {
        private var rankedCount = 0
        private var balancedCount = 0
        private var woodSaverCount = 0
        private var emptyInputCount = 0
        private var invalidItemCount = 0
        private var badTopKCount = 0
        private var topScoreSum = 0.0

        /** 记一条排序回执：方案计数与支路计数分开，互不串账。 */
        fun record(result: RankResult) {
            rankedCount += 1
            when (result.scheme) {
                WeightScheme.BALANCED -> balancedCount += 1
                WeightScheme.WOOD_SAVER -> woodSaverCount += 1
            }
            when (result.code) {
                RankCode.EMPTY_INPUT -> emptyInputCount += 1
                RankCode.INVALID_ITEM -> invalidItemCount += 1
                RankCode.BAD_TOP_K -> badTopKCount += 1
                RankCode.OK -> Unit
            }
            // 榜首得分挂账：只取首条，空清单与非法支路不加分。
            result.entries.firstOrNull()?.let { topScoreSum += it.score }
        }

        /** 出只读快照：内部计数不外泄。 */
        fun snapshot(): StrapWearStats {
            return StrapWearStats(
                rankedCount = rankedCount,
                balancedCount = balancedCount,
                woodSaverCount = woodSaverCount,
                emptyInputCount = emptyInputCount,
                invalidItemCount = invalidItemCount,
                badTopKCount = badTopKCount,
                topScoreSum = topScoreSum
            )
        }
    }

    companion object {
        /** 空基线：未排序时的归零快照，供初始态与空态对照。 */
        val Empty = StrapWearStats(0, 0, 0, 0, 0, 0, 0.0)
    }
}
