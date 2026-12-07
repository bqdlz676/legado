package io.legado.app.core.host.cardchainstep

/**
 * 阶段汇总层：统计一批落阶结果在五档上的分布、分量均值与边界命中情况。
 * 空列表返回零值汇总；非法结果单独计数，不参与复杂度均值。
 */
data class CardchainStepSummary(
    val totalCount: Int,
    val validCount: Int,
    val errorCount: Int,
    val plainCount: Int,
    val twillCount: Int,
    val satinCount: Int,
    val jacquardCount: Int,
    val multiCount: Int,
    val plainRatio: Double,
    val twillRatio: Double,
    val satinRatio: Double,
    val jacquardRatio: Double,
    val multiRatio: Double,
    val avgComplexity: Double,
    val minComplexity: Double,
    val maxComplexity: Double,
    val avgDensityPart: Double,
    val avgColorPart: Double,
    val avgRepeatPart: Double,
    val boundaryHitCount: Int,
    val errorByCode: Map<Int, Int>
)

/** 阶段统计宿主：分布按阶段代码归集，占比与均值在空集合上回退 0.0。 */
class CardchainStepStats {

    /**
     * 汇总落阶结果。
     * 为什么按阶段分别计数：选型时需要看各档花板占比，合并成总数会丢掉分布；
     * 分量均值另算，用于判断复杂度主要由密度、色数还是回环驱动。
     */
    fun summarize(results: List<CardchainStepResult>): CardchainStepSummary {
        val total = results.size
        if (total == 0) {
            return emptySummary()
        }
        val valid = results.filter { it.errorCode == STEP_OK }
        val plain = countByCode(valid, CardchainStage.PLAIN.code)
        val twill = countByCode(valid, CardchainStage.TWILL.code)
        val satin = countByCode(valid, CardchainStage.SATIN.code)
        val jacquard = countByCode(valid, CardchainStage.JACQUARD.code)
        val multi = countByCode(valid, CardchainStage.MULTI.code)
        val validSize = if (valid.isEmpty()) 1 else valid.size
        val avgComplexity = if (valid.isEmpty()) 0.0 else valid.sumOf { it.complexity } / valid.size
        val minComplexity = valid.minOfOrNull { it.complexity } ?: 0.0
        val maxComplexity = valid.maxOfOrNull { it.complexity } ?: 0.0
        val avgDensity = if (valid.isEmpty()) 0.0 else valid.sumOf { it.densityPart } / valid.size
        val avgColor = if (valid.isEmpty()) 0.0 else valid.sumOf { it.colorPart } / valid.size
        val avgRepeat = if (valid.isEmpty()) 0.0 else valid.sumOf { it.repeatPart } / valid.size
        val boundaryHits = valid.count { it.boundaryHit }
        val errorByCode = results.filter { it.errorCode != STEP_OK }
            .groupingBy { it.errorCode }
            .eachCount()
        return CardchainStepSummary(
            totalCount = total,
            validCount = valid.size,
            errorCount = total - valid.size,
            plainCount = plain,
            twillCount = twill,
            satinCount = satin,
            jacquardCount = jacquard,
            multiCount = multi,
            plainRatio = plain.toDouble() / validSize,
            twillRatio = twill.toDouble() / validSize,
            satinRatio = satin.toDouble() / validSize,
            jacquardRatio = jacquard.toDouble() / validSize,
            multiRatio = multi.toDouble() / validSize,
            avgComplexity = avgComplexity,
            minComplexity = minComplexity,
            maxComplexity = maxComplexity,
            avgDensityPart = avgDensity,
            avgColorPart = avgColor,
            avgRepeatPart = avgRepeat,
            boundaryHitCount = boundaryHits,
            errorByCode = errorByCode
        )
    }

    /** 取复杂度最高的前 n 条有效落阶，用于定位最复杂花型；n 越界自动夹到列表长度。 */
    fun highestComplexity(results: List<CardchainStepResult>, n: Int): List<CardchainStepResult> {
        val valid = results.filter { it.errorCode == STEP_OK }
        val safeN = n.coerceIn(0, valid.size)
        return valid.sortedByDescending { it.complexity }.take(safeN)
    }

    /** 有效落阶按阶段归集的计数表，供分布图直接读取；非法条目不进入表内。 */
    fun stageTable(results: List<CardchainStepResult>): Map<String, Int> {
        return results.filter { it.errorCode == STEP_OK }
            .groupingBy { it.stageCode }
            .eachCount()
    }

    /** 按阶段代码计数，避免在汇总层重复字符串比较逻辑。 */
    private fun countByCode(results: List<CardchainStepResult>, code: String): Int {
        return results.count { it.stageCode == code }
    }

    /** 空态汇总：五档计数、占比与均值全零，映射为空，供空数据报表直接渲染。 */
    private fun emptySummary(): CardchainStepSummary {
        return CardchainStepSummary(
            0, 0, 0, 0, 0, 0, 0, 0,
            0.0, 0.0, 0.0, 0.0, 0.0,
            0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, emptyMap()
        )
    }
}
