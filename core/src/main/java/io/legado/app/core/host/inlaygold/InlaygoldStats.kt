package io.legado.app.core.host.inlaygold

/**
 * 兜底结果的批量统计：按状态计数、回收率、最大兜底面积与有限性检查。
 *
 * 为什么单独成类：诊断在 Host，整批回看在 Stats；统计不回改兜底对象。
 * 空批处理：计数回落 0，不抛异常。
 */
data class InlaygoldStats(
    val totalCount: Int,
    /** 做过兜底替换的条目数。 */
    val recoveredCount: Int,
    /** 正常条目数。 */
    val okCount: Int,
    /** 各状态件数；key 为状态码。 */
    val statusHistogram: Map<InlaygoldStatus, Int>,
    /** 兜底条目中最大的夹取面积，cm²；空批为 0.0。 */
    val maxFallbackAreaCm2: Double,
    /** 兜底条目中最大的夹取耗漆量，ml；空批为 0.0。 */
    val maxFallbackVolumeMl: Double,
    /** 是否所有产出数值均有限；出现 NaN / 无穷即 false。 */
    val allValuesFinite: Boolean,
    /** 本批出现过的兜底状态去重列表，按状态枚举次序排列。 */
    val fallbackKinds: List<InlaygoldStatus>
) {
    /** 兜底回收率：recovered / total；空批为 0.0。 */
    val recoveryRatio: Double
        get() = if (totalCount > 0) recoveredCount.toDouble() / totalCount.toDouble() else 0.0

    /** 正常条目占比：ok / total；空批为 0.0。 */
    val okRatio: Double
        get() = if (totalCount > 0) okCount.toDouble() / totalCount.toDouble() else 0.0

    /** 兜底场景种类数：直方图里出现的坏状态去重计数。 */
    val fallbackKindCount: Int
        get() = statusHistogram.keys.count { it.isFallback }

    companion object {
        /** 空批兜底对象。 */
        val EMPTY: InlaygoldStats = InlaygoldStats(
            totalCount = 0,
            recoveredCount = 0,
            okCount = 0,
            statusHistogram = emptyMap(),
            maxFallbackAreaCm2 = 0.0,
            maxFallbackVolumeMl = 0.0,
            allValuesFinite = true,
            fallbackKinds = emptyList()
        )
    }
}

/**
 * 汇总一批诊断结果。
 *
 * 幂等：同一清单重复汇总结果一致。
 * 防除零：回收率分母为总条目数，为 0 时回落 0.0。
 */
fun List<InlaygoldRescueResult>.summarizeInlaygold(): InlaygoldStats {
    if (isEmpty()) return InlaygoldStats.EMPTY

    val histogram = groupingBy { it.status }.eachCount()
    val recovered = count { it.recovered }
    val ok = count { it.status == InlaygoldStatus.OK }
    val finite = all { it.valuesFinite }

    val maxArea = filter { it.recovered }.maxOfOrNull { it.fallbackAreaCm2 } ?: 0.0
    val maxVolume = filter { it.recovered }.maxOfOrNull { it.fallbackVolumeMl } ?: 0.0

    return InlaygoldStats(
        totalCount = size,
        recoveredCount = recovered,
        okCount = ok,
        statusHistogram = histogram,
        maxFallbackAreaCm2 = round2(maxArea),
        maxFallbackVolumeMl = round2(maxVolume),
        allValuesFinite = finite,
        fallbackKinds = histogram.keys.filter { it.isFallback }.sortedBy { it.ordinal }
    )
}

/** 两位小数收口，与 Host 口径一致。 */
private fun round2(value: Double): Double = Math.round(value * 100.0) / 100.0
