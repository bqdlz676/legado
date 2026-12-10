package io.legado.app.core.host.stemcrackblank

/**
 * 兜底批次统计：六分支计数、归一尺寸均值、夹紧方向计数与夹紧比例。
 */
data class BlankStats(
    val total: Int,
    val caseTally: Map<Int, Int>,
    val clampedCount: Int,
    val lowerClampCount: Int,
    val upperClampCount: Int,
    val fallbackCount: Int,
    val averageDiameterMm: Double,
    val averageDepthMm: Double,
    val averageStemMm: Double,
)

class StemCrackBlankStats {

    /** 汇总归一结果；空批回退全零。 */
    fun summarize(canonicals: List<BlankCanonical>): BlankStats {
        val caseTally = canonicals.groupingBy { it.caseCode }.eachCount()
        val clampedCount = canonicals.count { it.clamped }
        // 按动作方向分向计数：下限修正、上限修正、回退标称分别归集，便于判断脏数据偏向。
        var lower = 0
        var upper = 0
        var fallback = 0
        canonicals.forEach { canonical ->
            canonical.actions.forEach { action ->
                when (action.action) {
                    BlankAction.CLAMP_LOWER -> lower += 1
                    BlankAction.CLAMP_UPPER -> upper += 1
                    BlankAction.FALLBACK_DEFAULT -> fallback += 1
                    BlankAction.NONE -> Unit
                }
            }
        }
        // 均值除零保护：空批回退 0.0，避免 0/0 产生 NaN。
        val averageDiameter = if (canonicals.isEmpty()) 0.0 else canonicals.sumOf { it.diameterMm } / canonicals.size
        val averageDepth = if (canonicals.isEmpty()) 0.0 else canonicals.sumOf { it.depthMm } / canonicals.size
        val averageStem = if (canonicals.isEmpty()) 0.0 else canonicals.sumOf { it.stemLengthMm } / canonicals.size
        return BlankStats(
            total = canonicals.size,
            caseTally = caseTally,
            clampedCount = clampedCount,
            lowerClampCount = lower,
            upperClampCount = upper,
            fallbackCount = fallback,
            averageDiameterMm = averageDiameter,
            averageDepthMm = averageDepth,
            averageStemMm = averageStem,
        )
    }

    /** 某分支占比：空批回退 0.0；按 caseCode 查询。 */
    fun caseRatio(stats: BlankStats, caseCode: Int): Double {
        if (stats.total == 0) return 0.0
        val count = stats.caseTally[caseCode] ?: 0
        return count.toDouble() / stats.total
    }

    /** 夹紧比例：被修正条目占比；衡量脏数据偏离口径的程度。 */
    fun clampedRatio(stats: BlankStats): Double {
        if (stats.total == 0) return 0.0
        return stats.clampedCount.toDouble() / stats.total
    }

    /** 下限修正动作占比：所有动作记录为分母；空批回退 0.0。 */
    fun lowerClampRatio(stats: BlankStats): Double {
        val totalActions = stats.lowerClampCount + stats.upperClampCount + stats.fallbackCount
        if (totalActions == 0) return 0.0
        return stats.lowerClampCount.toDouble() / totalActions
    }

    /** 标称偏离均值：归一值与缺省标称的绝对差平均；空批回退 0.0，衡量兜底件偏离程度。 */
    fun deviationFromDefault(canonicals: List<BlankCanonical>): Double {
        if (canonicals.isEmpty()) return 0.0
        val total = canonicals.sumOf {
            kotlin.math.abs(it.diameterMm - BLANK_DEFAULT_DIAMETER) +
                kotlin.math.abs(it.depthMm - BLANK_DEFAULT_DEPTH) +
                kotlin.math.abs(it.stemLengthMm - BLANK_DEFAULT_STEM)
        }
        return total / canonicals.size
    }

    /** 回退标称动作占比：动作记录中回退方向的比例；空批回退 0.0。 */
    fun fallbackRatio(stats: BlankStats): Double {
        val totalActions = stats.lowerClampCount + stats.upperClampCount + stats.fallbackCount
        if (totalActions == 0) return 0.0
        return stats.fallbackCount.toDouble() / totalActions
    }
}
