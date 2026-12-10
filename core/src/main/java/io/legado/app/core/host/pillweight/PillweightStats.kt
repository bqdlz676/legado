package io.legado.app.core.host.pillweight

// 统计件：落前排第一名标量与全方汇总量；前排明细留在状态里；data class 不手写 equals/hashCode
data class PillweightStats(
    val itemCount: Int,
    val schemeLabel: String,
    val tasteWeight: Double,
    val doseWeight: Double,
    val keptCount: Int,
    val totalDose: Double,
    val meanDoseShare: Double,
    val tasteTotal: Int,
    val averageTasteScore: Double,
    val averageDoseScore: Double,
    val reportCount: Int,
    val topName: String,
    val topTotalScore: Double,
    val valid: Boolean,
) {

    fun snapshot(): PillweightStats = this

    companion object {
        val Empty = PillweightStats(
            itemCount = 0,
            schemeLabel = WeightScheme.BALANCED.label,
            tasteWeight = 0.5,
            doseWeight = 0.5,
            keptCount = 0,
            totalDose = 0.0,
            meanDoseShare = 0.0,
            tasteTotal = 0,
            averageTasteScore = 0.0,
            averageDoseScore = 0.0,
            reportCount = 0,
            topName = "",
            topTotalScore = 0.0,
            valid = false,
        )
    }
}

// 状态转统计：前排缺省时 topName 留空串、得分 0.0；valid 只认 OK 码
internal fun PillweightState.toStats(): PillweightStats {
    val top = ranking.firstOrNull()
    return PillweightStats(
        itemCount = itemCount,
        schemeLabel = scheme.label,
        tasteWeight = coefficient.tasteWeight,
        doseWeight = coefficient.doseWeight,
        keptCount = ranking.size,
        totalDose = totalDose,
        meanDoseShare = meanDoseShare,
        tasteTotal = tasteTotal,
        averageTasteScore = averageTasteScore,
        averageDoseScore = averageDoseScore,
        reportCount = reports.size,
        topName = top?.name ?: "",
        topTotalScore = top?.totalScore ?: 0.0,
        valid = error == PillweightError.OK,
    )
}
