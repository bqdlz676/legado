package io.legado.app.core.host.chaffgateweight

// 统计件：当前方案标签、有效/无效车次数、TopK 条数、最高分与平均分；逐条分解留在报告里
data class ChaffgateweightStats(
    val valid: Boolean,
    val schemeLabel: String,
    val grainWeight: Double,
    val effortWeight: Double,
    val count: Int,
    val validCount: Int,
    val invalidCount: Int,
    val topKSize: Int,
    val bestScore: Double,
    val averageScore: Double,
    val rankCount: Int,
    val validTotal: Int,
    val invalidTotal: Int,
    val balancedCount: Int,
    val priorityCount: Int,
) {

    fun snapshot(): ChaffgateweightStats = this

    companion object {
        // 空态：valid=false，各计数归零，最高分 0.0；上层取统计件不会拿到 null
        val Empty = ChaffgateweightStats(
            valid = false,
            schemeLabel = WeightScheme.BALANCED.label,
            grainWeight = WeightScheme.BALANCED.grainWeight,
            effortWeight = WeightScheme.BALANCED.effortWeight,
            count = 0,
            validCount = 0,
            invalidCount = 0,
            topKSize = 0,
            bestScore = 0.0,
            averageScore = 0.0,
            rankCount = 0,
            validTotal = 0,
            invalidTotal = 0,
            balancedCount = 0,
            priorityCount = 0,
        )
    }
}

// 报告转统计：累计计数由宿主带入；valid 只认 OK 码；平均分在有效车次为零时回退 0.0，避免除零
internal fun WeightReport.toStats(
    rankCount: Int,
    validTotal: Int,
    invalidTotal: Int,
    bestScore: Double,
    scoreTotal: Double,
    balancedCount: Int,
    priorityCount: Int,
): ChaffgateweightStats = ChaffgateweightStats(
    valid = valid,
    schemeLabel = scheme.label,
    grainWeight = scheme.grainWeight,
    effortWeight = scheme.effortWeight,
    count = count,
    validCount = validCount,
    invalidCount = invalidCount,
    topKSize = topK.size,
    bestScore = bestScore,
    averageScore = if (validCount > 0) scoreTotal / validCount else 0.0,
    rankCount = rankCount,
    validTotal = validTotal,
    invalidTotal = invalidTotal,
    balancedCount = balancedCount,
    priorityCount = priorityCount,
)
