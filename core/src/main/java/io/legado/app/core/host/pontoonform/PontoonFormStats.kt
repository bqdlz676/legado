package io.legado.app.core.host.pontoonform

/**
 * 形制批次汇总：对一批 [PontoonFormResult] 做只读聚合。
 *
 * 为什么聚合层单独成文件：宿主负责单条计算，统计负责批次口径，
 * 分开后宿主不依赖列表遍历，单测可以分别覆盖单条与批量两条路径。
 * 所有聚合只取成功记录，失败记录单独按错误码计数，避免坏值污染均值与区间。
 */
data class PontoonFormStatsSummary(
    val total: Int,
    val okCount: Int,
    val errorCount: Int,
    val meanCapacity: Double,
    val medianCapacity: Double,
    val minCapacity: Double,
    val maxCapacity: Double,
    val minRatio: Double,
    val maxRatio: Double,
    val meanRatio: Double,
    val narrowDeckCount: Int,
    val longSpanCount: Int,
    val averageWidth: Double,
    val averageSpan: Double,
    val flatArchCount: Int,
    val steepArchCount: Int,
    val bandCounts: Map<String, Int>
)

object PontoonFormStats {

    /** 筛出成功记录；失败记录不参与任何量级聚合。 */
    fun okResults(results: List<PontoonFormResult>): List<PontoonFormResult> =
        results.filter { it.isOk() }

    /** 仅对成功记录取承载指数均值；空表或全失败回退 0.0，不抛异常。 */
    fun averageCapacity(results: List<PontoonFormResult>): Double {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0
        return ok.map { it.capacityIndex }.average()
    }

    /** 承载指数中位数：偶数条取中间两项均值，用于抵消极端大值对均值的牵拉。 */
    fun medianCapacity(results: List<PontoonFormResult>): Double {
        val ok = okResults(results).map { it.capacityIndex }.sorted()
        if (ok.isEmpty()) return 0.0
        val mid = ok.size / 2
        return if (ok.size % 2 == 1) ok[mid] else (ok[mid - 1] + ok[mid]) / 2.0
    }

    /** 承载指数区间；空表回退 (0.0, 0.0)。 */
    fun capacityRange(results: List<PontoonFormResult>): Pair<Double, Double> {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0 to 0.0
        val values = ok.map { it.capacityIndex }
        return (values.minOrNull() ?: 0.0) to (values.maxOrNull() ?: 0.0)
    }

    /** 成功记录的矢跨比区间；空表回退 (0.0, 0.0)，避免返回空区间歧义。 */
    fun ratioRange(results: List<PontoonFormResult>): Pair<Double, Double> {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0 to 0.0
        val ratios = ok.map { it.riseSpanRatio }
        return (ratios.minOrNull() ?: 0.0) to (ratios.maxOrNull() ?: 0.0)
    }

    /** 成功记录矢跨比均值；空表回退 0.0。 */
    fun ratioMean(results: List<PontoonFormResult>): Double {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0
        return ok.map { it.riseSpanRatio }.average()
    }

    /** 按错误码分组计数，便于定位是哪一类入参问题占比最高。 */
    fun countByCode(results: List<PontoonFormResult>): Map<Int, Int> {
        val grouped = HashMap<Int, Int>()
        for (item in results) {
            grouped[item.code] = (grouped[item.code] ?: 0) + 1
        }
        return grouped
    }

    /** 按拱型标签分组计数，分布图例直接取此映射。 */
    fun bandDistribution(results: List<PontoonFormResult>): Map<String, Int> {
        val grouped = HashMap<String, Int>()
        for (item in okResults(results)) {
            grouped[item.band] = (grouped[item.band] ?: 0) + 1
        }
        return grouped
    }

    /** 窄桥条数：桥宽低于警示值的成功记录。 */
    fun narrowDeckCount(results: List<PontoonFormResult>): Int =
        okResults(results).count { it.widthM < PontoonFormInput.NARROW_DECK_WIDTH }

    /** 长跨条数：跨径达到警示值的成功记录。 */
    fun longSpanCount(results: List<PontoonFormResult>): Int =
        okResults(results).count { it.spanM >= PontoonFormInput.LONG_SPAN }

    /** 成功记录平均桥宽；空表回退 0.0。 */
    fun averageWidth(results: List<PontoonFormResult>): Double {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0
        return ok.map { it.widthM }.average()
    }

    /** 成功记录平均跨径；空表回退 0.0。 */
    fun averageSpan(results: List<PontoonFormResult>): Double {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0
        return ok.map { it.spanM }.average()
    }

    /** 坦拱条数：矢跨比不超过 0.1 的成功记录。 */
    fun flatArchCount(results: List<PontoonFormResult>): Int =
        okResults(results).count { it.band == "坦拱" }

    /** 陡拱条数：矢跨比超过 0.2 的成功记录。 */
    fun steepArchCount(results: List<PontoonFormResult>): Int =
        okResults(results).count { it.band == "陡拱" }

    /** 承载指数 TopN：按指数降序，编号从 1 开始；n 不大于 0 时返回空表。 */
    fun topCapacity(results: List<PontoonFormResult>, n: Int): List<PontoonFormResult> {
        if (n <= 0) return emptyList()
        return okResults(results).sortedByDescending { it.capacityIndex }.take(n)
    }

    /** 一次性汇总：总数、成功失败拆分、承载与矢跨比分布、窄桥长跨计数与拱型分布。 */
    fun summarize(results: List<PontoonFormResult>): PontoonFormStatsSummary {
        val ok = okResults(results)
        val error = results.size - ok.size
        val (minCapacity, maxCapacity) = capacityRange(results)
        val (minRatio, maxRatio) = ratioRange(results)
        return PontoonFormStatsSummary(
            total = results.size,
            okCount = ok.size,
            errorCount = error,
            meanCapacity = averageCapacity(results),
            medianCapacity = medianCapacity(results),
            minCapacity = minCapacity,
            maxCapacity = maxCapacity,
            minRatio = minRatio,
            maxRatio = maxRatio,
            meanRatio = ratioMean(results),
            narrowDeckCount = narrowDeckCount(results),
            longSpanCount = longSpanCount(results),
            averageWidth = averageWidth(results),
            averageSpan = averageSpan(results),
            flatArchCount = flatArchCount(results),
            steepArchCount = steepArchCount(results),
            bandCounts = bandDistribution(results)
        )
    }
}
