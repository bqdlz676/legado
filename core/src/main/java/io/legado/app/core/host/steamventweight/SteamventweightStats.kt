package io.legado.app.core.host.steamventweight

// 统计件：data class 承载排序累计口径，snapshot() 出快照；companion 给 Empty 初始值。

/** 排序统计快照：出榜次数、非法次数、最近方案名、最近首名、榜单均分与峰值分。 */
data class WeightStats(
    val rankedCount: Int,
    val invalidCount: Int,
    val lastSchemeLabel: String?,
    val lastTopItemId: String?,
    val avgTopScore: Double,
    val maxTopScore: Double,
) {
    /** 出当前快照：字段即口径本身，不再二次加工，保证可逐字回算。 */
    fun snapshot(): WeightStats = this

    companion object {
        /** 空态统计：全零、方案名为空，作为累计起点。 */
        val Empty: WeightStats = WeightStats(
            rankedCount = 0,
            invalidCount = 0,
            lastSchemeLabel = null,
            lastTopItemId = null,
            avgTopScore = 0.0,
            maxTopScore = 0.0,
        )
    }
}

/** 统计累计器：逐条记录排序结果，出榜项累计均分与峰值；非法项只计件数。 */
class WeightStatsAccumulator(private var stats: WeightStats = WeightStats.Empty) {

    // 已出榜条目总分累计与条数，供均分回算；单独保存避免扫快照重算。
    private var scoreSum: Double = 0.0
    private var scoreItems: Int = 0

    /** 记录一条排序结果；Ranked 累计榜单条目分，Invalid 只记非法次数。 */
    fun record(result: RankResult): WeightStats {
        stats = when (result) {
            is RankResult.Ranked -> {
                val items = result.ordered
                val sum = items.sumOf { it.score }
                scoreSum += sum
                scoreItems += items.size
                // 均分按累计条目重算；条目为零时记 0，分母先判零避免除零。
                val avg = if (scoreItems == 0) 0.0 else scoreSum / scoreItems
                val peak = items.maxOfOrNull { it.score } ?: 0.0
                stats.copy(
                    rankedCount = stats.rankedCount + 1,
                    invalidCount = stats.invalidCount,
                    lastSchemeLabel = result.scheme.display(),
                    lastTopItemId = items.firstOrNull()?.itemId,
                    avgTopScore = avg,
                    maxTopScore = maxOf(stats.maxTopScore, peak),
                )
            }
            is RankResult.Invalid -> stats.copy(
                rankedCount = stats.rankedCount,
                invalidCount = stats.invalidCount + 1,
                lastSchemeLabel = stats.lastSchemeLabel,
                lastTopItemId = stats.lastTopItemId,
                avgTopScore = stats.avgTopScore,
                maxTopScore = stats.maxTopScore,
            )
        }
        return stats
    }

    /** 批量记录：逐条复用 record，保持单条口径一致。 */
    fun recordAll(results: List<RankResult>): WeightStats {
        results.forEach { record(it) }
        return stats
    }

    /** 取当前快照。 */
    fun snapshot(): WeightStats = stats.snapshot()

    /** 复位到 Empty；便于一轮批次结束后重新累计。 */
    fun reset(): WeightStats {
        stats = WeightStats.Empty
        scoreSum = 0.0
        scoreItems = 0
        return stats
    }

    /** 出榜率：出榜批次数占累计批次比例；无记录时记 0，分母先判零避免除零。 */
    fun rankedRatio(): Double {
        val total = stats.rankedCount + stats.invalidCount
        return if (total == 0) 0.0 else stats.rankedCount.toDouble() / total
    }
}
