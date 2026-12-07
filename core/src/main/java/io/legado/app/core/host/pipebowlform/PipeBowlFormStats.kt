package io.legado.app.core.host.pipebowlform

/**
 * 形制批次统计：只汇总 Host 产出的结果对象，不重复计算几何。
 * 为什么统计层独立：Host 面向单件，Stats 面向批次；解耦后批次口径调整不影响单件流程。
 */
data class FormStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val totalBowlVolumeMl: Double,
    val averageBowlVolumeMl: Double,
    val minBowlVolumeMl: Double,
    val maxBowlVolumeMl: Double,
    val totalTobaccoGrams: Double,
    val averageTobaccoGrams: Double,
    val averageDepthRatio: Double,
    val diameterSmall: Int,
    val diameterMedium: Int,
    val diameterLarge: Int,
    val volumeSmall: Int,
    val volumeMedium: Int,
    val volumeLarge: Int,
    val errorCodeTally: Map<Int, Int>,
)

class PipeBowlFormStats {

    /** 小钵内径上限（mm）：区间 8–20；中钵 20–30；大钵 30–40。分档仅作批次归类注记。 */
    private val smallMaxMm = 20.0
    private val mediumMaxMm = 30.0

    /** 小钵容积上限（mL）：8–12 为小钵腔；12–22 为中钵腔；22 以上为大钵腔。 */
    private val volumeSmallMaxMl = 12.0
    private val volumeMediumMaxMl = 22.0

    /**
     * 汇总一批结果。
     * 适用条件：results 来自同一 Host；空批返回全零确定对象，不抛异常。
     */
    fun summarize(results: List<FormResult>, inputs: List<FormInput>): FormStats {
        val valid = results.filter { it.ok }
        val invalid = results.filter { !it.ok }
        val totalBowl = valid.sumOf { it.bowlVolumeMl }
        val totalGrams = valid.sumOf { it.tobaccoGrams }
        // 均值除零保护：空批回退 0.0，避免 0/0 得到 NaN 污染统计。
        val average = if (valid.isEmpty()) 0.0 else totalBowl / valid.size
        val averageGrams = if (valid.isEmpty()) 0.0 else totalGrams / valid.size
        val averageRatio = if (valid.isEmpty()) 0.0 else valid.sumOf { it.depthRatio } / valid.size
        val minBowl = valid.minOfOrNull { it.bowlVolumeMl } ?: 0.0
        val maxBowl = valid.maxOfOrNull { it.bowlVolumeMl } ?: 0.0
        // 内径分档只统计成功条目：失败条目内径未被采信，归入档会污染批次分布。
        var small = 0
        var medium = 0
        var large = 0
        valid.forEachIndexed { index, entry ->
            val diameter = inputs.getOrNull(index)?.bowlInnerDiameterMm ?: 0.0
            when {
                diameter <= smallMaxMm -> small += 1
                diameter <= mediumMaxMm -> medium += 1
                else -> large += 1
            }
        }
        // 容积分档：按成功条目钵容积归类，反映批次腔体大小分布。
        var vSmall = 0
        var vMedium = 0
        var vLarge = 0
        valid.forEach { entry ->
            when {
                entry.bowlVolumeMl <= volumeSmallMaxMl -> vSmall += 1
                entry.bowlVolumeMl <= volumeMediumMaxMl -> vMedium += 1
                else -> vLarge += 1
            }
        }
        // 错误码台账：按码聚合计数，便于排查是哪一类越界占比最高。
        val tally = invalid.groupingBy { it.errorCode }.eachCount()
        return FormStats(
            total = results.size,
            valid = valid.size,
            invalid = invalid.size,
            totalBowlVolumeMl = totalBowl,
            averageBowlVolumeMl = average,
            minBowlVolumeMl = minBowl,
            maxBowlVolumeMl = maxBowl,
            totalTobaccoGrams = totalGrams,
            averageTobaccoGrams = averageGrams,
            averageDepthRatio = averageRatio,
            diameterSmall = small,
            diameterMedium = medium,
            diameterLarge = large,
            volumeSmall = vSmall,
            volumeMedium = vMedium,
            volumeLarge = vLarge,
            errorCodeTally = tally,
        )
    }

    /** 有效条目耗丝均值：空批回退 0.0，避免除零。 */
    fun averageTobaccoGrams(stats: FormStats): Double {
        if (stats.valid == 0) return 0.0
        return stats.totalTobaccoGrams / stats.valid
    }

    /** 成功率：0.0–1.0 之间；空批按 0.0 计，调用方需自行区分空批与全败。 */
    fun validRatio(stats: FormStats): Double {
        if (stats.total == 0) return 0.0
        return stats.valid.toDouble() / stats.total
    }

    /** 某错误码占拒收条目比例：无拒收回退 0.0，用于定位主要越界类型。 */
    fun invalidCodeRatio(stats: FormStats, code: Int): Double {
        if (stats.invalid == 0) return 0.0
        val count = stats.errorCodeTally[code] ?: 0
        return count.toDouble() / stats.invalid
    }

    /** 批次腔体跨度：最大钵容减最小钵容；空批或单件回退 0.0。 */
    fun volumeSpread(stats: FormStats): Double {
        if (stats.valid <= 1) return 0.0
        return stats.maxBowlVolumeMl - stats.minBowlVolumeMl
    }
}
