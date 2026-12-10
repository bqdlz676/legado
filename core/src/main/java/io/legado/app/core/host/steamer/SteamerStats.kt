package io.legado.app.core.host.steamer

import io.legado.app.core.host.steamer.SteamerModel.Companion.STEP_NAMES

/**
 * 火候批次汇总：统计各档分布、主导档位与平均温度。
 *
 * 口径：未决阶（code 非 0）计入 count 但不进分档计数与均值；
 * 空批次返回全零对象，所有字段非 null。
 */
data class SteamerStats(
    val count: Int,
    val resolvedCount: Int,
    val counts: List<Int>,
    val dominantIndex: Int,
    val dominantName: String,
    val avgTemperature: Double,
    val minTemperature: Double,
    val maxTemperature: Double
) {

    /** 已落阶样本占比：count 为 0 时返回 0。 */
    val resolvedRatio: Double
        get() = if (count == 0) 0.0 else resolvedCount.toDouble() / count

    companion object {
        /** 空批次兜底：分档计数五个零，主导档位记 -1。 */
        fun empty(): SteamerStats = SteamerStats(
            count = 0,
            resolvedCount = 0,
            counts = List(STEP_NAMES.size) { 0 },
            dominantIndex = -1,
            dominantName = "未定阶",
            avgTemperature = 0.0,
            minTemperature = 0.0,
            maxTemperature = 0.0
        )
    }
}

/**
 * 汇总器：纯函数聚合，重复调用结果一致。
 */
class SteamerStatsAggregator {

    /**
     * 主汇总入口。
     * @param items 火候样本；可为空
     */
    fun summarize(items: List<SteamerModel>): SteamerStats {
        if (items.isEmpty()) return SteamerStats.empty()
        val resolved = items.filter { it.isResolved }
        if (resolved.isEmpty()) {
            return SteamerStats(
                count = items.size,
                resolvedCount = 0,
                counts = List(STEP_NAMES.size) { 0 },
                dominantIndex = -1,
                dominantName = "未定阶",
                avgTemperature = 0.0,
                minTemperature = 0.0,
                maxTemperature = 0.0
            )
        }

        val counts = STEP_NAMES.indices.map { index ->
            resolved.count { it.stepIndex == index }
        }
        val dominant = counts.indexOfMax()
        val avgTemp = resolved.sumOf { it.temperature } / resolved.size
        val minTemp = resolved.minOf { it.temperature }
        val maxTemp = resolved.maxOf { it.temperature }

        return SteamerStats(
            count = items.size,
            resolvedCount = resolved.size,
            counts = counts,
            dominantIndex = dominant,
            dominantName = STEP_NAMES[dominant],
            avgTemperature = avgTemp,
            minTemperature = minTemp,
            maxTemperature = maxTemp
        )
    }

    /** 指定档位的样本数；索引越界返回 0。 */
    fun countOf(items: List<SteamerModel>, stepIndex: Int): Int {
        if (stepIndex !in STEP_NAMES.indices) return 0
        return items.count { it.isResolved && it.stepIndex == stepIndex }
    }

    /** 主导档位索引：并列时取档位较弱者（索引较小），保证结果稳定可复现。 */
    fun dominantIndex(items: List<SteamerModel>): Int = summarize(items).dominantIndex

    /** 温度跨度：最高温与最低温之差；全坏批次返回 0。 */
    fun temperatureSpread(items: List<SteamerModel>): Double {
        val stats = summarize(items)
        return stats.maxTemperature - stats.minTemperature
    }

    /** 各档占比列表：按档序返回，分母为已落阶数；未落阶分母为 0 时全零。 */
    fun ratioByStep(items: List<SteamerModel>): List<Double> {
        val stats = summarize(items)
        if (stats.resolvedCount == 0) return List(STEP_NAMES.size) { 0.0 }
        return stats.counts.map { it.toDouble() / stats.resolvedCount }
    }

