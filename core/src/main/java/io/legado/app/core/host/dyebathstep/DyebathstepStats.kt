package io.legado.app.core.host.dyebathstep

/**
 * 分阶批量汇总：一组批次落阶结果的阶位分布、平均次数与边界命中计数。
 * 空列表返回全零统计；非法入参只进无效计数，不参与阶位分布与均值。
 */

/** 汇总结果：perStage 键为五阶枚举，未出现的阶位计数为 0，保证五键齐全 */
data class StepStats(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val perStage: Map<DyeStage, Int>,
    val meanDips: Double,
    val boundaryHits: Int
)

class DyebathstepStats {

    /** 主入口：对分阶结果列表做分布汇总；空列表回全零统计，非法条目只进无效计数、不进阶位分布。 */
    fun summarize(results: List<StepResult>): StepStats {
        if (results.isEmpty()) {
            return zeroStats()
        }

        val counter = mutableMapOf<DyeStage, Int>()
        // 先把五阶都置 0，保证上游遍历枚举时不会缺键
        for (stage in DyeStage.values()) {
            counter[stage] = 0
        }

        var valid = 0
        var invalid = 0
        var boundary = 0
        var dipSum = 0.0

        for (result in results) {
            if (result.errorCode != StepCode.OK) {
                invalid++
                continue
            }
            valid++
            counter[result.stage] = (counter[result.stage] ?: 0) + 1
            dipSum += result.dips
            if (result.boundaryHit) {
                boundary++
            }
        }

        // 有效条数为 0 时均值回 0，避免除零
        val mean = if (valid > 0) dipSum / valid else 0.0

        return StepStats(
            total = results.size,
            validCount = valid,
            invalidCount = invalid,
            perStage = counter,
            meanDips = mean,
            boundaryHits = boundary
        )
    }

    /** 单阶计数反查：从汇总结果里取某一阶的批次数量 */
    fun countOf(stats: StepStats, stage: DyeStage): Int {
        return stats.perStage[stage] ?: 0
    }

    /** 无效占比：无效条数占总数；总数为 0 时回 0，不做除法 */
    fun invalidRatio(stats: StepStats): Double {
        return if (stats.total > 0) stats.invalidCount.toDouble() / stats.total else 0.0
    }

    /** 阶位分布占比：每阶条数 ÷ 有效条数；有效为 0 回 0 */
    fun stageRatio(stats: StepStats, stage: DyeStage): Double {
        if (stats.validCount <= 0) return 0.0
        return countOf(stats, stage).toDouble() / stats.validCount
    }

    /** 各阶平均次数：阶位到均值的映射；该阶无条目回 0，逐阶对账时不必再判空映射。 */
    fun averageByStage(results: List<StepResult>): Map<DyeStage, Double> {
        val sum = mutableMapOf<DyeStage, Double>()
        val cnt = mutableMapOf<DyeStage, Int>()
        for (r in results) {
            if (r.errorCode != StepCode.OK) continue
            sum[r.stage] = (sum[r.stage] ?: 0.0) + r.dips
            cnt[r.stage] = (cnt[r.stage] ?: 0) + 1
        }
        val out = mutableMapOf<DyeStage, Double>()
        for (stage in DyeStage.values()) {
            val c = cnt[stage] ?: 0
            out[stage] = if (c > 0) (sum[stage] ?: 0.0) / c else 0.0
        }
        return out
    }

    /** 边界清单反查：四条边界值，供排程表标注临界批次 */
    fun boundaryList(): List<Double> = StepBoundaries.all()

    /** 总浸染次数：只累加有效条目；非法脏值不进合计，避免负次数或 NaN 拉偏批次总览。 */
    fun totalDips(results: List<StepResult>): Double {
        return results.filter { it.errorCode == StepCode.OK }.sumOf { it.dips }
    }

    /** 有效占比：有效条数 ÷ 总数；总数 0 回 0 */
    fun validRatio(stats: StepStats): Double {
        return if (stats.total > 0) stats.validCount.toDouble() / stats.total else 0.0
    }

    /** 末阶条数反查：固色阶段批次数量；台账直接问末阶收口进度，不必遍历五阶计数。 */
    fun fixingCount(stats: StepStats): Int {
        return countOf(stats, DyeStage.FIXING)
    }

    /** 零值统计构造：空态与退化路径共用，五阶计数均为 0 */
    private fun zeroStats(): StepStats {
        val empty = mutableMapOf<DyeStage, Int>()
        for (stage in DyeStage.values()) {
            empty[stage] = 0
        }
        return StepStats(
            total = 0,
            validCount = 0,
            invalidCount = 0,
            perStage = empty,
            meanDips = 0.0,
            boundaryHits = 0
        )
    }
}
