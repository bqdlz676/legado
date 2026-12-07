package io.legado.app.core.host.ocarinaform

/** 形制批量汇总：只统计合法结果的数值，非法结果单独按错误码计票。 */
data class FormSummary(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgFreqHz: Double,
    val minFreqHz: Double,
    val maxFreqHz: Double,
    val totalClayGrams: Double,
    val holeHistogram: Map<Int, Int>,
    val errorTally: Map<FormErrorCode, Int>
)

/**
 * 形制统计主机。
 * 为什么单独成层：Host 只算单件，批量分布与用料汇总属于二次加工，
 * 分开后单件口径不被批量分支污染，也便于测试分别断言。
 */
class OcarinaFormStats {

    /**
     * 汇总入口。空列表返回全零汇总，不除零、不抛异常；
     * 适用条件：上层可能传入尚未加载完成的空批次。
     */
    fun summarize(results: List<FormResult>): FormSummary {
        val valid = results.filter { it.ok }
        val invalid = results.filter { !it.ok }
        val freqs = valid.map { it.baseFreqHz }
        val masses = valid.map { it.clayMassGrams }
        val histogram = holeHistogram(valid.map { it.feasibleHoleCount })
        val tally = errorTally(invalid.map { it.code })
        return FormSummary(
            total = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            avgFreqHz = average(freqs),
            minFreqHz = minimum(freqs),
            maxFreqHz = maximum(freqs),
            totalClayGrams = masses.sum(),
            holeHistogram = histogram,
            errorTally = tally
        )
    }

    /** 合法件占比：分母为零时返回零，避免空批次出现 NaN。 */
    fun validFraction(summary: FormSummary): Double {
        if (summary.total <= 0) {
            return 0.0
        }
        return summary.validCount.toDouble() / summary.total.toDouble()
    }

    /**
     * 单孔均摊用料：泥量除以孔数。
     * 适用条件：只在合法且孔数大于零时调用；孔数为零返回零，不做除零。
     */
    fun clayPerHole(result: FormResult): Double {
        if (!result.ok || result.feasibleHoleCount <= 0) {
            return 0.0
        }
        return result.clayMassGrams / result.feasibleHoleCount.toDouble()
    }

    /** 音孔数直方图：键覆盖 0..MAX_HOLES，缺档补零，便于上层固定渲染。 */
    private fun holeHistogram(holeCounts: List<Int>): Map<Int, Int> {
        val bucket = HashMap<Int, Int>()
        for (k in 0..FormBounds.MAX_HOLES) {
            bucket[k] = 0
        }
        for (count in holeCounts) {
            val key = if (count < 0) 0 else if (count > FormBounds.MAX_HOLES) FormBounds.MAX_HOLES else count
            bucket[key] = (bucket[key] ?: 0) + 1
        }
        return bucket.toMap()
    }

    /** 错误码计票：未出现的码不建键，上层按缺省零处理。 */
    private fun errorTally(codes: List<FormErrorCode>): Map<FormErrorCode, Int> {
        val tally = HashMap<FormErrorCode, Int>()
        for (code in codes) {
            tally[code] = (tally[code] ?: 0) + 1
        }
        return tally.toMap()
    }

    /** 平均值：空序列返回零。 */
    private fun average(values: List<Double>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        return values.sum() / values.size.toDouble()
    }

    /** 最小值：空序列返回零。 */
    private fun minimum(values: List<Double>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        return values.minOrNull() ?: 0.0
    }

    /** 最大值：空序列返回零。 */
    private fun maximum(values: List<Double>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        return values.maxOrNull() ?: 0.0
    }
}
