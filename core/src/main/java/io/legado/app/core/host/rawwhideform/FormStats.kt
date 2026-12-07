package io.legado.app.core.host.rawwhideform

// Stats 层：只对 Host 产出的 FormModel 列表做汇总，不重新折算。
// 所有均值都先判空列表再除，避免除零；残缺样本不计入均值，只计留档数。

/** 一批皮张的汇总结果；计数与均值都落确定数值，空批返回零值对象。 */
data class FormSummary(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val validRatio: Double,
    val avgNetKg: Double,
    val avgYield: Double,
    val avgPenetrationMm: Double,
    val maxFinishedKg: Double,
    val thinCount: Int,
    val midCount: Int,
    val thickCount: Int,
    val dryCount: Int,
    val moistCount: Int,
    val wetCount: Int
)

/** 汇总器；无状态，可重复调用。 */
class FormStats {

    private val host = FormHost()

    /** 空批汇总：全部落零，比例为 0，保证调用方拿到确定对象而非 null。 */
    fun empty(): FormSummary = FormSummary(0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0, 0, 0, 0, 0)

    /**
     * 汇总一批样本。
     * 均值口径：只统计 usable 样本；分子为零时均值回落 0，不出现 NaN。
     * 分档计数同时覆盖残缺样本归入的“残 / 存疑”档，保证总数对得上。
     */
    fun summarize(models: List<FormModel>): FormSummary {
        if (models.isEmpty()) return empty()
        val valid = host.validOnly(models)
        val invalid = host.invalidOnly(models)
        val validRatio = if (models.isEmpty()) 0.0 else valid.size.toDouble() / models.size
        val avgNet = average(valid.map { it.netWeightKg })
        val avgYield = average(valid.map { it.yieldRatio })
        val avgPen = average(valid.map { it.penetrationDepthMm })
        val maxFinished = valid.maxByOrNull { it.finishedEstimateKg }?.finishedEstimateKg ?: 0.0
        val thin = models.count { host.thicknessBand(it) == "薄" }
        val mid = models.count { host.thicknessBand(it) == "中" }
        val thick = models.count { host.thicknessBand(it) == "厚" }
        val dry = models.count { host.moistureBand(it) == "偏干" }
        val moist = models.count { host.moistureBand(it) == "适中" }
        val wet = models.count { host.moistureBand(it) == "偏湿" }
        return FormSummary(
            models.size,
            valid.size,
            invalid.size,
            validRatio,
            avgNet,
            avgYield,
            avgPen,
            maxFinished,
            thin,
            mid,
            thick,
            dry,
            moist,
            wet
        )
    }

    /** 成革率分档计数：低 / 平 / 高三档，残缺样本不计档。 */
    fun yieldBandTally(models: List<FormModel>): Map<String, Int> {
        val low = models.count { host.yieldBand(it) == "低" }
        val mid = models.count { host.yieldBand(it) == "平" }
        val high = models.count { host.yieldBand(it) == "高" }
        return mapOf("低" to low, "平" to mid, "高" to high)
    }

    /** 错误码分布：按码归组计数，便于复盘哪一类皮态最常出界。 */
    fun errorTally(models: List<FormModel>): Map<FormCode, Int> {
        val tally = mutableMapOf<FormCode, Int>()
        models.filter { !it.usable }.forEach { m ->
            tally[m.code] = (tally[m.code] ?: 0) + 1
        }
        return tally
    }

    /** 成革量前十：只取可用样本，降序截取；不足十条时按实际数量返回。 */
    fun topFinished(models: List<FormModel>, limit: Int): List<FormModel> {
        val safeLimit = if (limit < 0) 0 else limit
        return host.finishedDescending(host.validOnly(models)).take(safeLimit)
    }

    /** 残缺样本中按错误码挑代表：每种码取第一条，供留档抽查。 */
    fun representativesByCode(models: List<FormModel>): List<FormModel> {
        val seen = mutableSetOf<FormCode>()
        val out = mutableListOf<FormModel>()
        models.filter { !it.usable }.forEach { m ->
            if (seen.add(m.code)) out.add(m)
        }
        return out
    }

    /** 均值工具：空列表回落 0.0；逐项再判有限，避免单个 NaN 污染整批均值。 */
    private fun average(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val finite = values.filter { it.isFinite() }
        if (finite.isEmpty()) return 0.0
        return finite.sum() / finite.size
    }

    /** 可用样本净重合计：用于整批出革量对照；空批为零。 */
    fun totalNetKg(models: List<FormModel>): Double =
        host.validOnly(models).sumOf { it.netWeightKg }

    /** 可用样本成革量合计：与净重 × 平均成革率交叉核对用。 */
    fun totalFinishedKg(models: List<FormModel>): Double =
        host.validOnly(models).sumOf { it.finishedEstimateKg }
}
