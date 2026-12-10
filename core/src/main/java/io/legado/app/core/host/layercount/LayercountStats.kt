package io.legado.app.core.host.layercount

/**
 * 双权重排序结果的批量统计：平均分、材料/工时合计、头名、分段合计与方案对照。
 *
 * 为什么单独成类：打分在 Host，整批回看在 Stats；统计不回改分数。
 * 空批处理：合计回落 0，头名回落空串，不抛异常。
 */
data class LayercountStats(
    val scheme: LayerCountScheme,
    val entryCount: Int,
    /** 平均分 [0,1]。 */
    val averageScore: Double,
    /** 分数中位数 [0,1]。 */
    val medianScore: Double,
    val totalVolumeMl: Double,
    val totalPasses: Int,
    /** 耗漆段加权值合计。 */
    val volumeSegmentSum: Double,
    /** 道数段加权值合计。 */
    val passSegmentSum: Double,
    /** 分数达到或超过中位数的条目数。 */
    val aboveMedianCount: Int,
    /** 耗漆段加权值的条目平均。 */
    val averageVolumeSegment: Double,
    /** 道数段加权值的条目平均。 */
    val averagePassSegment: Double,
    /** 达到中位数条目占比，0.0–1.0。 */
    val aboveMedianRatio: Double,
    /** 头名器件的耗漆段占比；无头名为 0.0。 */
    val topVolumeShare: Double,
    /** 头名器件 id；空批为空串。 */
    val topId: String,
    /** 前三名 id；不足三名按实际条数。 */
    val topIds: List<String>,
    /** 耗漆段占比的平均值，用于回看材料投入的整体权重。 */
    val averageVolumeShare: Double
) {
    companion object {
        /** 空批兜底对象。 */
        fun empty(scheme: LayerCountScheme): LayercountStats = LayercountStats(
            scheme = scheme,
            entryCount = 0,
            averageScore = 0.0,
            medianScore = 0.0,
            totalVolumeMl = 0.0,
            totalPasses = 0,
            volumeSegmentSum = 0.0,
            passSegmentSum = 0.0,
            aboveMedianCount = 0,
            averageVolumeSegment = 0.0,
            averagePassSegment = 0.0,
            aboveMedianRatio = 0.0,
            topVolumeShare = 0.0,
            topId = "",
            topIds = emptyList(),
            averageVolumeShare = 0.0
        )
    }
}

/**
 * 汇总一批打分结果。
 *
 * 幂等：同一清单重复汇总结果一致。
 * 防除零：均分与占比分母为条目数，为 0 时回落 0.0。
 */
fun List<LayerCountScore>.summarizeLayercount(scheme: LayerCountScheme): LayercountStats {
    if (isEmpty()) return LayercountStats.empty(scheme)

    val averageScore = if (size > 0) sumOf { it.score } / size.toDouble() else 0.0
    val averageShare = if (size > 0) sumOf { it.volumeShare } / size.toDouble() else 0.0
    val median = medianOf(scores = map { it.score })
    val aboveMedian = count { it.score >= median }

    return LayercountStats(
        scheme = scheme,
        entryCount = size,
        averageScore = round3(averageScore),
        medianScore = round3(median),
        totalVolumeMl = round3(sumOf { safeVolume(it.item.volumeMl) }),
        totalPasses = sumOf { it.item.passes.coerceAtLeast(0) },
        volumeSegmentSum = round3(sumOf { it.volumeSegment }),
        passSegmentSum = round3(sumOf { it.passSegment }),
        aboveMedianCount = aboveMedian,
        averageVolumeSegment = round3(if (isNotEmpty()) sumOf { it.volumeSegment } / size else 0.0),
        averagePassSegment = round3(if (isNotEmpty()) sumOf { it.passSegment } / size else 0.0),
        aboveMedianRatio = round3(if (isNotEmpty()) aboveMedian.toDouble() / size else 0.0),
        topVolumeShare = firstOrNull()?.volumeShare ?: 0.0,
        topId = firstOrNull()?.item?.id ?: "",
        topIds = take(3).map { it.item.id },
        averageVolumeShare = round3(averageShare)
    )
}

/** 两套方案头名对照：返回 方案名 → 头名 id，空批对应空串。 */
fun compareSchemeTops(
    items: List<LayerCountItem>
): Map<LayerCountScheme, String> {
    if (items.isEmpty()) {
        return LayerCountScheme.values().associateWith { "" }
    }
    return LayerCountScheme.values().associateWith { scheme ->
        LayercountHost.topOne(items, scheme)?.item?.id ?: ""
    }
}

/** 取分数中位数：偶数条取中间两值平均；空列表回落 0.0。 */
private fun medianOf(scores: List<Double>): Double {
    if (scores.isEmpty()) return 0.0
    val sorted = scores.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
}

/** 三位小数收口，与 Host 口径一致。 */
private fun round3(value: Double): Double = Math.round(value * 1000.0) / 1000.0

/** 耗漆量兜底：与 [LayercountHost.safeVolume] 同口径，NaN / 无穷 / 负值按 0 计，保证汇总值有限。 */
private fun safeVolume(value: Double): Double =
    when {
        value.isNaN() || value.isInfinite() -> 0.0
        value < 0.0 -> 0.0
        else -> value
    }
