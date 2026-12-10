package io.legado.app.core.host.evapstep

/**
 * 阶段批次统计：分布计数、各阶平均浓度、踩线样本数；
 * 空批次与全非法批次都出确定对象，除法先判分母，不抛异常。
 */
class EvapStepStats {

    /**
     * 五阶分布：按枚举顺序出五行，缺阶补零；
     * 为什么缺阶补零：排产看板要固定五档位置，缺阶不列会让档位错位。
     */
    fun distribution(samples: List<StepSample>): List<StepDistributionRow> {
        val host = EvapStepHost()
        val results = samples.map { host.classifySample(it) }
        val valid = results.filter { it.errorCode == STEP_OK }
        val total = valid.size
        val rows = mutableListOf<StepDistributionRow>()
        for (stage in CrystallStage.values()) {
            val count = valid.count { it.stage == stage }
            val ratio = if (total > 0) count.toDouble() / total else 0.0
            rows.add(StepDistributionRow(stage, count, ratio))
        }
        return rows
    }

    /** 各阶平均浓度：只取合法样本，非法浓度不进入任何一阶的均值；该阶无样本记 0，避免空池除零。 */
    fun avgConcentrationByStage(samples: List<StepSample>): Map<CrystallStage, Double> {
        val host = EvapStepHost()
        val valid = samples.map { host.classifySample(it) }
            .filter { it.errorCode == STEP_OK }
        val out = LinkedHashMap<CrystallStage, Double>()
        for (stage in CrystallStage.values()) {
            val pool = valid.filter { it.stage == stage }
            out[stage] = if (pool.isEmpty()) 0.0 else pool.map { it.concentration }.average()
        }
        return out
    }

    /** 踩线样本数：恰在四档边界上的合法样本；用于提醒“边界池优先巡池”。 */
    fun boundaryHitCount(samples: List<StepSample>): Int {
        val host = EvapStepHost()
        return samples.count { host.classifySample(it).onBoundary }
    }

    /** 非法样本数：负浓度与非有限值合计；分布统计时已剔除，这里单独报账。 */
    fun invalidCount(samples: List<StepSample>): Int {
        val host = EvapStepHost()
        return samples.count { host.classifySample(it).errorCode != STEP_OK }
    }

    /**
     * 最集中阶：样本最多的那一阶；并列时按枚举序号靠前的胜出，保证结果确定；
     * 空批次回退初卤，不返回空值。
     */
    fun dominantStage(samples: List<StepSample>): CrystallStage {
        val rows = distribution(samples)
        return rows.maxWithOrNull(compareByDescending<StepDistributionRow> { it.count }
            .thenBy { it.stage.code })?.stage ?: CrystallStage.INITIAL
    }

    /** 相邻采样趋势计数：按样本顺序逐条对比，UNKNOWN 单列；供判断卤水整体走向。 */
    fun trendTally(samples: List<StepSample>): Map<Trend, Int> {
        val host = EvapStepHost()
        val tally = LinkedHashMap<Trend, Int>()
        if (samples.size < 2) return tally
        for (i in 1 until samples.size) {
            val t = host.trend(samples[i - 1].concentration, samples[i].concentration)
            tally[t] = (tally[t] ?: 0) + 1
        }
        return tally
    }

    /** 各阶距下一档边界的平均差值；该阶无样本记 0。 */
    fun avgGapByStage(samples: List<StepSample>): List<StageGapRow> {
        val host = EvapStepHost()
        val valid = samples.map { host.classifySample(it) }
            .filter { it.errorCode == STEP_OK }
        return CrystallStage.values().map { stage ->
            val pool = valid.filter { it.stage == stage }
            val avg = if (pool.isEmpty()) 0.0 else pool.map { host.gapToNextBoundary(it.concentration) }.average()
            StageGapRow(stage, avg)
        }
    }

    /** 非法样本编号清单：排产补录时按单追回，不把非法样本混进合法分布。 */
    fun invalidSampleIds(samples: List<StepSample>): List<String> {
        val host = EvapStepHost()
        return samples.filter { host.classifySample(it).errorCode != STEP_OK }.map { it.id }
    }

    /** 已覆盖阶数：批次里出现过的不同阶段个数；用于判断批次是否跨度完整。 */
    fun coveredStageCount(samples: List<StepSample>): Int {
        val host = EvapStepHost()
        return samples.map { host.classifySample(it) }
            .filter { it.errorCode == STEP_OK }
            .distinctBy { it.stage.code }
            .size
    }

    /** 临近起盐池数：满晶与起盐两阶合计；这部分要优先排收池劳力。 */
    fun maturePoolCount(samples: List<StepSample>): Int {
        val host = EvapStepHost()
        return samples.count {
            val r = host.classifySample(it)
            r.errorCode == STEP_OK && (r.stage == CrystallStage.FULL || r.stage == CrystallStage.SALTING)
        }
    }

    /** 阶段行动看板：五阶按序号出建议行，缺阶也保留位置，便于看板固定布局。 */
    fun actionBoard(): List<StageAdvice> {
        val host = EvapStepHost()
        return CrystallStage.values().map { host.adviceFor(it) }
    }

    /** 合法浓度区间：最低与最高浓度；无合法样本返回 0,0。 */
    fun concentrationSpan(samples: List<StepSample>): Pair<Double, Double> {
        val host = EvapStepHost()
        val valid = samples.map { host.classifySample(it) }
            .filter { it.errorCode == STEP_OK }
            .map { it.concentration }
        if (valid.isEmpty()) return Pair(0.0, 0.0)
        return Pair(valid.minOrNull() ?: 0.0, valid.maxOrNull() ?: 0.0)
    }

    /** 起盐阶池数：已到起盐阶的合法样本；这部分直接排收池，不再护池养晶。 */
    fun saltingPoolCount(samples: List<StepSample>): Int {
        val host = EvapStepHost()
        return samples.count {
            host.classifySample(it).stage == CrystallStage.SALTING
        }
    }

    /** 批次平均距边界差值：全部合法样本距下一档边界的平均 g/L；无样本记 0。 */
    fun avgGapToNext(samples: List<StepSample>): Double {
        val host = EvapStepHost()
        val valid = samples.map { host.classifySample(it) }
            .filter { it.errorCode == STEP_OK }
        if (valid.isEmpty()) return 0.0
        return valid.map { host.gapToNextBoundary(it.concentration) }.average()
    }
}
