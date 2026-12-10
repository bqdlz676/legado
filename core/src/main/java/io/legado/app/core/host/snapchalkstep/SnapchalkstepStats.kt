package io.legado.app.core.host.snapchalkstep

/**
 * 分阶批次汇总：统计各工序阶落档条数、线径范围与无序链占比。
 * 只读聚合；空批次返回零值视图，字段不出现裸 null 或裸无穷。
 */
data class SnapchalkstepBatchStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val stageCounts: Map<Int, Int>,
    val minDiameter: Double,
    val maxDiameter: Double,
    val boundaryCount: Int
)

/**
 * 汇总宿主：接收落阶结果列表，输出批次统计。
 * 与 Host 解耦：Host 负责判定，Stats 只计数，判定口径调整不影响汇总结构。
 */
class SnapchalkstepStats {

    /** 逐档计数：合法结果按工序下标入桶，非法结果只计入 invalidCount。 */
    fun summarize(results: List<SnapchalkstepResult>): SnapchalkstepBatchStats {
        var valid = 0
        var invalid = 0
        var minDia = Double.POSITIVE_INFINITY
        var maxDia = Double.NEGATIVE_INFINITY
        var boundary = 0
        val counts = mutableMapOf<Int, Int>()

        for (result in results) {
            if (result.ok) {
                valid += 1
                counts[result.stageIndex] = (counts[result.stageIndex] ?: 0) + 1
                if (result.diameter < minDia) {
                    minDia = result.diameter
                }
                if (result.diameter > maxDia) {
                    maxDia = result.diameter
                }
                if (result.boundaryHit) {
                    boundary += 1
                }
            } else {
                invalid += 1
            }
        }

        if (results.isEmpty() || valid == 0) {
            minDia = 0.0
            maxDia = 0.0
        }
        return SnapchalkstepBatchStats(
            total = results.size,
            validCount = valid,
            invalidCount = invalid,
            stageCounts = counts.toMap(),
            minDiameter = minDia,
            maxDiameter = maxDia,
            boundaryCount = boundary
        )
    }

    /** 指定工序阶的落档条数；未出现记 0。 */
    fun countOf(stats: SnapchalkstepBatchStats, stage: SnapchalkstepStage): Int {
        return stats.stageCounts[stage.index] ?: 0
    }

    /** 线径跨度：最大减最小；空批次或全非法返回 0。 */
    fun diameterSpan(stats: SnapchalkstepBatchStats): Double {
        if (stats.validCount == 0) {
            return 0.0
        }
        return stats.maxDiameter - stats.minDiameter
    }

    /** 边界命中占比：压边界条数占合法条数比例；无合法样本返回 0，避免除零。 */
    fun boundaryRatio(stats: SnapchalkstepBatchStats): Double {
        if (stats.validCount == 0) {
            return 0.0
        }
        return stats.boundaryCount.toDouble() / stats.validCount
    }

    /** 汇总多条工序链的有序条数占比；链列表为空返回 0。 */
    fun orderedRatio(sequences: List<SnapchalkstepSequenceResult>): Double {
        if (sequences.isEmpty()) {
            return 0.0
        }
        val ordered = sequences.count { it.ordered }
        return ordered.toDouble() / sequences.size
    }

    /** 落档最多的工序阶；空批次返回 null 由调用方兜底，不伪造首阶。 */
    fun dominantStage(stats: SnapchalkstepBatchStats): SnapchalkstepStage? {
        if (stats.validCount == 0) return null
        val top = stats.stageCounts.maxByOrNull { it.value } ?: return null
        return SnapchalkstepStage.byIndex(top.key)
    }

    /** 各工序阶条数转标签注记：“取线:2；蘸墨:1”，空批次返回空串。 */
    fun stageDigest(stats: SnapchalkstepBatchStats): String {
        if (stats.stageCounts.isEmpty()) return "无条目"
        return stats.stageCounts.entries.joinToString("；") { (index, count) ->
            val label = SnapchalkstepStage.byIndex(index)?.label ?: "未知阶"
            "$label:$count"
        }
    }

    /** 合法样本占比：合法条数除以批次总数；空批次返回 0。 */
    fun validRatio(stats: SnapchalkstepBatchStats): Double {
        if (stats.total == 0) return 0.0
        return stats.validCount.toDouble() / stats.total
    }
}
