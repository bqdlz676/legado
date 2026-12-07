package io.legado.app.core.host.bakebed

import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_ALL_NAN
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_EMPTY
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_NEG_PATTERN
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_OK
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_OVERSIZE
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_TINY
import io.legado.app.core.host.bakebed.BakebedModel.Companion.CASE_ZERO_THICKNESS

/**
 * 空态批次汇总：区分正常条目与六类兜底，并按 case 归组计数。
 *
 * 口径：兜底条目派生量为零，不进均值；空批次返回全零对象，列表与映射不为 null。
 */
data class BakebedStats(
    val count: Int,
    val okCount: Int,
    val fallbackCount: Int,
    val byCase: Map<Int, Int>,
    val totalVolume: Double,
    val avgEfficiency: Double
) {

    /** 兜底占比：count 为 0 时返回 0。 */
    val fallbackRatio: Double
        get() = if (count == 0) 0.0 else fallbackCount.toDouble() / count

    /** 正常占比：与 [fallbackRatio] 互补。 */
    val okRatio: Double
        get() = if (count == 0) 0.0 else okCount.toDouble() / count

    companion object {
        /** 空批次兜底：映射空，计数全零。 */
        fun empty(): BakebedStats = BakebedStats(
            count = 0,
            okCount = 0,
            fallbackCount = 0,
            byCase = emptyMap(),
            totalVolume = 0.0,
            avgEfficiency = 0.0
        )

        /** 全部 case 码表：供归组初始化与测试断言复用。 */
        val ALL_CASES: List<Int> = listOf(
            CASE_OK,
            CASE_EMPTY,
            CASE_ZERO_THICKNESS,
            CASE_NEG_PATTERN,
            CASE_ALL_NAN,
            CASE_OVERSIZE,
            CASE_TINY
        )
    }
}

/**
 * 汇总器：纯函数聚合，重复调用结果一致。
 */
class BakebedStatsAggregator {

    /**
     * 主汇总入口。
     * @param items 空态样本；可为空
     */
    fun summarize(items: List<BakebedModel>): BakebedStats {
        if (items.isEmpty()) return BakebedStats.empty()

        val ok = items.filter { !it.isFallback }
        val fallback = items.filter { it.isFallback }
        val byCase = BakebedStats.ALL_CASES.associateWith { code ->
            items.count { it.caseCode == code }
        }
        val totalVolume = ok.sumOf { it.volume }
        val avgEfficiency = if (ok.isEmpty()) 0.0 else ok.sumOf { it.efficiency } / ok.size

        return BakebedStats(
            count = items.size,
            okCount = ok.size,
            fallbackCount = fallback.size,
            byCase = byCase,
            totalVolume = totalVolume,
            avgEfficiency = avgEfficiency
        )
    }

    /** 指定 case 的条目数；未知码返回 0。 */
    fun countOf(items: List<BakebedModel>, caseCode: Int): Int =
        items.count { it.caseCode == caseCode }

    /** 只取正常条目：保留原次序。 */
    fun filterOk(items: List<BakebedModel>): List<BakebedModel> =
        items.filter { !it.isFallback }

    /** 只取兜底条目：按 case 码升序排列，便于逐类排查录入问题。 */
    fun filterFallback(items: List<BakebedModel>): List<BakebedModel> =
        items.filter { it.isFallback }.sortedBy { it.caseCode }

    /** 某类兜底占全部兜底的比例；兜底总数为 0 时返回 0。 */
    fun caseFallbackShare(items: List<BakebedModel>, caseCode: Int): Double {
        val fallback = items.count { it.isFallback }
        if (fallback == 0) return 0.0
        return countOf(items, caseCode).toDouble() / fallback
    }

    /** 批次是否全部兜底：全坏批次需要在上层走空态提示，不渲染几何值。 */
    fun allFallback(items: List<BakebedModel>): Boolean =
        items.isNotEmpty() && items.all { it.isFallback }

    /** 正常条目体积占比：兜底体积为零，总体积即正常体积；总体积为零返回 0。 */
    fun okVolumeShare(items: List<BakebedModel>, model: BakebedModel): Double {
        val total = filterOk(items).sumOf { it.volume }
        return if (total > 0.0) model.volume / total else 0.0
    }

    /** 出现最多的兜底 case 码；无兜底返回 [BakebedModel.CASE_OK]。并列取码较小者。 */
    fun dominantFallbackCase(items: List<BakebedModel>): Int {
        val fallback = filterFallback(items)
        if (fallback.isEmpty()) return BakebedModel.CASE_OK
        return fallback.groupingBy { it.caseCode }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            .first()
            .key
    }

    /** 实际出现过的兜底 case 名称：按 case 码升序去重返回。 */
    fun presentFallbackKinds(items: List<BakebedModel>): List<String> =
        filterFallback(items).map { it.caseName }.distinct().sorted()
}
