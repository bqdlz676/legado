package io.legado.app.core.host.indigovatform

/**
 * 形制批量汇总：一组缸形制结果的均值、极值与成败计数。
 * 空列表返回全零统计，不抛异常；越界结果计入错误数但不参与均值，避免零值拉低口径。
 */

/** 汇总结果：全部字段恒有确定值，上层直接渲染不需要判空 */
data class VatFormStats(
    val total: Int,
    val okCount: Int,
    val errorCount: Int,
    val meanArea: Double,
    val meanDemand: Double,
    val maxDyeableLength: Double,
    val overflowCount: Int
)

class IndigovatformStats {

    /** 主入口：对形制结果列表做汇总；入参为空时返回零值统计 */
    fun summarize(results: List<VatFormResult>): VatFormStats {
        // 空列表直接回零值，后续循环不需要再判 size
        if (results.isEmpty()) {
            return zeroStats()
        }

        var ok = 0
        var error = 0
        var overflow = 0
        var areaSum = 0.0
        var demandSum = 0.0
        var maxCapacity = 0.0
        var validCount = 0

        for (result in results) {
            if (result.ok) {
                ok++
                // 有效形制才进均值，越界零值不稀释缸面口径
                areaSum += result.surfaceArea
                demandSum += result.doDemandGrams
                validCount++
                if (result.dyeableLength > maxCapacity) {
                    maxCapacity = result.dyeableLength
                }
            } else {
                error++
            }
            // 溢出是可用但需分缸的形制，单独计数，不计入失败
            if (result.errorCode == VatFormCode.CLOTH_OVERFLOW) {
                overflow++
            }
        }

        // 有效条数为 0 时均值回 0，避免除零
        val meanArea = if (validCount > 0) areaSum / validCount else 0.0
        val meanDemand = if (validCount > 0) demandSum / validCount else 0.0

        return VatFormStats(
            total = results.size,
            okCount = ok,
            errorCount = error,
            meanArea = meanArea,
            meanDemand = meanDemand,
            maxDyeableLength = maxCapacity,
            overflowCount = overflow
        )
    }

    /** 单缸口径反推：从一条结果里取出可染布长，供排缸表逐行对照 */
    fun capacityOf(result: VatFormResult): Double {
        return result.dyeableLength
    }

    /** 失败率：错误条数占总数；总数为 0 时回 0，不做除法 */
    fun errorRatio(stats: VatFormStats): Double {
        return if (stats.total > 0) stats.errorCount.toDouble() / stats.total else 0.0
    }

    /** 容量中位数：有效条目按布长排序取中位；偶数条取中间两值均值 */
    fun medianCapacity(results: List<VatFormResult>): Double {
        val valid = results.filter { it.ok }.map { it.dyeableLength }.sorted()
        if (valid.isEmpty()) return 0.0
        val mid = valid.size / 2
        return if (valid.size % 2 == 1) valid[mid] else (valid[mid - 1] + valid[mid]) / 2.0
    }

    /** 单位布长溶氧：总需求 ÷ 总布长；布长为 0 时回 0，避免除零 */
    fun demandPerMetre(results: List<VatFormResult>): Double {
        var demand = 0.0
        var length = 0.0
        for (r in results) {
            if (!r.ok) continue
            demand += r.doDemandGrams
            length += r.dyeableLength
        }
        return if (length > 0.0) demand / length else 0.0
    }

    /** 可用率：有效形制占总数；总数为 0 回 0 */
    fun okRatio(stats: VatFormStats): Double {
        return if (stats.total > 0) stats.okCount.toDouble() / stats.total else 0.0
    }

    /** 最大溢出余数：一批缸里最多还剩多少布要分缸续染；空列表回 0 */
    fun maxRemainder(results: List<VatFormResult>): Double {
        return results.maxOfOrNull { it.clothRemainder } ?: 0.0
    }

    /** 零值统计常量构造，空态与退化路径共用 */
    private fun zeroStats(): VatFormStats {
        return VatFormStats(
            total = 0,
            okCount = 0,
            errorCount = 0,
            meanArea = 0.0,
            meanDemand = 0.0,
            maxDyeableLength = 0.0,
            overflowCount = 0
        )
    }
}
