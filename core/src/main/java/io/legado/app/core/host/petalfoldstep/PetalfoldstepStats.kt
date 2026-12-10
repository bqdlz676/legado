package io.legado.app.core.host.petalfoldstep

/**
 * 分阶批次统计：把一整批 [StepAssignment] 汇总成工序流转台账（纯 JVM，无 IO）。
 * 空批次各计数为 0，不返 null；失败单单独按码归集，不混入工序档计数。
 */

/**
 * 单档工序小计。
 * @param stage 工序阶
 * @param count 落入该档瓣片数
 * @param minMm 档内最小瓣径；空档返 0
 * @param maxMm 档内最大瓣径；空档返 0
 * @param boundaryHits 档内边界值命中数
 */
data class StageBand(
    val stage: FoldStage,
    val count: Int,
    val minMm: Double,
    val maxMm: Double,
    val boundaryHits: Int,
)

/**
 * 批次汇总结果。
 * @param total 批次总条数（含失败单）
 * @param assignedCount 有效落阶数
 * @param errorCount 越界失败数
 * @param boundaryHitCount 全部边界值命中数
 * @param bands 五档工序小计，顺序与工序先后一致
 * @param errorByCode 失败单按结论码计数
 * @param topStage 瓣片最多的工序档；空批返零值档
 */
data class StepStats(
    val total: Int,
    val assignedCount: Int,
    val errorCount: Int,
    val boundaryHitCount: Int,
    val bands: List<StageBand>,
    val errorByCode: Map<StepCode, Int>,
    val topStage: StageBand,
)

/** 批次汇总器：只读结论列表，不持有可变状态，可重复调用。 */
class PetalfoldstepStats {

    /** 汇总一批落阶结论；空表即得零值台账。 */
    fun summarize(results: List<StepAssignment>): StepStats {
        val assigned = results.filter { it.isAssigned }
        val errors = results.filter { !it.isAssigned }

        val bands = FoldStage.values().map { stage ->
            val inBand = assigned.filter { it.stage == stage }
            StageBand(
                stage = stage,
                count = inBand.size,
                minMm = if (inBand.isEmpty()) 0.0 else inBand.minOf { it.diameterMm },
                maxMm = if (inBand.isEmpty()) 0.0 else inBand.maxOf { it.diameterMm },
                boundaryHits = inBand.count { it.atBoundary },
            )
        }

        val boundaryHits = assigned.count { it.atBoundary }
        val errorMap = errors.groupingBy { it.code }.eachCount()
        val fallback = StageBand(FoldStage.SIZING, 0, 0.0, 0.0, 0)
        val top = bands.maxByOrNull { it.count } ?: fallback

        return StepStats(
            total = results.size,
            assignedCount = assigned.size,
            errorCount = errors.size,
            boundaryHitCount = boundaryHits,
            bands = bands,
            errorByCode = errorMap,
            topStage = top,
        )
    }

    /** 某档瓣片占比：全批为空时返 0，避免除零。 */
    fun shareOf(stats: StepStats, stage: FoldStage): Double {
        if (stats.total == 0) return 0.0
        val band = stats.bands.firstOrNull { it.stage == stage } ?: return 0.0
        return band.count.toDouble() / stats.total
    }

    /** 工序流转均衡度：最大档与最小档瓣数之差，差越大越偏档。 */
    fun spread(stats: StepStats): Int {
        if (stats.bands.isEmpty()) return 0
        return stats.bands.maxOf { it.count } - stats.bands.minOf { it.count }
    }

    /** 失败率：全批为空返 0；供工序看板红灯阈值用。 */
    fun errorRate(stats: StepStats): Double =
        if (stats.total > 0) stats.errorCount.toDouble() / stats.total else 0.0

    /** 各档瓣数占比表，与 bands 同序；空批全 0，不做除法。 */
    fun shares(stats: StepStats): List<Double> {
        if (stats.total == 0) return stats.bands.map { 0.0 }
        return stats.bands.map { it.count.toDouble() / stats.total }
    }

    /** 边界命中占比：临界件占比过高说明档距划分需复核。 */
    fun boundaryRate(stats: StepStats): Double =
        if (stats.total > 0) stats.boundaryHitCount.toDouble() / stats.total else 0.0

    /** 五档是否都有瓣片覆盖；空档提示某道工序积压或缺料。 */
    fun coversAllStages(stats: StepStats): Boolean = stats.bands.all { it.count > 0 }

    /** 工序偏档度：最多档与最少档之差，与 spread 互为补充，供排产均衡参考。 */
    fun imbalance(stats: StepStats): Double {
        if (stats.bands.isEmpty()) return 0.0
        val total = stats.bands.sumOf { it.count }
        if (total == 0) return 0.0
        val maxShare = stats.bands.maxOf { it.count }.toDouble() / total
        return maxShare
    }

    /** 全批最小瓣径；空档返 0。 */
    fun overallMin(stats: StepStats): Double =
        stats.bands.filter { it.count > 0 }.minOfOrNull { it.minMm } ?: 0.0

    /** 全批最大瓣径；空档返 0。 */
    fun overallMax(stats: StepStats): Double =
        stats.bands.filter { it.count > 0 }.maxOfOrNull { it.maxMm } ?: 0.0

    /** 工序名序表：与枚举顺序一致，供台账表头遍历。 */
    fun stageLabels(): List<Pair<FoldStage, String>> =
        FoldStage.values().map { it to it.label }

    /** 边界归属记录条数：四道边界，供验收对照边界表完整性。 */
    fun boundaryRecordCount(): Int = BoundaryTable.records().size

    /** 空档工序列表：没有瓣片落入的阶段，提示积压或缺料。 */
    fun emptyStages(stats: StepStats): List<FoldStage> =
        stats.bands.filter { it.count == 0 }.map { it.stage }
}
