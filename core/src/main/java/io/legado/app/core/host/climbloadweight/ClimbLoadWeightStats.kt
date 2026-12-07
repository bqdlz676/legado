package io.legado.app.core.host.climbloadweight

/**
 * 双权重排序累计统计（ClimbLoadWeightStats）。
 *
 * 值对象：不持宿主引用，不手写 copy/equals/hashCode。
 * 两套方案分别计数；失败件不计入候选评分总量；得分与上品数只累计 Ranked 件。
 */
data class WeightStats(

    /** 累计排序次数（含失败，不含空列表空转）。 */
    val rankings: Long,

    /** 累计入榜候选数（仅 Ranked 态）。 */
    val candidatesScored: Long,

    /** 均衡方案次数。 */
    val balancedCount: Long,

    /** 省竹优先方案次数。 */
    val savingCount: Long,

    /** 失败次数。 */
    val failCount: Long,

    /** 入榜候选得分之和（仅 Ranked 态）。 */
    val totalScoreSum: Double,

    /** 上品件数（仅 Ranked 态）。 */
    val highGradeCount: Long,

    /** 重载件数（仅 Ranked 态）。 */
    val heavyLoadCount: Long,

    /** 省料件数（仅 Ranked 态）。 */
    val savingTierCount: Long,

    /** 头名件数（每次 Ranked 至多一件）。 */
    val topRankCount: Long,
) {

    /** 快照：返回自身只读视图。 */
    fun snapshot(): WeightStats = this

    companion object {

        /** 空统计。 */
        val Empty: WeightStats = WeightStats(0, 0, 0, 0, 0, 0.0, 0, 0, 0, 0)

        /** 累加一次排序状态；Ranked 按方案分流计数，Failed 只进失败计数。 */
        fun accumulate(prev: WeightStats, state: WeightState): WeightStats {
            when (state) {
                is WeightState.Failed -> {
                    return prev.copy(rankings = prev.rankings + 1, failCount = prev.failCount + 1)
                }
                is WeightState.Ranked -> {
                    val schemeDelta = if (state.scheme == WeightScheme.Balanced) {
                        prev.copy(balancedCount = prev.balancedCount + 1)
                    } else {
                        prev.copy(savingCount = prev.savingCount + 1)
                    }
                    var scoreSum = schemeDelta.totalScoreSum
                    var highGrades = schemeDelta.highGradeCount
                    var heavyLoads = schemeDelta.heavyLoadCount
                    var savingTiers = schemeDelta.savingTierCount
                    var topRanks = schemeDelta.topRankCount
                    for (entry in state.entries) {
                        scoreSum += entry.score
                        if (entry.grade == "上品") {
                            highGrades += 1
                        }
                        if (entry.loadTier == "重载") {
                            heavyLoads += 1
                        }
                        if (entry.usageTier == "省料") {
                            savingTiers += 1
                        }
                        if (entry.isTopRank) {
                            topRanks += 1
                        }
                    }
                    return schemeDelta.copy(
                        rankings = schemeDelta.rankings + 1,
                        candidatesScored = schemeDelta.candidatesScored + state.entries.size.toLong(),
                        totalScoreSum = scoreSum,
                        highGradeCount = highGrades,
                        heavyLoadCount = heavyLoads,
                        savingTierCount = savingTiers,
                        topRankCount = topRanks,
                    )
                }
                WeightState.Empty -> {
                    // 空列表属于正常空态，不计入排序次数与评分总量。
                    return prev
                }
            }
        }

        /** 方案覆盖率：无排序时记 0，避免除零。 */
        fun schemeCoverage(stats: WeightStats): Double {
            if (stats.rankings == 0L) {
                return 0.0
            }
            return (stats.balancedCount + stats.savingCount).toDouble() / stats.rankings.toDouble()
        }

        /** 入榜候选平均分：无评分件时记 0，避免除零。 */
        fun averageScore(stats: WeightStats): Double {
            if (stats.candidatesScored == 0L) {
                return 0.0
            }
            return stats.totalScoreSum / stats.candidatesScored.toDouble()
        }

        /** 省料件占比：无评分件时记 0，避免除零。 */
        fun savingTierRate(stats: WeightStats): Double {
            if (stats.candidatesScored == 0L) {
                return 0.0
            }
            return stats.savingTierCount.toDouble() / stats.candidatesScored.toDouble()
        }

        /** 头名覆盖率：无排序时记 0，避免除零。 */
        fun topRankRate(stats: WeightStats): Double {
            if (stats.rankings == 0L) {
                return 0.0
            }
            return stats.topRankCount.toDouble() / stats.rankings.toDouble()
        }
    }
}
