package io.legado.app.core.host.borestemstep

/**
 * 分阶批次统计：档级分布、工序停留分布、内径均值、晋级缺口均值。
 * 空批返回全零确定对象；只汇总成功条目，失败条目计入拒收台账。
 */
data class StepStats(
    val total: Int,
    val valid: Int,
    val rejected: Int,
    val tierTally: Map<Int, Int>,
    val stageTally: Map<Int, Int>,
    val averageDiameterMm: Double,
    val averageGapMm: Double,
    val totalEstimatedLaborMin: Double,
    val tierRatio: Map<Int, Double>,
    val stageRatio: Map<Int, Double>,
    val rejectedCodeTally: Map<Int, Int>,
)

class BoreStemStepStats {

    /** 汇总一批落档结果。 */
    fun summarize(results: List<StepResult>): StepStats {
        val valid = results.filter { it.ok }
        val rejected = results.filter { !it.ok }
        val tierTally = valid.groupingBy { it.tier }.eachCount()
        val stageTally = valid.groupingBy { it.stageCode }.eachCount()
        // 均值除零保护：空批回退 0.0，避免 0/0 产生 NaN。
        val average = if (valid.isEmpty()) 0.0 else valid.sumOf { it.diameterMm } / valid.size
        val averageGap = if (valid.isEmpty()) 0.0 else
            valid.sumOf { it.advice?.gapToNextMm ?: 0.0 } / valid.size
        // 工时注记合计：按档级标准工时累加，仅作排程对照口径。
        val totalLabor = valid.sumOf { TIER_LABOR_NOTES[it.tier] ?: 0.0 }
        // 档级占比：以成功条目为分母；空批各档占比回退空表，避免除零。
        val ratio: Map<Int, Double> = if (valid.isEmpty()) {
            emptyMap()
        } else {
            tierTally.mapValues { (_, count) -> count.toDouble() / valid.size }
        }
        // 工序占比：与档级占比同口径，便于对照工序停留是否集中。
        val stageRatio: Map<Int, Double> = if (valid.isEmpty()) {
            emptyMap()
        } else {
            stageTally.mapValues { (_, count) -> count.toDouble() / valid.size }
        }
        val rejectedTally = rejected.groupingBy { it.errorCode }.eachCount()
        return StepStats(
            total = results.size,
            valid = valid.size,
            rejected = rejected.size,
            tierTally = tierTally,
            stageTally = stageTally,
            averageDiameterMm = average,
            averageGapMm = averageGap,
            totalEstimatedLaborMin = totalLabor,
            tierRatio = ratio,
            stageRatio = stageRatio,
            rejectedCodeTally = rejectedTally,
        )
    }

    /** 完工档（IV）占比：衡量批次气道达标面；空批回退 0.0。 */
    fun finishedRatio(stats: StepStats): Double {
        if (stats.valid == 0) return 0.0
        val finished = stats.tierTally[4] ?: 0
        return finished.toDouble() / stats.valid
    }

    /** 拒收率：失败条目占整批比例；空批回退 0.0。 */
    fun rejectRatio(stats: StepStats): Double {
        if (stats.total == 0) return 0.0
        return stats.rejected.toDouble() / stats.total
    }

    /** 指定档级占比：查无该档回退 0.0，供分档趋势对照。 */
    fun tierRatioOf(stats: StepStats, tier: Int): Double {
        return stats.tierRatio[tier] ?: 0.0
    }

    /** 拒收条目里某错误码占比：无拒收回退 0.0。 */
    fun rejectedCodeRatio(stats: StepStats, code: Int): Double {
        if (stats.rejected == 0) return 0.0
        val count = stats.rejectedCodeTally[code] ?: 0
        return count.toDouble() / stats.rejected
    }

    /** 指定档级标准工时注记：查无回退 0.0，供分档排程对照。 */
    fun laborForTier(tier: Int): Double {
        return TIER_LABOR_NOTES[tier] ?: 0.0
    }

    /** 工序名反查：码 → 工序名，查无回退空串，避免调用方取到 null。 */
    fun stageLabelOf(stageCode: Int): String {
        return STAGE_LABELS[stageCode] ?: ""
    }
}
