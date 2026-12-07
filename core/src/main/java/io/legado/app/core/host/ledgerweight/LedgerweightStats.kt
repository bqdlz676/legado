package io.legado.app.core.host.ledgerweight

/**
 * 双权重排序汇总 Stats：在排序条目上算均分、平均贡献/惩罚、分层计数与头名，纯函数。
 * 为什么均值在条目层而不是记录层：归一化与加权只在条目上完成，汇总口径与排序一致。
 * 适用条件：输入为 Host 产出的 WeightEntry 列表；空列表返回零值汇总，不抛异常。
 */
data class WeightStats(
    val recordCount: Int,
    val avgScore: Double,
    val medianScore: Double,
    val scoreSpread: Double,
    val avgTurnoverContrib: Double,
    val avgLossPenalty: Double,
    val tierCounts: Map<WeightTier, Int>,
    val bestEntry: WeightEntry?,
    val worstEntry: WeightEntry?,
    val topContribEntry: WeightEntry?,
    val scheme: WeightScheme
)

class LedgerweightStats {

    /**
     * 汇总一批排序条目：得分、周转贡献、损耗惩罚分别取算术平均；
     * 分层按 A/B/C 计数；头名取 rank=1 的条目，条目已按序排列，不再二次排序。
     */
    fun summarize(entries: List<WeightEntry>, scheme: WeightScheme): WeightStats {
        if (entries.isEmpty()) {
            return emptyStats(scheme)
        }
        var scoreSum = 0.0
        var contribSum = 0.0
        var penaltySum = 0.0
        val tierCounts = mutableMapOf<WeightTier, Int>()
        var best: WeightEntry? = null
        var worst: WeightEntry? = null
        var topContrib: WeightEntry? = null
        for (e in entries) {
            scoreSum += e.rawScore
            contribSum += e.turnoverContrib
            penaltySum += e.lossPenalty
            tierCounts[e.tier] = (tierCounts[e.tier] ?: 0) + 1
            if (best == null || e.rank < best.rank) {
                best = e
            }
            if (worst == null || e.rank > worst.rank) {
                worst = e
            }
            if (topContrib == null || e.turnoverContrib > topContrib.turnoverContrib) {
                topContrib = e
            }
        }
        val n = entries.size
        val scores = entries.map { it.rawScore }.sorted()
        val median = medianOf(scores)
        val spread = scores.last() - scores.first()
        return WeightStats(
            recordCount = n,
            avgScore = scoreSum / n,
            medianScore = median,
            scoreSpread = spread,
            avgTurnoverContrib = contribSum / n,
            avgLossPenalty = penaltySum / n,
            tierCounts = tierCounts,
            bestEntry = best,
            worstEntry = worst,
            topContribEntry = topContrib,
            scheme = scheme
        )
    }

    /** 中位数：奇数取中间项，偶数取中间两项均值；入参已排序。 */
    private fun medianOf(sorted: List<Double>): Double {
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 空态汇总：全零、无头名；调用方可据此判断是否已有排序结果。 */
    private fun emptyStats(scheme: WeightScheme): WeightStats {
        return WeightStats(
            recordCount = 0,
            avgScore = 0.0,
            medianScore = 0.0,
            scoreSpread = 0.0,
            avgTurnoverContrib = 0.0,
            avgLossPenalty = 0.0,
            tierCounts = emptyMap(),
            bestEntry = null,
            worstEntry = null,
            topContribEntry = null,
            scheme = scheme
        )
    }
}
