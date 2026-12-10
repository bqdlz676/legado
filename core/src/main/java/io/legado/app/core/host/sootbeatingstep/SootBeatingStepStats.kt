package io.legado.app.core.host.sootbeatingstep

/**
 * 捶墨分阶统计：批次次数均值、五阶分布、占比与最靠后工序序号。
 *
 * 统计口径：
 * - 判定失败的批次不计入分布，但其存在可由调用方另行计数；
 * - 分布表固定包含五道阶段，缺项补零，保证上层渲染时不缺槽位；
 * - 均值分母先判空列表，空批返回零值，杜绝除零。
 */
class SootBeatingStepStats {

    private val host = SootBeatingStepHost()

    /**
     * 批次分阶摘要。
     * [distribution] 键为五道阶段，值为落入该阶的批次数；
     * [furthestOrder] 为已出现批次中最靠后的工序序号，空批为 -1 表示尚未开工；
     * [percentage] 为各阶批次数占比，和为 1.0（空批各档为 0.0）。
     */
    data class StepStatsSummary(
        /** 判定成功的批次数 */
        val count: Int,
        /** 平均捶打次数；空批为 0.0 */
        val averageHits: Double,
        /** 捶打次数合计 */
        val totalHits: Int,
        /** 五阶分布，阶段顺序固定 */
        val distribution: Map<BeatingStage, Int>,
        /** 五阶占比，与分布同键 */
        val percentage: Map<BeatingStage, Double>,
        /** 最靠后工序序号；空批为 -1 */
        val furthestOrder: Int
    )

    /**
     * 汇总一批记录。
     * 适用条件：列表可为空；负值记录在汇总时被剔除出成功计数。
     */
    fun summarize(records: List<BeatingRecord>): StepStatsSummary {
        val oks = records.map { host.classify(it) }.filterIsInstance<StepResult.Ok>()
        if (oks.isEmpty()) {
            return emptySummary()
        }
        val distribution = emptyDistribution().toMutableMap()
        var totalHits = 0
        var furthest = -1
        for (ok in oks) {
            distribution[ok.info.stage] = (distribution[ok.info.stage] ?: 0) + 1
            totalHits += ok.record.hits
            if (ok.info.stage.order > furthest) {
                furthest = ok.info.stage.order
            }
        }
        // 分母 oks.size 已在上一步判非空，此处除法不可能除零
        val average = totalHits.toDouble() / oks.size
        val percentage = distribution.mapValues { (_, count) -> count.toDouble() / oks.size }
        return StepStatsSummary(
            count = oks.size,
            averageHits = average,
            totalHits = totalHits,
            distribution = distribution.toMap(),
            percentage = percentage,
            furthestOrder = furthest
        )
    }

    /**
     * 单阶批次数。
     * 适用条件：传入完整摘要；阶段必在分布表内，缺项返回 0。
     */
    fun countOf(summary: StepStatsSummary, stage: BeatingStage): Int =
        summary.distribution[stage] ?: 0

    /**
     * 单阶批次占比（0–1）。
     * 分母为成功批次数；空批返回 0.0，不做除零。
     */
    fun percentageOf(summary: StepStatsSummary, stage: BeatingStage): Double =
        summary.percentage[stage] ?: 0.0

    /**
     * 批次最多的阶段；空批返回烧烟作默认落点。
     * 为什么给默认阶：上层工序总览需要确定一个主阶段，不空悬。
     */
    fun dominantStage(summary: StepStatsSummary): BeatingStage {
        if (summary.count == 0) {
            return BeatingStage.SOOT_BURNING
        }
        return summary.distribution.maxByOrNull { it.value }?.key ?: BeatingStage.SOOT_BURNING
    }

    /**
     * 指定阶段内的平均捶打次数。
     * 适用条件：该阶段无批次时返回 0.0；分母先判空。
     */
    fun averageHitsOfStage(records: List<BeatingRecord>, stage: BeatingStage): Double {
        val matched = records.map { host.classify(it) }
            .filterIsInstance<StepResult.Ok>()
            .filter { it.info.stage == stage }
        if (matched.isEmpty()) {
            return 0.0
        }
        return matched.sumOf { it.record.hits }.toDouble() / matched.size
    }

    /** 指定阶段的捶打次数合计；无批次返回 0 */
    fun totalHitsOfStage(records: List<BeatingRecord>, stage: BeatingStage): Int =
        records.map { host.classify(it) }
            .filterIsInstance<StepResult.Ok>()
            .filter { it.info.stage == stage }
            .sumOf { it.record.hits }

    /**
     * 恰好落在四档边界上的批次数。
     * 边界批次是工序交接点，单独计数便于盯防交接是否到位。
     */
    fun boundaryCount(records: List<BeatingRecord>): Int =
        records.count { it.hits >= 0 && host.isBoundary(it.hits) }

    /** 判定失败的批次数：负值等非法录入在此计数，不进入阶段分布 */
    fun illegalCount(records: List<BeatingRecord>): Int =
        records.count { host.classify(it) is StepResult.Fail }

    /** 判定失败的记录清单：退回校核时按此清单逐笔回看 */
    fun illegalRecords(records: List<BeatingRecord>): List<BeatingRecord> =
        records.filter { host.classify(it) is StepResult.Fail }

    /** 工序链条序号清单：按 0 到 4 排列，供进度条刻度使用 */
    fun stageOrderList(): List<Int> = BeatingStage.values().map { it.order }

    /** 五阶段中文名清单，按工序顺序排列，供台账表头使用 */
    fun stageLabels(): List<String> = BeatingStage.values().map { it.label }

    /** 工序阶段总数：固定为五，供分布表槽位校验 */
    fun stageCount(): Int = BeatingStage.values().size

    /**
     * 非法批次占比（0–1）。
     * 分母为录入总数；空批返回 0.0，不做除零。
     */
    fun illegalRatio(records: List<BeatingRecord>): Double {
        if (records.isEmpty()) {
            return 0.0
        }
        return illegalCount(records).toDouble() / records.size
    }

    /**
     * 最靠后的阶段；空批返回烧烟作默认落点。
     * 与 [StepStatsSummary.furthestOrder] 对应，上层取阶段名时用本方法。
     */
    fun furthestStage(summary: StepStatsSummary): BeatingStage {
        if (summary.count == 0) {
            return BeatingStage.SOOT_BURNING
        }
        return summary.distribution.entries
            .filter { it.value > 0 }
            .maxByOrNull { it.key.order }
            ?.key ?: BeatingStage.SOOT_BURNING
    }

    /**
     * 捶打进度比值：最靠后工序序号 / 工序链长度减一。
     * 为什么用工序序号做进度：次数边界各档不一，序号归一后跨批次可比；
     * 空批返回 0.0，不抛异常。
     */
    fun progressRatio(summary: StepStatsSummary): Double {
        if (summary.count == 0) {
            return 0.0
        }
        val denominator = BeatingStage.values().size - 1
        if (denominator <= 0) {
            return 0.0
        }
        return summary.furthestOrder.toDouble() / denominator
    }

    /** 空批零值摘要：分布五阶补零，序号 -1 表示无批次 */
    private fun emptySummary(): StepStatsSummary = StepStatsSummary(
        count = 0,
        averageHits = 0.0,
        totalHits = 0,
        distribution = emptyDistribution(),
        percentage = emptyDistribution().mapValues { 0.0 },
        furthestOrder = -1
    )

    /** 五阶固定补零的分布表，避免上层遇到缺键再判空 */
    private fun emptyDistribution(): Map<BeatingStage, Int> =
        BeatingStage.values().associateWith { 0 }
}
