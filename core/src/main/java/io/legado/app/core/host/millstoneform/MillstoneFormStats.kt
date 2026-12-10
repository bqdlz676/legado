package io.legado.app.core.host.millstoneform

/**
 * 形制统计聚合：把多次评估结果汇总成均值、极值、成功率与档位分布。
 *
 * 聚合只吃 Host 产出的 FormResult，不重复做边界判定；失败结果计入 errorCount，
 * 不参与均值与极值，避免一条越界值把均值带偏。空集合时所有汇总字段给出确定性初值，
 * 不抛异常、不留 null。
 */
data class FormStats(
    val total: Int,
    val success: Int,
    val errorCount: Int,
    val successRate: Double,
    val avgAreaCm2: Double,
    val avgVolumeCm3: Double,
    val avgPowderKgPerHour: Double,
    val avgGrooveCount: Double,
    val maxPowderKgPerHour: Double,
    val minPowderKgPerHour: Double,
    val bandCounts: Map<String, Int>
)

/** 流式聚合器：逐条 add，随时 summarize；内部状态只在本类内可变。 */
class FormStatsAggregator {

    private var total = 0
    private var success = 0
    private var areaSum = 0.0
    private var volumeSum = 0.0
    private var powderSum = 0.0
    private var grooveSum = 0.0
    private var powderMax = Double.NEGATIVE_INFINITY
    private var powderMin = Double.POSITIVE_INFINITY
    private val bandCounts = mutableMapOf<String, Int>()

    /** 并入一条评估结果；失败结果只计数，不进累计与极值。 */
    fun add(result: FormResult) {
        total += 1
        val measure = result.measure
        if (result.code == FormError.OK && measure != null) {
            success += 1
            areaSum += measure.turnAreaCm2
            volumeSum += measure.grooveVolumeCm3
            powderSum += measure.powderKgPerHour
            grooveSum += measure.grooveCount
            powderMax = maxOf(powderMax, measure.powderKgPerHour)
            powderMin = minOf(powderMin, measure.powderKgPerHour)
            val band = FormSizeBand.bandOf(result.input.diameterCm)?.label ?: "未知档"
            bandCounts[band] = (bandCounts[band] ?: 0) + 1
        }
    }

    /** 批量并入，等价于逐条 add；保留批量入口便于一次喂入一批历史评估。 */
    fun addAll(results: List<FormResult>) {
        results.forEach { add(it) }
    }

    /**
     * 汇总当前状态。
     * 成功数为 0 时均值与极值归零（而不是返回 NaN），调用方靠 success 字段区分是否有真实样本。
     */
    fun summarize(): FormStats {
        val error = total - success
        val rate = if (total == 0) 0.0 else success.toDouble() / total
        if (success == 0) {
            return FormStats(
                total = total,
                success = 0,
                errorCount = error,
                successRate = rate,
                avgAreaCm2 = 0.0,
                avgVolumeCm3 = 0.0,
                avgPowderKgPerHour = 0.0,
                avgGrooveCount = 0.0,
                maxPowderKgPerHour = 0.0,
                minPowderKgPerHour = 0.0,
                bandCounts = emptyMap()
            )
        }
        return FormStats(
            total = total,
            success = success,
            errorCount = error,
            successRate = rate,
            avgAreaCm2 = areaSum / success,
            avgVolumeCm3 = volumeSum / success,
            avgPowderKgPerHour = powderSum / success,
            avgGrooveCount = grooveSum / success,
            maxPowderKgPerHour = powderMax,
            minPowderKgPerHour = powderMin,
            bandCounts = bandCounts.toMap()
        )
    }

    /** 当前成功样本数，供上层判断聚合是否可用于均值口径。 */
    fun successCount(): Int = success

    /** 指定档位命中条数；未命中返回 0。 */
    fun countOfBand(band: FormSizeBand): Int = bandCounts[band.label] ?: 0
}