    /** 旺火占比：武火（3）与猛火（4）之和除以已落阶数；全坏批次返回 0。 */
    fun hotRatio(items: List<SteamerModel>): Double {
        val resolved = items.filter { it.isResolved }
        if (resolved.isEmpty()) return 0.0
        val hot = resolved.count { it.stepIndex >= 3 }
        return hot.toDouble() / resolved.size
    }

    /** 文火占比：微火（0）与文火（1）之和除以已落阶数；与旺火口径互补参照。 */
    fun gentleRatio(items: List<SteamerModel>): Double {
        val resolved = items.filter { it.isResolved }
        if (resolved.isEmpty()) return 0.0
        val gentle = resolved.count { it.stepIndex <= 1 }
        return gentle.toDouble() / resolved.size
    }

    /** 平均档位索引：0..4，越大火越旺；全坏批次返回 0。 */
    fun avgStepIndex(items: List<SteamerModel>): Double {
        val resolved = items.filter { it.isResolved }
        if (resolved.isEmpty()) return 0.0
        return resolved.sumOf { it.stepIndex }.toDouble() / resolved.size
    }

    /** 中位档位索引：索引排序后取中间值；偶数条取两档均值的下取整。 */
    fun medianStepIndex(items: List<SteamerModel>): Int {
        val resolved = items.filter { it.isResolved }.map { it.stepIndex }.sorted()
        if (resolved.isEmpty()) return -1
        val mid = resolved.size / 2
        return if (resolved.size % 2 == 1) resolved[mid] else resolved[mid - 1]
    }

    /** 实际出现过的档位名称：按档序去重返回；全坏批次返回空列表。 */
    fun presentSteps(items: List<SteamerModel>): List<String> {
        val stats = summarize(items)
        return STEP_NAMES.indices.filter { stats.counts[it] > 0 }.map { STEP_NAMES[it] }
    }

    /** 各档百分比（0..100）：分母为已落阶数；全坏批次返回全零。 */
    fun countsAsPercent(items: List<SteamerModel>): List<Double> =
        ratioByStep(items).map { it * 100.0 }

    /** 最旺条目：档位索引最大者；并列取温度较高者；无已落阶条目返回 null。 */
    fun strongest(items: List<SteamerModel>): SteamerModel? =
        items.filter { it.isResolved }.maxWithOrNull(
            compareBy({ it.stepIndex }, { it.temperature })
        )

    /** 最弱条目：档位索引最小者；并列取温度较低者；无已落阶条目返回 null。 */
    fun weakest(items: List<SteamerModel>): SteamerModel? =
        items.filter { it.isResolved }.minWithOrNull(
            compareBy({ it.stepIndex }, { it.temperature })
        )

    /** 出现过的档位种数：衡量批次火候是否单一。 */
    fun presentStepCount(items: List<SteamerModel>): Int = presentSteps(items).size

    /** 旺火条目列表：武火、猛火；保留原次序。 */
    fun hotItems(items: List<SteamerModel>): List<SteamerModel> =
        items.filter { it.isResolved && it.isHot }

    /** 文火条目列表：微火、文火；保留原次序。 */
    fun gentleItems(items: List<SteamerModel>): List<SteamerModel> =
        items.filter { it.isResolved && it.isGentle }

    /** 档位 → 数量映射：只含有计数的档位；全坏批次返回空映射。 */
    fun stepCountMap(items: List<SteamerModel>): Map<String, Int> {
        val stats = summarize(items)
        return STEP_NAMES.indices
            .filter { stats.counts[it] > 0 }
            .associate { STEP_NAMES[it] to stats.counts[it] }
    }
}

/** 取最大值索引：并列保留先出现者；空表返回 -1。 */
private fun List<Int>.indexOfMax(): Int {
    if (isEmpty()) return -1
    var bestIndex = 0
    for (i in 1 until size) {
        if (this[i] > this[bestIndex]) bestIndex = i
    }
    return bestIndex
}
