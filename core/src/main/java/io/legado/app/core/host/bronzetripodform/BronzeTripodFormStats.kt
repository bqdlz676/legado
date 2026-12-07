package io.legado.app.core.host.bronzetripodform

/**
 * 鼎形器批量注记统计（form 包统计层）。
 * 只统计 isValid 的样本参与均值与余量合格率；坏样本单独按错误码计数，不混入均值。
 */

/**
 * @param total 输入总条数。
 * @param validCount 有效器形条数。
 * @param invalidCount 落错误码条数。
 * @param avgVolumeMm3 有效样本平均容积（立方毫米）；无有效样本时为 0。
 * @param volumeRangeMm3 有效样本容积极差（最大减最小）；不足两条时为 0。
 * @param avgCenterGravityMm 有效样本平均重心高度（毫米）。
 * @param marginPassRate 有效样本中承重余量非负的比例，0..1。
 * @param maxVolumeMm3 有效样本最大容积；无有效样本时为 0。
 * @param codeBreakdown 错误码到条数的计数，成功码也计入。
 */
data class BronzeTripodFormStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgVolumeMm3: Double,
    val volumeRangeMm3: Double,
    val avgCenterGravityMm: Double,
    val marginPassRate: Double,
    val maxVolumeMm3: Double,
    val codeBreakdown: Map<Int, Int>,
) {

    companion object {

        /** 空列表兜底：全零统计，避免上层拿到 null 或除零。 */
        val EMPTY = BronzeTripodFormStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            avgVolumeMm3 = 0.0,
            volumeRangeMm3 = 0.0,
            avgCenterGravityMm = 0.0,
            marginPassRate = 0.0,
            maxVolumeMm3 = 0.0,
            codeBreakdown = emptyMap(),
        )
    }
}

/** 统计器形列表。空表直接返回 EMPTY；单条样本极差记 0，不做除一以外的除法。 */
fun summarizeForm(models: List<BronzeTripodFormModel>): BronzeTripodFormStats {
    if (models.isEmpty()) {
        return BronzeTripodFormStats.EMPTY
    }
    val valid = models.filter { it.isValid }
    val breakdown = models.groupingBy { it.code }.eachCount()
    if (valid.isEmpty()) {
        return BronzeTripodFormStats(
            total = models.size,
            validCount = 0,
            invalidCount = models.size,
            avgVolumeMm3 = 0.0,
            volumeRangeMm3 = 0.0,
            avgCenterGravityMm = 0.0,
            marginPassRate = 0.0,
            maxVolumeMm3 = 0.0,
            codeBreakdown = breakdown,
        )
    }
    val volumes = valid.map { it.volumeMm3 }
    val centers = valid.map { it.centerGravityMm }
    val passCount = valid.count { it.loadMarginKg >= 0.0 }
    val avgVolume = volumes.average()
    val avgCenter = centers.average()
    val range = if (volumes.size == 1) 0.0 else volumes.max() - volumes.min()
    return BronzeTripodFormStats(
        total = models.size,
        validCount = valid.size,
        invalidCount = models.size - valid.size,
        avgVolumeMm3 = avgVolume,
        volumeRangeMm3 = range,
        avgCenterGravityMm = avgCenter,
        marginPassRate = passCount.toDouble() / valid.size,
        maxVolumeMm3 = volumes.max(),
        codeBreakdown = breakdown,
    )
}

/** 取容积最大的有效样本；无有效样本返回 null 由调用方判空，统计主流程不依赖它。 */
fun pickLargestVolume(models: List<BronzeTripodFormModel>): BronzeTripodFormModel? {
    return models.filter { it.isValid }.maxByOrNull { it.volumeMm3 }
}

/** 重心高度极差（毫米）：有效样本最高重心减最低重心；不足两条记 0。 */
fun centerSpread(models: List<BronzeTripodFormModel>): Double {
    val centers = models.filter { it.isValid }.map { it.centerGravityMm }
    if (centers.size <= 1) {
        return 0.0
    }
    return centers.max() - centers.min()
}

/** 承重余量最低的有效样本；余量为负即偏危，便于优先复核。无有效样本返回 null。 */
fun worstMargin(models: List<BronzeTripodFormModel>): BronzeTripodFormModel? {
    return models.filter { it.isValid }.minByOrNull { it.loadMarginKg }
}

/**
 * 形制合格率：余量非负且重心落在器高之内的有效样本占比。
 * 两条任一不满足都算不合格；空表记 0，不做除零。
 */
fun qualifiedRatio(models: List<BronzeTripodFormModel>): Double {
    val valid = models.filter { it.isValid }
    if (valid.isEmpty()) {
        return 0.0
    }
    val qualified = valid.count { it.loadMarginKg >= 0.0 && it.centerGravityMm in 0.0..it.heightMm }
    return qualified.toDouble() / valid.size
}

/** 按错误码分组计数的便捷封装；成功码也在表内，便于一张表看全量落码分布。 */
fun countByCode(models: List<BronzeTripodFormModel>): Map<Int, Int> {
    return models.groupingBy { it.code }.eachCount()
}

/** 有效样本子表：后续均值、排序只从这里取，避免坏值混入。 */
fun validModels(models: List<BronzeTripodFormModel>): List<BronzeTripodFormModel> {
    return models.filter { it.isValid }
}

/** 坏样本子表：按错误码排查时直接取用，不重复过滤。 */
fun invalidModels(models: List<BronzeTripodFormModel>): List<BronzeTripodFormModel> {
    return models.filter { !it.isValid }
}

/** 有效样本平均承重余量（千克）；无有效样本记 0。 */
fun averageMargin(models: List<BronzeTripodFormModel>): Double {
    val valid = validModels(models)
    if (valid.isEmpty()) {
        return 0.0
    }
    return valid.map { it.loadMarginKg }.average()
}
