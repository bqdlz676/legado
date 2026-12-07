package io.legado.app.core.host.causewayblank

/**
 * 空态批次汇总：统计各兜底情形占比与清洗后量级。
 *
 * 为什么统计口径以 category 为准：一条记录可能同时命中多个标志位，
 * 但归类只取优先级最高的一项；按 category 计数才不会重复累计。
 */
data class CausewayBlankStatsSummary(
    val total: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val meanSanitizedSpan: Double,
    val meanSanitizedRise: Double,
    val meanSanitizedWidth: Double,
    val missingCount: Int,
    val hugeCount: Int,
    val tinyCount: Int,
    val zeroRiseCount: Int,
    val negWidthCount: Int,
    val normalShare: Double,
    val fallbackShare: Double,
    val categoryCounts: Map<String, Int>
)

object CausewayBlankStats {

    /** 筛出兜底记录。 */
    fun fallbackResults(results: List<CausewayBlankResult>): List<CausewayBlankResult> =
        results.filter { it.isFallback() }

    /** 筛出正常记录。 */
    fun normalResults(results: List<CausewayBlankResult>): List<CausewayBlankResult> =
        results.filter { !it.isFallback() }

    /** 按情形标签分组计数；标签集合由宿主固定，新增情形时在此表自然出现。 */
    fun countByCategory(results: List<CausewayBlankResult>): Map<String, Int> {
        val grouped = HashMap<String, Int>()
        for (item in results) {
            grouped[item.category] = (grouped[item.category] ?: 0) + 1
        }
        return grouped
    }

    /** 兜底条数：category 不是 normal 的记录数。 */
    fun fallbackCount(results: List<CausewayBlankResult>): Int =
        results.count { it.isFallback() }

    /** 正常条数：与兜底条数互补，等于总数减兜底条数。 */
    fun normalCount(results: List<CausewayBlankResult>): Int =
        results.size - fallbackCount(results)

    /** 清洗后跨径均值；空表回退 0.0，清洗值保证有限可求和。 */
    fun meanSanitizedSpan(results: List<CausewayBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.map { it.spanM }.average()
    }

    /** 清洗后拱矢均值；空表回退 0.0。 */
    fun meanSanitizedRise(results: List<CausewayBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.map { it.riseM }.average()
    }

    /** 清洗后桥宽均值；空表回退 0.0。 */
    fun meanSanitizedWidth(results: List<CausewayBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.map { it.widthM }.average()
    }

    /** 各情形占比：总条数为分母，空表回退全零映射。 */
    fun categoryShare(results: List<CausewayBlankResult>): Map<String, Double> {
        val total = results.size
        val shares = HashMap<String, Double>()
        for (category in CausewayBlankModel.FALLBACK_CATEGORIES + CausewayBlankModel.NORMAL) {
            val part = results.count { it.category == category }
            shares[category] = if (total == 0) 0.0 else part.toDouble() / total
        }
        return shares
    }

    /** 含缺失值（非有限）的条数。 */
    fun missingCount(results: List<CausewayBlankResult>): Int =
        results.count { it.hadNaN }

    /** 极巨兜底条数。 */
    fun hugeCount(results: List<CausewayBlankResult>): Int =
        results.count { it.hadHuge }

    /** 极微兜底条数。 */
    fun tinyCount(results: List<CausewayBlankResult>): Int =
        results.count { it.hadTiny }

    /** 零拱矢兜底条数。 */
    fun zeroRiseCount(results: List<CausewayBlankResult>): Int =
        results.count { it.hadZeroRise }

    /** 负宽兜底条数。 */
    fun negWidthCount(results: List<CausewayBlankResult>): Int =
        results.count { it.hadNegativeWidth }

    /** 正常记录占比；空表回退 0.0。 */
    fun normalShare(results: List<CausewayBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return normalResults(results).size.toDouble() / results.size
    }

    /** 兜底记录占比；与正常占比互补。 */
    fun fallbackShare(results: List<CausewayBlankResult>): Double =
        1.0 - normalShare(results)

    /** 本批实际出现过的兜底标签列表，按固定优先级排序。 */
    fun presentFallbackCategories(results: List<CausewayBlankResult>): List<String> =
        CausewayBlankModel.FALLBACK_CATEGORIES.filter { category ->
            results.any { it.category == category }
        }

    /** 本批是否存在任意兜底记录；供界面决定是否展示空态告警条。 */
    fun hasFallback(results: List<CausewayBlankResult>): Boolean =
        results.any { it.isFallback() }

    /**
     * 整批是否都已清洗为有限值：宿主口径下恒为真，
     * 保留此检查是为了在未来接入外部数据源时先挡一道非有限值。
     */
    fun allResolved(results: List<CausewayBlankResult>): Boolean =
        results.all { it.spanM.isFinite() && it.riseM.isFinite() && it.widthM.isFinite() }

    /** 去重后的兜底提示文案；供空态页归类展示各情形处理方式。 */
    fun fallbackMessages(results: List<CausewayBlankResult>): List<String> =
        fallbackResults(results).map { it.message }.distinct()

    /** 一次性汇总：总数、兜底/正常拆分、清洗量级均值、标志位计数与分类计数。 */
    fun summarize(results: List<CausewayBlankResult>): CausewayBlankStatsSummary {
        val fallback = fallbackCount(results)
        return CausewayBlankStatsSummary(
            total = results.size,
            fallbackCount = fallback,
            normalCount = results.size - fallback,
            meanSanitizedSpan = meanSanitizedSpan(results),
            meanSanitizedRise = meanSanitizedRise(results),
            meanSanitizedWidth = meanSanitizedWidth(results),
            missingCount = missingCount(results),
            hugeCount = hugeCount(results),
            tinyCount = tinyCount(results),
            zeroRiseCount = zeroRiseCount(results),
            negWidthCount = negWidthCount(results),
            normalShare = normalShare(results),
            fallbackShare = fallbackShare(results),
            categoryCounts = countByCategory(results)
        )
    }
}
