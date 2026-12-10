package io.legado.app.core.host.lashjointstep

/**
 * 扎排分阶汇总 Stats（lashjointstep）。
 *
 * 统计一批竹料在五道工序阶的分布：各阶根数、各阶平均竹径、整体平均竹径与非法计数。
 * 为什么按阶聚合：排程要知道哪一阶压料最多，备料与加人都按阶调度，口径集中在此类。
 */

/** 分阶汇总结果；空批时计数为 0、均值为 0.0，映射表为空，不抛异常。 */
data class LashJointStepStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val countsByStage: Map<Int, Int>,
    val meanByStage: Map<Int, Double>,
    val overallMeanCm: Double,
) {
    companion object {
        /** 空批兜底。 */
        fun empty(): LashJointStepStats =
            LashJointStepStats(0, 0, 0, emptyMap(), emptyMap(), 0.0)
    }
}

object LashJointStepStatsHost {

    /**
     * 聚合一批分阶结果。
     *
     * 口径：合法结果计入对应工序阶；非法结果只计入 invalid，不进任何阶的均值，
     * 以免负径或 NaN 把阶内平均拉偏。各阶均值 = 该阶竹径合计 / 该阶根数。
     */
    fun summarize(results: List<LashJointStepResult>): LashJointStepStats {
        if (results.isEmpty()) return LashJointStepStats.empty()

        var valid = 0
        var invalid = 0
        var diameterSum = 0.0
        val counts = HashMap<Int, Int>()
        val sums = HashMap<Int, Double>()

        for (result in results) {
            if (result.errorCode != LashJointStepResult.CODE_OK) {
                invalid += 1
                continue
            }
            valid += 1
            diameterSum += result.diameterCm
            counts[result.stageCode] = (counts[result.stageCode] ?: 0) + 1
            sums[result.stageCode] = (sums[result.stageCode] ?: 0.0) + result.diameterCm
        }

        val means = HashMap<Int, Double>()
        for ((code, sum) in sums) {
            val n = counts[code] ?: 0
            means[code] = if (n > 0) sum / n else 0.0
        }

        val overallMean = if (valid > 0) diameterSum / valid else 0.0
        return LashJointStepStats(
            total = results.size,
            valid = valid,
            invalid = invalid,
            countsByStage = counts,
            meanByStage = means,
            overallMeanCm = overallMean,
        )
    }

    /** 指定工序阶的根数；该阶无料返回 0。 */
    fun countOfStage(results: List<LashJointStepResult>, stage: LashJointStage): Int {
        val stats = summarize(results)
        return stats.countsByStage[stage.order] ?: 0
    }

    /** 各阶耗工合计（工分）：按该阶每根耗工 × 阶内根数；非法结果不计工。 */
    fun laborByStage(results: List<LashJointStepResult>): Map<Int, Double> {
        val labor = HashMap<Int, Double>()
        for (result in results) {
            if (result.errorCode != LashJointStepResult.CODE_OK) continue
            val stage = LashJointStage.byOrder(result.stageCode) ?: continue
            val cost = LashJointStepHost.estimateLabor(stage, 1)
            labor[result.stageCode] = (labor[result.stageCode] ?: 0.0) + cost
        }
        return labor
    }

    /** 整批耗工合计（工分）。 */
    fun laborTotal(results: List<LashJointStepResult>): Double =
        laborByStage(results).values.sum()

    /** 压料最多的工序阶；空批或全非法返回 null。 */
    fun bottleneckStage(results: List<LashJointStepResult>): LashJointStage? =
        LashJointStepHost.bottleneck(results)

    /** 非法结果占比；空批返回 0.0，禁除零。 */
    fun invalidRatio(results: List<LashJointStepResult>): Double {
        if (results.isEmpty()) return 0.0
        val stats = summarize(results)
        return stats.invalid.toDouble() / stats.total
    }

    /** 每条合法料平均耗工（工分/条）；无合法料返回 0.0，禁除零。 */
    fun avgLaborPerResult(results: List<LashJointStepResult>): Double {
        val stats = summarize(results)
        if (stats.valid == 0) return 0.0
        return laborTotal(results) / stats.valid
    }

    /** 单位耗工走完的料数（条/工分）；无耗工返回 0.0，禁除零。 */
    fun launchedPerLabor(results: List<LashJointStepResult>): Double {
        val labor = laborTotal(results)
        if (labor <= 0.0) return 0.0
        val launched = countOfStage(results, LashJointStage.LAUNCH)
        return launched / labor
    }

    /** 各阶分布的有序列表（阶名, 根数），按工序序号排列；空批返回空表。 */
    fun stageDistribution(results: List<LashJointStepResult>): List<Pair<String, Int>> {
        val stats = summarize(results)
        return LashJointStage.values().map { stage ->
            stage.title to (stats.countsByStage[stage.order] ?: 0)
        }
    }

    /** 指定工序阶的平均竹径；该阶无料返回 0.0，禁除零。 */
    fun meanDiameterOfStage(results: List<LashJointStepResult>, stage: LashJointStage): Double {
        val inStage = results.filter {
            it.errorCode == LashJointStepResult.CODE_OK && it.stageCode == stage.order
        }
        if (inStage.isEmpty()) return 0.0
        return inStage.map { it.diameterCm }.average()
    }

    /** 每走完一条料平均耗工（工分/条）；无下水料返回 0.0，禁除零。 */
    fun laborPerLaunch(results: List<LashJointStepResult>): Double {
        val launched = countOfStage(results, LashJointStage.LAUNCH)
        val labor = laborTotal(results)
        if (launched == 0 || labor <= 0.0) return 0.0
        return labor / launched
    }

    /** 工序链走完率：下水阶根数 / 合法根数；无合法料返回 0.0，禁除零。 */
    fun launchRatio(results: List<LashJointStepResult>): Double {
        val stats = summarize(results)
        if (stats.valid == 0) return 0.0
        val launched = stats.countsByStage[LashJointStage.LAUNCH.order] ?: 0
        return launched.toDouble() / stats.valid
    }
}
