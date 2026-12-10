package io.legado.app.core.host.throwingstep

/**
 * 拉坯分阶汇总统计。
 *
 * 用途：统计一批坯件落在各工序的数量、临界边界件数量与失败件数量，
 * 便于看工序堵点（某一档堆积过多说明该道工序产能不足）。
 * 纯函数聚合，无内部可变状态，重复调用结果一致。
 */
data class ThrowingStepStats(
    val total: Int,
    val validCount: Int,
    val clayKneadCount: Int,
    val wheelThrowCount: Int,
    val trimCount: Int,
    val glazeApplyCount: Int,
    val kilnLoadCount: Int,
    val clayKneadPercent: Double,
    val wheelThrowPercent: Double,
    val trimPercent: Double,
    val glazeApplyPercent: Double,
    val kilnLoadPercent: Double,
    val bottleneckLabel: String,
    val boundaryHitCount: Int,
    val boundaryPercent: Double,
    val errorCount: Int
) {
    companion object {
        /** 空批兜底：全零对象，禁止返回 null。 */
        val EMPTY = ThrowingStepStats(
            total = 0,
            validCount = 0,
            clayKneadCount = 0,
            wheelThrowCount = 0,
            trimCount = 0,
            glazeApplyCount = 0,
            kilnLoadCount = 0,
            clayKneadPercent = 0.0,
            wheelThrowPercent = 0.0,
            trimPercent = 0.0,
            glazeApplyPercent = 0.0,
            kilnLoadPercent = 0.0,
            bottleneckLabel = "",
            boundaryHitCount = 0,
            boundaryPercent = 0.0,
            errorCount = 0
        )
    }
}

/** 分阶结果聚合器。 */
class ThrowingStepStatsAggregator {

    /**
     * 汇总一批分阶结果。
     *
     * 口径：失败件只计入 errorCount，不落入任何工序档；
     * 边界件在计入所属工序的同时，单独累计到 boundaryHitCount，便于复核。
     */
    fun summarize(items: List<ThrowingStepModel>): ThrowingStepStats {
        if (items.isEmpty()) return ThrowingStepStats.EMPTY

        var knead = 0
        var wheel = 0
        var trim = 0
        var glaze = 0
        var kiln = 0
        var boundary = 0
        var errors = 0

        for (item in items) {
            if (!item.isValid) {
                errors++
                continue
            }
            when (ThrowingStage.byIndex(item.stageIndex)) {
                ThrowingStage.CLAY_KNEAD -> knead++
                ThrowingStage.WHEEL_THROW -> wheel++
                ThrowingStage.TRIM -> trim++
                ThrowingStage.GLAZE_APPLY -> glaze++
                ThrowingStage.KILN_LOAD -> kiln++
            }
            if (item.boundaryHit) boundary++
        }

        val validTotal = knead + wheel + trim + glaze + kiln
        val pct: (Int) -> Double = { count ->
            if (validTotal == 0) 0.0 else count.toDouble() / validTotal * 100.0
        }
        val bottleneck = listOf(
            ThrowingStage.CLAY_KNEAD to knead,
            ThrowingStage.WHEEL_THROW to wheel,
            ThrowingStage.TRIM to trim,
            ThrowingStage.GLAZE_APPLY to glaze,
            ThrowingStage.KILN_LOAD to kiln
        ).maxByOrNull { it.second }?.first?.label ?: ""
        val boundaryPct = if (items.isEmpty()) 0.0 else boundary.toDouble() / items.size * 100.0

        return ThrowingStepStats(
            total = items.size,
            validCount = validTotal,
            clayKneadCount = knead,
            wheelThrowCount = wheel,
            trimCount = trim,
            glazeApplyCount = glaze,
            kilnLoadCount = kiln,
            clayKneadPercent = pct(knead),
            wheelThrowPercent = pct(wheel),
            trimPercent = pct(trim),
            glazeApplyPercent = pct(glaze),
            kilnLoadPercent = pct(kiln),
            bottleneckLabel = bottleneck,
            boundaryHitCount = boundary,
            boundaryPercent = boundaryPct,
            errorCount = errors
        )
    }

    /** 取指定工序的件数，供报表按档查询。 */
    fun countByStage(items: List<ThrowingStepModel>, stage: ThrowingStage): Int {
        return items.count { it.isValid && it.stageIndex == stage.index }
    }

    /** 边界件占全批的百分比；空批返回 0，避免除零。 */
    fun boundaryRatio(items: List<ThrowingStepModel>): Double {
        if (items.isEmpty()) return 0.0
        val hit = items.count { it.boundaryHit }
        return hit.toDouble() / items.size * 100.0
    }
}
