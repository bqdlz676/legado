package io.legado.app.core.host.impressionweight

/**
 * 双权重排序统计：汇总两套方案的榜首、均分与样本概貌。
 * 统计只读取排序结果与原始条目，不回写打分；空输入返回 Empty 常量。
 */
data class ImpressionWeightStats(
    val totalPlates: Int,
    val validCount: Int,
    val invalidCount: Int,
    val bestId: String,
    val bestScore: Double,
    val avgScore: Double,
    val totalImpressions: Double,
    val avgYield: Double,
    val balancedBestId: String,
    val yieldFirstBestId: String,
    val sameWinner: Boolean,
    val balancedTopScore: Double,
    val yieldFirstTopScore: Double,
    val maxYield: Double,
    val minYield: Double,
    val topScoreGap: Double,
    val rankFlipCount: Int,
    val impressionsPerPlate: Double,
    val schemeCount: Int
) {

    /** 快照自报：统计对象不可变，返回自身即当前口径快照。预留，尚未接线：当前主源与测试未调用本方法。 */
    fun snapshot(): ImpressionWeightStats = this

    companion object {

        /** 名次翻转计数：与 Host 口径一致，按编号对齐两套名次，位次差超过 1 计一次。 */
        private fun countFlips(
            balanced: List<ImpressionScore>,
            yieldFirst: List<ImpressionScore>
        ): Int {
            val yieldOrder = yieldFirst.mapIndexed { index, score -> score.id to index }.toMap()
            var flips = 0
            for ((index, score) in balanced.withIndex()) {
                val other = yieldOrder[score.id] ?: continue
                if (kotlin.math.abs(index - other) > 1) {
                    flips += 1
                }
            }
            return flips
        }

        /** 空态口径：计数与均值归零，榜首留空串，sameWinner 取 false。 */
        val Empty = ImpressionWeightStats(
            totalPlates = 0,
            validCount = 0,
            invalidCount = 0,
            bestId = "",
            bestScore = 0.0,
            avgScore = 0.0,
            totalImpressions = 0.0,
            avgYield = 0.0,
            balancedBestId = "",
            yieldFirstBestId = "",
            sameWinner = false,
            balancedTopScore = 0.0,
            yieldFirstTopScore = 0.0,
            maxYield = 0.0,
            minYield = 0.0,
            topScoreGap = 0.0,
            rankFlipCount = 0,
            impressionsPerPlate = 0.0,
            schemeCount = 2
        )

        /** 汇总：传入两套方案的排序结果与原始条目；方案口径差异只体现在榜首与得分上。 */
        fun summarize(
            plates: List<ImpressionPlate>,
            balanced: ImpressionRanking,
            yieldFirst: ImpressionRanking
        ): ImpressionWeightStats {
            if (plates.isEmpty() || balanced.entries.isEmpty()) {
                return Empty
            }
            val validEntries = balanced.entries
            val balancedTop = balanced.entries.firstOrNull()
            val yieldTop = yieldFirst.entries.firstOrNull()
            val validPlates = plates.filter {
                it.impressions.isFinite() && it.impressions >= 0.0 &&
                    it.yield.isFinite() && it.yield >= 0.0 && it.yield <= 1.0
            }
            val balancedBest = balancedTop?.id ?: ""
            val yieldBest = yieldTop?.id ?: ""
            return ImpressionWeightStats(
                totalPlates = plates.size,
                validCount = validEntries.size,
                invalidCount = plates.size - validEntries.size,
                bestId = balancedBest,
                bestScore = balancedTop?.score ?: 0.0,
                avgScore = validEntries.map { it.score }.average(),
                totalImpressions = validPlates.map { it.impressions }.sum(),
                avgYield = validPlates.map { it.yield }.average(),
                balancedBestId = balancedBest,
                yieldFirstBestId = yieldBest,
                sameWinner = balancedBest.isNotBlank() && balancedBest == yieldBest,
                balancedTopScore = balancedTop?.score ?: 0.0,
                yieldFirstTopScore = yieldTop?.score ?: 0.0,
                maxYield = validPlates.maxOfOrNull { it.yield } ?: 0.0,
                minYield = validPlates.minOfOrNull { it.yield } ?: 0.0,
                topScoreGap = kotlin.math.abs(
                    (balancedTop?.score ?: 0.0) - (yieldTop?.score ?: 0.0)
                ),
                rankFlipCount = countFlips(validEntries, yieldFirst.entries),
                impressionsPerPlate = if (validPlates.isEmpty()) 0.0 else
                    validPlates.map { it.impressions }.average(),
                schemeCount = WeightScheme.values().size
            )
        }
    }
}
