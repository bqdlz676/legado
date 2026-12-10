package io.legado.app.core.host.brocadeform

/**
 * 锦幅批次统计。
 *
 * 为什么统计层独立成文件：Host 只算单条折算，Stats 负责整批汇总；
 * 拆开后批量脚本可以只取汇总量，不必把每条模型都带回上层。
 * 空批次一律返回零值外壳，不抛异常、不放 null。
 */

/** 批次汇总量；空批次各量为 0，count = 0 */
data class FormStats(
    val count: Int,
    val totalArea: Double,
    val avgArea: Double,
    val minArea: Double,
    val maxArea: Double,
    val totalWefts: Double,
    val avgWefts: Double,
    val totalWarpLength: Double,
    val avgWarpLength: Double,
    val avgDensity: Double,
    val avgWarpDensity: Double,
    val lowDensityCount: Int,
    val midDensityCount: Int,
    val highDensityCount: Int
)

class BrocadeFormStats {

    /**
     * 汇总一批已折算模型。
     * 密度分档沿用车间粗分：<10 根/cm 为疏、10–30 为常、>30 为密；
     * 分档只做计数参考，不参与折算。
     */
    fun summarize(forms: List<BrocadeFormModel>): FormStats {
        if (forms.isEmpty()) {
            return emptyStats()
        }
        var totalArea = 0.0
        var totalWefts = 0.0
        var totalWarpLength = 0.0
        var totalDensity = 0.0
        var totalWarpDensity = 0.0
        var minArea = Double.POSITIVE_INFINITY
        var maxArea = Double.NEGATIVE_INFINITY
        var low = 0
        var mid = 0
        var high = 0

        for (form in forms) {
            totalArea += form.areaCm2
            totalWefts += form.totalWefts
            totalWarpLength += form.warpLengthCm
            totalDensity += form.density
            totalWarpDensity += form.warpDensity
            if (form.areaCm2 < minArea) minArea = form.areaCm2
            if (form.areaCm2 > maxArea) maxArea = form.areaCm2
            when {
                form.density < DENSITY_LOW_MAX -> low += 1
                form.density <= DENSITY_MID_MAX -> mid += 1
                else -> high += 1
            }
        }

        val n = forms.size.toDouble()
        return FormStats(
            count = forms.size,
            totalArea = totalArea,
            avgArea = totalArea / n,
            minArea = minArea,
            maxArea = maxArea,
            totalWefts = totalWefts,
            avgWefts = totalWefts / n,
            totalWarpLength = totalWarpLength,
            avgWarpLength = totalWarpLength / n,
            avgDensity = totalDensity / n,
            avgWarpDensity = totalWarpDensity / n,
            lowDensityCount = low,
            midDensityCount = mid,
            highDensityCount = high
        )
    }

    /** 从一批折算外壳里只取通过（code = OK）的模型再汇总；失败条目不污染均值 */
    fun summarizeOutcomes(outcomes: List<FormOutcome>): FormStats {
        val okModels = outcomes.mapNotNull { outcome ->
            if (outcome.code == FormCode.OK) outcome.model else null
        }
        return summarize(okModels)
    }

    /** 面积最大的一条；空批次返回 [FORM_EMPTY_MODEL] */
    fun heaviestByArea(forms: List<BrocadeFormModel>): BrocadeFormModel {
        if (forms.isEmpty()) return FORM_EMPTY_MODEL
        return forms.maxByOrNull { it.areaCm2 } ?: FORM_EMPTY_MODEL
    }

    /** 经线总长最长的一条；空批次返回 [FORM_EMPTY_MODEL] */
    fun longestWarpLine(forms: List<BrocadeFormModel>): BrocadeFormModel {
        if (forms.isEmpty()) return FORM_EMPTY_MODEL
        return forms.maxByOrNull { it.warpLengthCm } ?: FORM_EMPTY_MODEL
    }

    /** 批次平均每平方厘米投纬根数；空批次记 0 */
    fun averageWeftsPerArea(forms: List<BrocadeFormModel>): Double {
        if (forms.isEmpty()) return 0.0
        val stats = summarize(forms)
        return if (stats.totalArea > 0.0) stats.totalWefts / stats.totalArea else 0.0
    }

    /** 批次经线利用率参考：经线总长 / 面积；面积为 0 时记 0 */
    fun warpLengthPerArea(forms: List<BrocadeFormModel>): Double {
        if (forms.isEmpty()) return 0.0
        val stats = summarize(forms)
        return if (stats.totalArea > 0.0) stats.totalWarpLength / stats.totalArea else 0.0
    }

    /** 批次经线总数：各幅经线数求和，供排料参考 */
    fun totalWarpEnds(forms: List<BrocadeFormModel>): Long =
        forms.sumOf { it.warpEnds }

    /** 面积最大与最小之比；空批次或最小面积为 0 记 0，避免除零 */
    fun areaSpread(forms: List<BrocadeFormModel>): Double {
        if (forms.isEmpty()) return 0.0
        val stats = summarize(forms)
        return if (stats.minArea > 0.0) stats.maxArea / stats.minArea else 0.0
    }

    /** 批次纬密极差（最大减最小）；空批次记 0 */
    fun densityRange(forms: List<BrocadeFormModel>): Double {
        if (forms.isEmpty()) return 0.0
        return forms.maxOf { it.density } - forms.minOf { it.density }
    }

    /** 批次中折算有效的幅数；空批次记 0 */
    fun validFormCount(forms: List<BrocadeFormModel>): Int =
        forms.count { it.isValid() }

    private fun emptyStats(): FormStats = FormStats(
        count = 0,
        totalArea = 0.0,
        avgArea = 0.0,
        minArea = 0.0,
        maxArea = 0.0,
        totalWefts = 0.0,
        avgWefts = 0.0,
        totalWarpLength = 0.0,
        avgWarpLength = 0.0,
        avgDensity = 0.0,
        avgWarpDensity = 0.0,
        lowDensityCount = 0,
        midDensityCount = 0,
        highDensityCount = 0
    )
}
