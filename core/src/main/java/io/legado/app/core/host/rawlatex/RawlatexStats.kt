package io.legado.app.core.host.rawlatex

/**
 * 髹涂分阶的批量统计：阶位分布、占比、贴边件数、遍数极值与坏条目计数。
 *
 * 为什么单独成类：落阶在 Host，回看整批在 Stats；遍历与占比公式不混进 Host。
 * 空批处理：占比回落 0.0，直方图为空，不抛异常。
 */
data class RawlatexStats(
    /** 各阶件数；key 为阶位，value 为件数。 */
    val stageHistogram: Map<RawlatexStage, Int>,
    /** 有效落阶条目数。 */
    val usableCount: Int,
    /** 非法入参条目数。 */
    val invalidCount: Int,
    /** 各非法状态件数；key 为状态码。 */
    val statusHistogram: Map<RawlatexStatus, Int>,
    /** 有效条目内占比最高的阶位；空批为 [RawlatexStage.UNKNOWN]。 */
    val dominantStage: RawlatexStage,
    /** 贴近任一阶位边界（±[RawlatexOutput.NEAR_BOUNDARY_TOLERANCE] μm）的有效件数。 */
    val nearBoundaryCount: Int,
    /** 有效条目占比，0.0–1.0；空批为 0.0。 */
    val usableRatio: Double,
    /** 有效条目建议遍数的平均值。 */
    val averagePasses: Double,
    /** 有效条目建议遍数最小值。 */
    val minPasses: Int,
    /** 有效条目建议遍数最大值。 */
    val maxPasses: Int,
    /** 有效条目建议遍数合计。 */
    val totalPasses: Int,
    /** 首阶（打底）件数。 */
    val firstStageCount: Int,
    /** 末阶（描金）件数。 */
    val lastStageCount: Int,
    /** 各阶在有效条目内的占比，0.0–1.0；key 为阶位。 */
    val stageRatios: Map<RawlatexStage, Double>,
    /** 贴边件数占有效条目比例，0.0–1.0。 */
    val nearBoundaryRatio: Double,
    /** 五阶标签按工序次序排列。 */
    val orderedLabels: List<String>
) {
    companion object {
        /** 空批兜底对象。 */
        val EMPTY: RawlatexStats = RawlatexStats(
            stageHistogram = emptyMap(),
            usableCount = 0,
            invalidCount = 0,
            statusHistogram = emptyMap(),
            dominantStage = RawlatexStage.UNKNOWN,
            nearBoundaryCount = 0,
            usableRatio = 0.0,
            averagePasses = 0.0,
            minPasses = 0,
            maxPasses = 0,
            totalPasses = 0,
            firstStageCount = 0,
            lastStageCount = 0,
            stageRatios = emptyMap(),
            nearBoundaryRatio = 0.0,
            orderedLabels = emptyList()
        )
    }
}

/**
 * 汇总一批落阶产出。
 *
 * 幂等：重复调用同一清单得到同一统计结果。
 * 防除零：占比分母为有效条目数，为 0 时回落 0.0。
 */
fun List<RawlatexOutput>.summarizeRawlatex(): RawlatexStats {
    if (isEmpty()) return RawlatexStats.EMPTY

    val usable = filter { it.usable }
    val invalidCount = size - usable.size
    val histogram = usable.groupingBy { it.stage }.eachCount()
    val statusHistogram = groupingBy { it.status }.eachCount()

    val dominant = histogram.maxByOrNull { it.value }?.key ?: RawlatexStage.UNKNOWN

    // 贴边判定只对有效条目做：实测厚度落在任一阶位边界的容差带内即计入，便于安排复测。
    val nearCount = usable.count { out ->
        RawlatexStage.BOUNDARIES.any { b ->
            Math.abs(out.thicknessUm - b) <= RawlatexOutput.NEAR_BOUNDARY_TOLERANCE
        }
    }

    val ratio = if (size > 0) usable.size.toDouble() / size.toDouble() else 0.0
    val averagePasses = if (usable.isNotEmpty()) {
        usable.sumOf { it.recommendedPasses }.toDouble() / usable.size
    } else {
        0.0
    }
    val minPasses = usable.minOfOrNull { it.recommendedPasses } ?: 0
    val maxPasses = usable.maxOfOrNull { it.recommendedPasses } ?: 0
    val firstStageCount = histogram[RawlatexStage.BASE] ?: 0
    val lastStageCount = histogram[RawlatexStage.GOLD] ?: 0

    val ratios = histogram.mapValues { entry ->
        if (usable.isNotEmpty()) entry.value.toDouble() / usable.size else 0.0
    }

    return RawlatexStats(
        stageHistogram = histogram,
        usableCount = usable.size,
        invalidCount = invalidCount,
        statusHistogram = statusHistogram,
        dominantStage = dominant,
        nearBoundaryCount = nearCount,
        usableRatio = ratio,
        averagePasses = round2(averagePasses),
        minPasses = minPasses,
        maxPasses = maxPasses,
        totalPasses = usable.sumOf { it.recommendedPasses },
        firstStageCount = firstStageCount,
        lastStageCount = lastStageCount,
        stageRatios = ratios.mapValues { round2(it.value) },
        nearBoundaryRatio = round2(if (usable.isNotEmpty()) nearCount.toDouble() / usable.size else 0.0),
        orderedLabels = RawlatexStage.ORDER.map { it.label }
    )
}

/** 两位小数收口，与 Host 注记口径一致。 */
private fun round2(value: Double): Double = Math.round(value * 100.0) / 100.0
