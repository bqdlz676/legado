package io.legado.app.core.host.boreholestep

/**
 * 分阶判定批次汇总：按四档清点件数，同时统计过阶率、方向分布与返工待办。
 * 为什么单独汇总：工序台账既要知道整批合格率，也要看出卡在哪一档、哪一阶、偏哪个方向。
 */
data class BoreholeStepSummary(
    val total: Int,
    val passCount: Int,
    val rejectCount: Int,
    val passRate: Double,
    val reworkBacklog: Int,
    val byBand: Map<BoreholeStepBand, Int>,
    val byDirection: Map<BoreholeStepDirection, Int>,
    val byStage: Map<Int, Int>,
    val boundaryCount: Int
)

/**
 * 分阶汇总宿主：纯聚合，不改写单条判定结果。
 * 空列表返回全零汇总，空态下前端仍可铺空表。
 */
class BoreholeStepStats {

    /** 汇总入口：遍历判定结果，落档 / 方向 / 阶段分别计数，边界件与返工件单列。 */
    fun summarize(results: List<BoreholeStepResult>): BoreholeStepSummary {
        val total = results.size
        var passCount = 0
        var rejectCount = 0
        var boundaryCount = 0
        var reworkBacklog = 0
        // 四档台账预置全档，缺档记 0，取键不必判空。
        val byBand = linkedMapOf(
            BoreholeStepBand.GOOD to 0,
            BoreholeStepBand.REPAIRABLE to 0,
            BoreholeStepBand.REDRILL to 0,
            BoreholeStepBand.REJECT to 0
        )
        val byDirection = linkedMapOf(
            BoreholeStepDirection.UP to 0,
            BoreholeStepDirection.DOWN to 0,
            BoreholeStepDirection.CENTER to 0
        )
        val byStage = linkedMapOf<Int, Int>()

        for (item in results) {
            byBand[item.band] = (byBand[item.band] ?: 0) + 1
            byDirection[item.direction] = (byDirection[item.direction] ?: 0) + 1
            byStage[item.stageIndex] = (byStage[item.stageIndex] ?: 0) + 1
            if (item.passed) {
                passCount += 1
            } else {
                rejectCount += 1
            }
            if (item.onBoundary) {
                boundaryCount += 1
            }
            if (item.reworkAllowed && !item.passed) {
                reworkBacklog += 1
            }
        }

        val passRate = if (total == 0) 0.0 else passCount.toDouble() / total
        return BoreholeStepSummary(
            total = total,
            passCount = passCount,
            rejectCount = rejectCount,
            passRate = passRate,
            reworkBacklog = reworkBacklog,
            byBand = byBand,
            byDirection = byDirection,
            byStage = byStage,
            boundaryCount = boundaryCount
        )
    }

    /** 良档占比：供工艺注记区分一次成型件与需修件的比例。 */
    fun goodRate(results: List<BoreholeStepResult>): Double {
        val summary = summarize(results)
        if (summary.total == 0) return 0.0
        val good = summary.byBand[BoreholeStepBand.GOOD] ?: 0
        return good.toDouble() / summary.total
    }

    /** 作废件清单口径：只返回作废档结果，供退料台账逐条复核。 */
    fun rejects(results: List<BoreholeStepResult>): List<BoreholeStepResult> {
        return results.filter { it.band == BoreholeStepBand.REJECT }
    }

    /** 返工待办清单：需重钻本阶且尚未过阶的件，供工序排期。 */
    fun reworkQueue(results: List<BoreholeStepResult>): List<BoreholeStepResult> {
        return results.filter { it.reworkAllowed && !it.passed }
    }

    /** 单阶良率：指定阶段索引的过阶比例；空批或无该阶段返回 0。 */
    fun stageYield(results: List<BoreholeStepResult>, stageIndex: Int): Double {
        val stageResults = results.filter { it.stageIndex == stageIndex }
        if (stageResults.isEmpty()) return 0.0
        val passed = stageResults.count { it.passed }
        return passed.toDouble() / stageResults.size
    }

    /** 方向分布占比：偏上 / 偏下 / 正中各占多少，供判断钻排是否系统性偏斜。 */
    fun directionMix(results: List<BoreholeStepResult>): Map<String, Double> {
        val summary = summarize(results)
        if (summary.total == 0) return emptyMap()
        return summary.byDirection
            .mapKeys { it.key.label }
            .mapValues { (_, count) -> count.toDouble() / summary.total }
    }

    /** 四档标签清单：供台账表头固定铺排，避免档位顺序随批次漂移。 */
    fun bandLabels(): List<String> = BoreholeStepBand.entries.map { it.label }

    /** 各阶段过阶数：阶段索引到通过件数的映射，供工序卡点回看。 */
    fun stagePassCounts(results: List<BoreholeStepResult>): Map<Int, Int> {
        val counts = linkedMapOf<Int, Int>()
        for (item in results) {
            if (item.passed) {
                counts[item.stageIndex] = (counts[item.stageIndex] ?: 0) + 1
            }
        }
        return counts
    }

    /** 边界件占比：临界件越多说明钻排口径越贴线，需要复核公差留量。 */
    fun boundaryRate(results: List<BoreholeStepResult>): Double {
        val summary = summarize(results)
        if (summary.total == 0) return 0.0
        return summary.boundaryCount.toDouble() / summary.total
    }

    /** 作废件按阶段归集：定位是哪一阶最容易出废品。 */
    fun rejectsByStage(results: List<BoreholeStepResult>): Map<Int, Int> {
        val map = linkedMapOf<Int, Int>()
        for (item in rejects(results)) {
            map[item.stageIndex] = (map[item.stageIndex] ?: 0) + 1
        }
        return map
    }
}
