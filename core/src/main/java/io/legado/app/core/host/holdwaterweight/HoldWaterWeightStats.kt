package io.legado.app.core.host.holdwaterweight

/** 排序结果统计：总分均值、头名与次名分差、两段贡献占比均值。 */
data class WeightStats(
    val totalCount: Int,
    val averageScore: Double,
    val topScore: Double,
    val topGap: Double,
    val averageWaterShare: Double,
    val averageWoodShare: Double,
)

/**
 * 双权重统计器。
 * 为什么统计独立成类：Host 负责排序与占比分解，Stats 负责横向汇总与方案对照；
 * 拆开后调权重公式不会牵动验收统计口径。
 */
class HoldWaterWeightStats {

    /**
     * 汇总单次排序结果。
     * 空结果各统计量回退 0.0，不抛异常；topGap 在不足两桶时记 0.0（没有次名可比）。
     */
    fun summarize(result: WeightResult): WeightStats {
        val list = result.ranked
        if (list.isEmpty()) {
            return WeightStats(
                totalCount = 0,
                averageScore = 0.0,
                topScore = 0.0,
                topGap = 0.0,
                averageWaterShare = 0.0,
                averageWoodShare = 0.0,
            )
        }

        var totalScore = 0.0
        var totalWaterShare = 0.0
        var totalWoodShare = 0.0
        for (bucket in list) {
            totalScore += bucket.score
            totalWaterShare += bucket.waterPartShare
            totalWoodShare += bucket.woodPartShare
        }
        val averageScore = safeDivide(totalScore, list.size.toDouble())
        val averageWaterShare = safeDivide(totalWaterShare, list.size.toDouble())
        val averageWoodShare = safeDivide(totalWoodShare, list.size.toDouble())

        val topScore = list.first().score
        val topGap = if (list.size >= 2) topScore - list[1].score else 0.0

        return WeightStats(
            totalCount = list.size,
            averageScore = averageScore,
            topScore = topScore,
            topGap = topGap,
            averageWaterShare = averageWaterShare,
            averageWoodShare = averageWoodShare,
        )
    }

    /**
     * 两套方案对照：分别传入均衡与省木优先的排序结果，返回头名桶名与头名分差。
     * 为什么在 Stats 做对照：方案对照属于验收视角，Host 不感知另一套方案的存在。
     */
    fun compareSchemes(
        balanced: WeightResult,
        saveWood: WeightResult,
    ): SchemeComparison {
        val balancedTop = balanced.ranked.firstOrNull()?.name ?: ""
        val saveWoodTop = saveWood.ranked.firstOrNull()?.name ?: ""
        val balancedTopScore = balanced.ranked.firstOrNull()?.score ?: 0.0
        val saveWoodTopScore = saveWood.ranked.firstOrNull()?.score ?: 0.0
        return SchemeComparison(
            balancedTopName = balancedTop,
            saveWoodTopName = saveWoodTop,
            balancedTopScore = balancedTopScore,
            saveWoodTopScore = saveWoodTopScore,
            topChanged = balancedTop != saveWoodTop,
        )
    }

    /** 提取排序后的桶名清单：供 TopK 展示与对外汇报只取名称时使用。 */
    fun rankedNames(result: WeightResult): List<String> {
        return result.ranked.map { it.name }
    }

    /** 中位得分：清单为奇数取中间项，偶数取中间两项均值；空表回退 0.0。 */
    fun medianScore(result: WeightResult): Double {
        val list = result.ranked
        if (list.isEmpty()) {
            return 0.0
        }
        val middle = list.size / 2
        return if (list.size % 2 == 1) {
            list[middle].score
        } else {
            (list[middle - 1].score + list[middle].score) / 2.0
        }
    }

    /** 得分离散度：头名减末名，差值越大说明桶次拉开越明显。 */
    fun scoreSpread(result: WeightResult): Double {
        if (result.ranked.size < 2) {
            return 0.0
        }
        return result.ranked.first().score - result.ranked.last().score
    }

    /** 逐桶盛水段占比清单：与排序结果同序，便于单独回看盛水贡献。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun waterShareList(result: WeightResult): List<Double> {
        return result.ranked.map { it.waterPartShare }
    }

    /** 逐桶省木段占比清单：与排序结果同序，便于单独回看省木贡献。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun woodShareList(result: WeightResult): List<Double> {
        return result.ranked.map { it.woodPartShare }
    }

    /** 全清单省木段平均占比：空表回退 0.0，供方案对照时看两段权重落点。预留，尚未接线：当前主源与测试均未调用本方法。 */
    fun averageWoodShare(result: WeightResult): Double {
        if (result.ranked.isEmpty()) {
            return 0.0
        }
        var total = 0.0
        for (bucket in result.ranked) {
            total += bucket.woodPartShare
        }
        return safeDivide(total, result.ranked.size.toDouble())
    }

    /** 安全除法：分母非正回退 0.0，统计环节同样禁止除零。 */
    private fun safeDivide(numerator: Double, denominator: Double): Double {
        if (denominator.isNaN() || denominator.isInfinite() || denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }
}

/** 两套方案对照结果：头名是否易主及各自头名得分，供验收判断权重切换的影响。 */
data class SchemeComparison(
    val balancedTopName: String,
    val saveWoodTopName: String,
    val balancedTopScore: Double,
    val saveWoodTopScore: Double,
    val topChanged: Boolean,
)
