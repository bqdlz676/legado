package io.legado.app.core.host.gildfinishstep

/**
 * 髹金分阶统计主机：汇总一批测厚记录落阶分布、边界命中与平均厚度。
 * 统计只读注记结果，不回改判定；空批次给零值快照，禁止抛异常。
 */
class GildfinishStepStats {

    /** 分阶汇总快照：stageCounts 下标 0–4 对应一阶到五阶。 */
    data class Snapshot(
        val total: Int,
        val classifiedCount: Int,
        val invalidCount: Int,
        val boundaryHitCount: Int,
        val avgThickness: Double,
        val stageCounts: List<Int>,
        val stageRatios: List<Double>
    )

    /**
     * 汇总一批分阶注记。
     * 均值只在成功落阶的样本上计算，非法厚度混入均值会拉偏厚度参考。
     */
    fun summarize(rows: List<GildfinishStepModel>): Snapshot {
        // 空批次零值快照，调用方无需判空。
        if (rows.isEmpty()) {
            return Snapshot(0, 0, 0, 0, 0.0, listOf(0, 0, 0, 0, 0), listOf(0.0, 0.0, 0.0, 0.0, 0.0))
        }
        // 成功落阶条目单独析出，供厚度均值使用。
        val classified = rows.filter { it.isClassified }
        // 边界命中条目单独计数：边界料工序衔接最紧，排产时需重点核对。
        val boundaryHits = rows.count { it.isBoundaryHit }
        // 逐阶计数：固定五档，序号 1–5 映射到下标 0–4。
        val counts = MutableList(5) { 0 }
        rows.forEach { row ->
            if (row.isClassified) counts[row.stageIndex - 1] += 1
        }
        // 各阶占比：分母为总条目数；总条目已判非空，除零安全。
        val ratios = counts.map { it.toDouble() / rows.size }
        // 平均厚度：落阶样本为空时回零，避免除零。
        val avgThickness = if (classified.isEmpty()) 0.0 else classified.map { it.thickness }.average()
        return Snapshot(
            total = rows.size,
            classifiedCount = classified.size,
            invalidCount = rows.size - classified.size,
            boundaryHitCount = boundaryHits,
            avgThickness = avgThickness,
            stageCounts = counts,
            stageRatios = ratios
        )
    }

    /** 取指定阶次的条目数；序号越界返回 0。 */
    fun countByStage(rows: List<GildfinishStepModel>, stageIndex: Int): Int {
        return rows.count { it.isClassified && it.stageIndex == stageIndex }
    }

    /** 取指定阶次占全部条目的比例；空批次返回 0。 */
    fun ratioByStage(rows: List<GildfinishStepModel>, stageIndex: Int): Double {
        if (rows.isEmpty()) return 0.0
        return countByStage(rows, stageIndex).toDouble() / rows.size
    }

    /** 指定阶次的平均厚度：该阶样本为空时回零，供对照各阶厚度区间。 */
    fun avgThicknessByStage(rows: List<GildfinishStepModel>, stageIndex: Int): Double {
        val samples = rows.filter { it.isClassified && it.stageIndex == stageIndex }
        if (samples.isEmpty()) return 0.0
        return samples.map { it.thickness }.average()
    }

    /** 边界命中记录清单：衔接料单独拉出，便于排产核对工序节点。 */
    fun boundaryRecords(rows: List<GildfinishStepModel>): List<GildfinishStepModel> {
        return rows.filter { it.isBoundaryHit }
    }

    /** 落阶成功率：成功分阶条目占全部条目比例；空批次返回零。 */
    fun qualifiedRatio(rows: List<GildfinishStepModel>): Double {
        if (rows.isEmpty()) return 0.0
        return rows.count { it.isClassified }.toDouble() / rows.size
    }

    /** 末阶罩油条目数：已到最后工序的工件单独计数。 */
    fun topStageCount(rows: List<GildfinishStepModel>): Int {
        return rows.count { it.isClassified && it.stageIndex == 5 }
    }

    /** 非法条目清单：测厚异常记录单独拉出，供复测核对。 */
    fun invalidList(rows: List<GildfinishStepModel>): List<GildfinishStepModel> {
        return rows.filter { !it.isClassified }
    }

    /** 已覆盖到的工序名集合：反映这批工件涉及哪几道工序。 */
    fun coveredStageNames(rows: List<GildfinishStepModel>): Set<String> {
        return rows.filter { it.isClassified }.map { it.stageName }.toSet()
    }

    /** 边界命中记录的平均厚度：衔接料厚度中枢，供节点排产参考。 */
    fun boundaryAverage(rows: List<GildfinishStepModel>): Double {
        val hits = rows.filter { it.isBoundaryHit }
        if (hits.isEmpty()) return 0.0
        return hits.map { it.thickness }.average()
    }

    /** 一批记录的厚度极差：合法样本为空时回零。 */
    fun thicknessSpan(rows: List<GildfinishStepModel>): Double {
        val samples = rows.filter { it.isClassified }.map { it.thickness }
        if (samples.isEmpty()) return 0.0
        val lo = samples.minOrNull() ?: 0.0
        val hi = samples.maxOrNull() ?: 0.0
        return hi - lo
    }

    /**
     * 幂等核对：两批快照各字段相等才视为重复汇总结果一致。
     */
    fun sameSnapshot(a: Snapshot, b: Snapshot): Boolean {
        return a.total == b.total &&
            a.classifiedCount == b.classifiedCount &&
            a.invalidCount == b.invalidCount &&
            a.boundaryHitCount == b.boundaryHitCount &&
            a.avgThickness == b.avgThickness &&
            a.stageCounts == b.stageCounts &&
            a.stageRatios == b.stageRatios
    }
}
