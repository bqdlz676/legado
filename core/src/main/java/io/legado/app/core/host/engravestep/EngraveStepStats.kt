package io.legado.app.core.host.engravestep

/**
 * 残泐阶批量统计：分布、主导阶、可读/残损拆分、平均可读率与边界等值条数。
 *
 * 适用条件：一批碑刻落阶结论的复盘；空列表返回零值统计，不抛异常。
 */
data class EngraveStepStats(
    val total: Int,
    val knownCount: Int,
    val unknownCount: Int,
    val readableCount: Int,
    val damagedCount: Int,
    val distribution: Map<EngraveStep, Int>,
    val distributionPercent: Map<EngraveStep, Double>,
    val dominant: EngraveStep,
    val best: EngraveStep,
    val worst: EngraveStep,
    val meanRate: Double,
    val avgLevel: Double,
    val levelSpread: Int,
    val boundaryTieCount: Int
) {
    companion object {
        /** 空态零值：分布为空、主导阶为 UNKNOWN、均值为零。 */
        val EMPTY: EngraveStepStats = EngraveStepStats(
            total = 0,
            knownCount = 0,
            unknownCount = 0,
            readableCount = 0,
            damagedCount = 0,
            distribution = emptyMap(),
            distributionPercent = emptyMap(),
            dominant = EngraveStep.UNKNOWN,
            best = EngraveStep.UNKNOWN,
            worst = EngraveStep.UNKNOWN,
            meanRate = 0.0,
            avgLevel = 0.0,
            levelSpread = 0,
            boundaryTieCount = 0
        )
    }

    /** 未定占比：总条目为零时取零，避免 0/0。 */
    val unknownRatio: Double
        get() = if (total == 0) 0.0 else unknownCount.toDouble() / total

    /** 可读占比：在已知落阶条目里统计，未定样本不拉低可读口径。 */
    val readableRatio: Double
        get() = if (knownCount == 0) 0.0 else readableCount.toDouble() / knownCount
}

/**
 * 分布聚合器。
 *
 * 主导阶并列时取阶序靠前（较完好）的一阶：与落阶“下界含入”的口径一致，
 * 避免同批次统计在两阶之间反复横跳。
 */
class EngraveStepStatsAggregator {

    /**
     * 批量聚合：按五阶固定顺序归并分布，已知条目参与均值与阶差计算；
     * 非法/未定样本只进 unknown 计数，不拉低可读率与均值，保证复盘口径不被脏样本带偏。
     */
    fun summarize(results: List<EngraveStepResult>): EngraveStepStats {
        if (results.isEmpty()) {
            return EngraveStepStats.EMPTY
        }

        val known = results.filter { it.step.isKnown }
        val unknown = results.size - known.size
        val readable = known.count { it.readable }

        // 分布按五阶固定顺序归并；UNKNOWN 单独计数，不进五阶分布。
        val distribution = EngraveStep.BOUNDARIES.associateWith { step ->
            known.count { it.step == step }
        }
        val percent = if (known.isEmpty()) {
            emptyMap()
        } else {
            distribution.mapValues { (_, count) -> count.toDouble() / known.size }
        }

        val dominant = pickDominant(distribution)
        val best = known.minByOrNull { it.step.level }?.step ?: EngraveStep.UNKNOWN
        val worst = known.maxByOrNull { it.step.level }?.step ?: EngraveStep.UNKNOWN
        val meanRate = if (known.isEmpty()) 0.0 else known.map { it.rate }.average()
        val avgLevel = if (known.isEmpty()) 0.0 else known.map { it.step.level }.average()
        val levelSpread = if (known.isEmpty()) 0 else worst.level - best.level
        val boundaryTies = results.count { it.tieNote.startsWith("边界值") }

        return EngraveStepStats(
            total = results.size,
            knownCount = known.size,
            unknownCount = unknown,
            readableCount = readable,
            damagedCount = known.size - readable,
            distribution = distribution,
            distributionPercent = percent,
            dominant = dominant,
            best = best,
            worst = worst,
            meanRate = meanRate,
            avgLevel = avgLevel,
            levelSpread = levelSpread,
            boundaryTieCount = boundaryTies
        )
    }

    /** 选主导阶：取计数最大者；并列时按阶序从小到大（较完好）取先。 */
    private fun pickDominant(distribution: Map<EngraveStep, Int>): EngraveStep {
        val knownEntry = distribution.entries
            .filter { it.value > 0 }
            .maxWithOrNull(compareBy({ it.value }, { -it.key.level }))
        return knownEntry?.key ?: EngraveStep.UNKNOWN
    }
}
