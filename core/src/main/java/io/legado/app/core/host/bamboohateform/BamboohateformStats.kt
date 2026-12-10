package io.legado.app.core.host.bamboohateform

/**
 * 形制结果汇总 Stats：对一批 [FormResult] 做计数与均值/极值统计。
 * 设计要点：空集合或全非法时所有聚合值退回 0.0，不抛空指针；
 * 均值只在合法条目上计算，避免非法条目的 0 稀释真实均值。
 */

/** 汇总产物：计数、合法条目的面积/用料均值与极值，字段全为确定数值，无 null。 */
data class FormStatsResult(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val averageArea: Double,
    val maxArea: Double,
    val minArea: Double,
    val averageStripLength: Double,
    val averageSlant: Double,
    val maxShieldRadius: Double,
    val validRatio: Double
)

/** 分档计数产物：大/中/小三档各多少顶，附合法样本的笠骨平均数。 */
data class FormSizeBreakdown(
    val large: Int,
    val medium: Int,
    val small: Int,
    val averageRibs: Int
)

class BamboohateformStats {

    /** 分档归集：复用 Host 的分档口径，不在此另立阈值，避免两套档位漂移。 */
    fun breakdownBySize(results: List<FormResult>, host: BamboohateformHost): FormSizeBreakdown {
        var large = 0
        var medium = 0
        var small = 0
        var ribSum = 0
        var valid = 0
        for (r in results) {
            when (host.sizeClass(r)) {
                FormSizeClass.LARGE -> large += 1
                FormSizeClass.MEDIUM -> medium += 1
                FormSizeClass.SMALL -> small += 1
            }
            if (r.ok) {
                ribSum += r.ribs
                valid += 1
            }
        }
        val averageRibs = if (valid == 0) 0 else ribSum / valid
        return FormSizeBreakdown(large = large, medium = medium, small = small, averageRibs = averageRibs)
    }

    /** 合法样本面积中位数：偶数个取中间两值均值，供剔除极端大笠后看常规水平。 */
    fun medianArea(results: List<FormResult>): Double {
        val areas = results.filter { it.ok }.map { it.arcArea }.sorted()
        if (areas.isEmpty()) {
            return 0.0
        }
        val mid = areas.size / 2
        return if (areas.size % 2 == 1) {
            areas[mid]
        } else {
            (areas[mid - 1] + areas[mid]) / 2.0
        }
    }


    /** 逐条归集：保持入参顺序，非法条目只计数、不进聚合。 */
    fun summarize(results: List<FormResult>): FormStatsResult {
        val valid = results.filter { it.ok }
        val total = results.size
        val validCount = valid.size
        val invalidCount = total - validCount

        if (validCount == 0) {
            // 空态/全非法兜底：比值与极值都给 0.0，调用方拿到确定对象即可继续渲染。
            return FormStatsResult(
                total = total,
                validCount = 0,
                invalidCount = invalidCount,
                averageArea = 0.0,
                maxArea = 0.0,
                minArea = 0.0,
                averageStripLength = 0.0,
                averageSlant = 0.0,
                maxShieldRadius = 0.0,
                validRatio = 0.0
            )
        }

        val areas = valid.map { it.arcArea }
        val strips = valid.map { it.stripLength }
        val slants = valid.map { it.slantLength }
        val radii = valid.map { it.shieldRadius }

        val averageArea = areas.sum() / validCount
        val averageStrip = strips.sum() / validCount
        val averageSlant = slants.sum() / validCount
        val ratio = validCount.toDouble() / total

        return FormStatsResult(
            total = total,
            validCount = validCount,
            invalidCount = invalidCount,
            averageArea = averageArea,
            maxArea = areas.maxOrNull() ?: 0.0,
            minArea = areas.minOrNull() ?: 0.0,
            averageStripLength = averageStrip,
            averageSlant = averageSlant,
            maxShieldRadius = radii.maxOrNull() ?: 0.0,
            validRatio = ratio
        )
    }

    /** 单骨承托面积：面积除以骨数，值越大骨架越疏；非法或骨数非正退回 0。 */
    fun areaPerRib(result: FormResult): Double {
        if (!isValid(result) || result.ribs <= 0) {
            return 0.0
        }
        return result.arcArea / result.ribs
    }

    /** 单条结果是否计入合法样本：抽出成方法，供测试与后续扩展统一口径。 */
    fun isValid(result: FormResult): Boolean {
        return result.ok && result.arcArea > 0.0
    }

    /** 合法样本的用料折算系数（篾总长/面积）：用于比较不同笠面的用料疏密，全非法时退回 0。 */
    fun materialDensity(result: FormResult): Double {
        if (!isValid(result) || result.arcArea <= 0.0) {
            return 0.0
        }
        return result.stripLength / result.arcArea
    }
}
