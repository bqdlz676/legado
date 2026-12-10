package io.legado.app.core.host.windfanform

// 统计件：最近一次形制测算的关键数值，加上累计次数、有效产能合计与四档分布；明细留在报告里
data class WindfanformStats(
    val valid: Boolean,
    val errorLabel: String,
    val gradeLabel: String,
    val tipSpeed: Double,
    val windSpeed: Double,
    val airflowM3s: Double,
    val liftCapacityKgS: Double,
    val circumferenceM: Double,
    val inspectCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val capacityTotal: Double,
    val capacityAverage: Double,
    val breezeCount: Int,
    val gentleCount: Int,
    val strongCount: Int,
    val galeCount: Int,
) {

    fun snapshot(): WindfanformStats = this

    companion object {
        // 空态：valid=false，计数与产能合计归零；上层取统计件不会拿到 null
        val Empty = WindfanformStats(
            valid = false,
            errorLabel = FormError.NON_FINITE.label,
            gradeLabel = FormGrade.BREEZE.label,
            tipSpeed = 0.0,
            windSpeed = 0.0,
            airflowM3s = 0.0,
            liftCapacityKgS = 0.0,
            circumferenceM = 0.0,
            inspectCount = 0,
            validCount = 0,
            invalidCount = 0,
            capacityTotal = 0.0,
            capacityAverage = 0.0,
            breezeCount = 0,
            gentleCount = 0,
            strongCount = 0,
            galeCount = 0,
        )
    }
}

// 报告转统计：计数由宿主带入；valid 只认 OK 码；平均产能在有效车次为零时回退 0.0，避免除零
internal fun FanReport.toStats(
    inspectCount: Int,
    validCount: Int,
    invalidCount: Int,
    capacityTotal: Double,
    breezeCount: Int,
    gentleCount: Int,
    strongCount: Int,
    galeCount: Int,
): WindfanformStats = WindfanformStats(
    valid = valid,
    errorLabel = error.label,
    gradeLabel = grade.label,
    tipSpeed = tipSpeed,
    windSpeed = windSpeed,
    airflowM3s = airflowM3s,
    liftCapacityKgS = liftCapacityKgS,
    circumferenceM = circumferenceM,
    inspectCount = inspectCount,
    validCount = validCount,
    invalidCount = invalidCount,
    capacityTotal = capacityTotal,
    capacityAverage = if (validCount > 0) capacityTotal / validCount else 0.0,
    breezeCount = breezeCount,
    gentleCount = gentleCount,
    strongCount = strongCount,
    galeCount = galeCount,
)
