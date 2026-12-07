package io.legado.app.core.host.sugarmillstep

/**
 * 熬煮分阶批次汇总：统计各阶落入条数、各阶平均锤度与主落阶。
 *
 * 为什么单独成层：单锅判阶在 Host，一炉多锅的落阶分布在 Stats，
 * 两层分开后，改判阶口径不会牵动汇总逻辑。
 * 适用条件：只统计 isValid 的模型，非法锤度计入未定阶数但不进平均。
 */
data class SugarmillStepBatchStats(
    val countsByStage: Map<Int, Int>,
    val avgBrixByStage: Map<Int, Double>,
    val validCount: Int,
    val invalidCount: Int,
    val dominantStage: Int
) {

    companion object {
        /** 空批次兜底：计数空表、主阶归未定阶，保证汇总永不 null。 */
        fun empty(): SugarmillStepBatchStats =
            SugarmillStepBatchStats(emptyMap(), emptyMap(), 0, 0, 0)
    }
}

/**
 * 分阶汇总主持。
 * 聚合口径：各阶锤度先求和再除以该阶条数，得到阶内平均；
 * 主落阶取条数最多的一阶，并列时取阶号靠前者（熬煮顺序在前的优先记）。
 */
object SugarmillStepStats {

    fun summarize(models: List<SugarmillStepModel>): SugarmillStepBatchStats {
        if (models.isEmpty()) return SugarmillStepBatchStats.empty()

        val counts = HashMap<Int, Int>()
        val sums = HashMap<Int, Double>()
        var valid = 0
        var invalid = 0

        for (model in models) {
            if (!model.isValid) {
                invalid += 1
                continue
            }
            valid += 1
            val code = model.stageCode
            counts[code] = (counts[code] ?: 0) + 1
            sums[code] = (sums[code] ?: 0.0) + model.brix
        }

        val avg = HashMap<Int, Double>()
        for ((code, sum) in sums) {
            val n = counts[code] ?: 1
            avg[code] = if (n > 0) sum / n else 0.0
        }

        val dominant = dominantStage(counts)
        return SugarmillStepBatchStats(
            countsByStage = counts,
            avgBrixByStage = avg,
            validCount = valid,
            invalidCount = invalid,
            dominantStage = dominant
        )
    }

    /** 主落阶：条数并列时取阶号小者，保证同输入两次汇总结果一致（幂等）。 */
    private fun dominantStage(counts: Map<Int, Int>): Int {
        var bestCode = 0
        var bestCount = 0
        for ((code, count) in counts) {
            if (count > bestCount || (count == bestCount && code < bestCode)) {
                bestCode = code
                bestCount = count
            }
        }
        return bestCode
    }

    /**
     * 某阶落入条数；无记录返回零，调用方不必再判空表。
     */
    fun countOf(stats: SugarmillStepBatchStats, stageCode: Int): Int {
        return stats.countsByStage[stageCode] ?: 0
    }

    /**
     * 工序推进度：已越过的阶数占总阶数之比。
     * 为什么按主落阶算：一炉糖以当前所处最高阶代表推进位置，
     * 未开熬（无合格料）时进度为零，不做除零。
     */
    fun progressRatio(stats: SugarmillStepBatchStats): Double {
        if (stats.dominantStage == 0) return 0.0
        return stats.dominantStage.toDouble() / SugarmillStepModel.STAGE_READY
    }

    /** 合法落阶占比：判断本炉里废锤度多不多；无记录时为零。 */
    fun validRatio(stats: SugarmillStepBatchStats): Double {
        val total = stats.validCount + stats.invalidCount
        if (total == 0) return 0.0
        return stats.validCount.toDouble() / total
    }

    /** 各阶条数占比：阶号到占比的映射，空阶占比为零。 */
    fun stageShare(stats: SugarmillStepBatchStats): Map<Int, Double> {
        if (stats.validCount == 0) return emptyMap()
        return stats.countsByStage.mapValues { (_, count) ->
            count.toDouble() / stats.validCount
        }
    }

    /**
     * 工序覆盖阶数：本炉落阶出现过几个不同阶段。
     * 理由：只看主落阶看不出有没有走完全程，覆盖阶数配合进度一起看才完整。
     */
    fun coveredStageCount(stats: SugarmillStepBatchStats): Int {
        return stats.countsByStage.size
    }

    /**
     * 估算本炉已耗火候：按出现过的阶各计一段经验时长。
     * 口径：同一阶重复出现只计一段，避免长时间停在一阶被重复计时；
     * 时长取自 Host 阶表，汇总层不另设一套常数。
     */
    fun estimatedDurationMinutes(stats: SugarmillStepBatchStats): Int {
        var total = 0
        for (code in stats.countsByStage.keys) {
            total += SugarmillStepHost.durationMinutes(code)
        }
        return total
    }

    /**
     * 平均锤度：全部合格模型的锤度均值。
     * 为什么另算均值而不只看阶内平均：阶内平均只反映单阶疏密，
     * 全局均值用于和上一炉对照，判断本炉整体熬到了什么浓度。
     */
    fun averageBrix(models: List<SugarmillStepModel>): Double {
        val valid = models.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.brix }.average()
    }

    /** 本炉是否走完整程：五阶全覆盖视为走完。 */
    fun completedWholeChain(stats: SugarmillStepBatchStats): Boolean {
        return stats.countsByStage.keys.containsAll(
            listOf(
                SugarmillStepModel.STAGE_CLEAR,
                SugarmillStepModel.STAGE_FOAM,
                SugarmillStepModel.STAGE_DENSE,
                SugarmillStepModel.STAGE_GRAIN,
                SugarmillStepModel.STAGE_READY
            )
        )
    }
}
