package io.legado.app.core.host.weighbeamstep

/**
 * 权衡阶批量统计（step 包统计层）。
 * 非法分度不计入最精/最粗/中位；阶计数五档固定，缺档记 0。
 */

/**
 * @param total 输入条数。
 * @param validCount 可落阶条数。
 * @param levelCounts 五阶计数，下标对应 STEP_LEVEL_* 阶号。
 * @param finestG 有效样本最小分度（最精）；无有效样本记 0。
 * @param coarsestG 有效样本最大分度（最粗）；无有效样本记 0。
 * @param medianG 有效样本分度中位值；无有效样本记 0。
 * @param dominantLevel 占比最高的阶号；并列时取阶号小者（偏粗）；无样本记 -1。
 */
data class WeighBeamStepStats(
    val total: Int,
    val validCount: Int,
    val levelCounts: List<Int>,
    val finestG: Double,
    val coarsestG: Double,
    val medianG: Double,
    val dominantLevel: Int,
) {

    companion object {
        /** 空表兜底：五档全零，主流程不做除零。 */
        val EMPTY = WeighBeamStepStats(
            total = 0,
            validCount = 0,
            levelCounts = List(5) { 0 },
            finestG = 0.0,
            coarsestG = 0.0,
            medianG = 0.0,
            dominantLevel = -1,
        )
    }
}

/** 统计落阶列表；空表返回 EMPTY，单条样本中位即其本身。 */
fun summarizeStep(models: List<WeighBeamStepModel>): WeighBeamStepStats {
    if (models.isEmpty()) {
        return WeighBeamStepStats.EMPTY
    }
    val valid = models.filter { it.isValid }
    val counts = List(5) { level -> valid.count { it.level == level } }
    if (valid.isEmpty()) {
        return WeighBeamStepStats(
            total = models.size,
            validCount = 0,
            levelCounts = counts,
            finestG = 0.0,
            coarsestG = 0.0,
            medianG = 0.0,
            dominantLevel = -1,
        )
    }
    val resolutions = valid.map { it.resolutionG }.sorted()
    val median = resolutions[resolutions.size / 2]
    val dominant = counts.indices.maxByOrNull { counts[it] } ?: -1
    return WeighBeamStepStats(
        total = models.size,
        validCount = valid.size,
        levelCounts = counts,
        finestG = resolutions.first(),
        coarsestG = resolutions.last(),
        medianG = median,
        dominantLevel = dominant,
    )
}

/** 取某一阶的全部样本；无则空表，便于分层复核边界归属。 */
fun byLevel(models: List<WeighBeamStepModel>, level: Int): List<WeighBeamStepModel> {
    return models.filter { it.level == level }
}

/** 有效样本分度值列表，已按从小到大排序；空表返回空表。 */
fun validResolutions(models: List<WeighBeamStepModel>): List<Double> {
    return models.filter { it.isValid }.map { it.resolutionG }.sorted()
}

/** 占比最高阶的阶名；无有效样本返回“非法”。并列取阶号小者，与统计层口径一致。 */
fun dominantName(models: List<WeighBeamStepModel>): String {
    val stats = summarizeStep(models)
    if (stats.validCount == 0) {
        return WeighBeamStepModel.levelNameOf(-1)
    }
    return WeighBeamStepModel.levelNameOf(stats.dominantLevel)
}

/**
 * 最粗与最精分度之比：比值越大精度跨度越大。
 * 无有效样本或最粗为 0 时记 1，避免除零。
 */
fun precisionSpreadRatio(models: List<WeighBeamStepModel>): Double {
    val valid = validResolutions(models)
    if (valid.size <= 1) {
        return 1.0
    }
    val coarsest = valid.last()
    val finest = valid.first()
    return if (finest > 0.0) coarsest / finest else 1.0
}

/** 阶名到条数的计数，便于按中文阶名直接出报表。 */
fun nameBreakdown(models: List<WeighBeamStepModel>): Map<String, Int> {
    return models.filter { it.isValid }
        .groupingBy { it.levelName }
        .eachCount()
}

/** 指定阶号的样本条数；阶号越界记 0，便于分层复核。 */
fun countAtLevel(models: List<WeighBeamStepModel>, level: Int): Int {
    return models.count { it.level == level }
}

/** 最精样本（分度最小）；无有效样本返回 null。 */
fun finestModel(models: List<WeighBeamStepModel>): WeighBeamStepModel? {
    return models.filter { it.isValid }.minByOrNull { it.resolutionG }
}

/** 最粗样本（分度最大）；无有效样本返回 null。 */
fun coarsestModel(models: List<WeighBeamStepModel>): WeighBeamStepModel? {
    return models.filter { it.isValid }.maxByOrNull { it.resolutionG }
}

/** 有效样本分度中位值；空表或单条按现有口径返回，不做额外除法。 */
fun medianResolution(models: List<WeighBeamStepModel>): Double {
    val valid = validResolutions(models)
    if (valid.isEmpty()) {
        return 0.0
    }
    return valid[valid.size / 2]
}

/** 非法样本子表；落码排查时直接取用，不重复过滤。 */
fun invalidModels(models: List<WeighBeamStepModel>): List<WeighBeamStepModel> {
    return models.filter { !it.isValid }
}

/** 有效样本阶号列表；保持原顺序，便于与原始分度逐条对照。 */
fun validLevels(models: List<WeighBeamStepModel>): List<Int> {
    return models.filter { it.isValid }.map { it.level }
}
