package io.legado.app.core.host.claymodelstep

/**
 * 模塑分阶批量统计：汇总各阶坯件数量、含水率均值与边界命中数。
 * 为什么单独成 Stats 层：落阶在 Host，跨条分布属于排产视角，
 * 拆开后 Host 不维护批量状态，统计口径可单独复核。
 * 适用条件：空批返回零值汇总，不抛异常。
 */
class ClaymodelStepStats {

    /** 汇总结果：各阶计数以阶段序号为键，字段全部为确定数值。 */
    data class StepSummary(
        val total: Int,
        val valid: Int,
        val invalid: Int,
        val stageDistribution: Map<Int, Int>,
        val avgMoisture: Double,
        val boundaryHitCount: Int
    )

    /** 汇总入口：只让合法记录参与均值与分布统计。 */
    fun summarize(snapshots: List<ClaystepSnapshot>): StepSummary {
        // 空批直接零值结构，杜绝后续除零；属兜底分支而非功能降级。
        if (snapshots.isEmpty()) {
            return StepSummary(0, 0, 0, emptyMap(), 0.0, 0)
        }
        val validList = snapshots.filter { it.result.errorCode == ClaystepCode.OK }
        val invalid = snapshots.size - validList.size

        val buckets = HashMap<Int, Int>()
        var moistureSum = 0.0
        var boundaryHits = 0
        for (snap in validList) {
            val key = snap.result.stageIndex
            buckets[key] = (buckets[key] ?: 0) + 1
            moistureSum += snap.result.moisture
            if (snap.result.boundaryHit) {
                boundaryHits += 1
            }
        }

        // 均值分母先判零：合法记录为空时回落 0，避免除零异常。
        val avgMoisture = if (validList.isEmpty()) 0.0 else moistureSum / validList.size
        return StepSummary(
            total = snapshots.size,
            valid = validList.size,
            invalid = invalid,
            stageDistribution = buckets,
            avgMoisture = avgMoisture,
            boundaryHitCount = boundaryHits
        )
    }

    /** 各阶占比：返回阶段序号到占合法记录比例的映射，供工序排布参考。 */
    fun stageRatio(snapshots: List<ClaystepSnapshot>): Map<Int, Double> {
        val summary = summarize(snapshots)
        if (summary.valid == 0) {
            return emptyMap()
        }
        val ratioMap = HashMap<Int, Double>()
        for ((stageIndex, count) in summary.stageDistribution) {
            ratioMap[stageIndex] = count.toDouble() / summary.valid
        }
        return ratioMap
    }

    /** 边界命中清单：返回所有恰落在边界值的记录含水率，便于复核归属口径。 */
    fun boundaryRecords(snapshots: List<ClaystepSnapshot>): List<Double> {
        // 仅取合法且命中边界的记录，保持顺序与输入一致。
        return snapshots
            .filter { it.result.errorCode == ClaystepCode.OK && it.result.boundaryHit }
            .map { it.result.moisture }
    }

    /** 各阶平均含水率：阶段序号到均值的映射；空阶不出现在映射中。 */
    fun avgMoistureByStage(snapshots: List<ClaystepSnapshot>): Map<Int, Double> {
        val sums = HashMap<Int, Double>()
        val counts = HashMap<Int, Int>()
        for (snap in snapshots) {
            if (snap.result.errorCode != ClaystepCode.OK) {
                continue
            }
            val key = snap.result.stageIndex
            sums[key] = (sums[key] ?: 0.0) + snap.result.moisture
            counts[key] = (counts[key] ?: 0) + 1
        }
        val averages = HashMap<Int, Double>()
        for ((key, sum) in sums) {
            val count = counts[key] ?: 1
            averages[key] = sum / count
        }
        return averages
    }

    /** 湿件占比：不低于塑形下界的合法记录占比；分母为零回落 0。 */
    fun wetRatio(snapshots: List<ClaystepSnapshot>): Double {
        val valid = snapshots.filter { it.result.errorCode == ClaystepCode.OK }
        if (valid.isEmpty()) {
            return 0.0
        }
        val wet = valid.count { it.result.moisture >= ClaystepBounds.EDGE_SUXING }
        return wet.toDouble() / valid.size
    }

    /** 边界命中率：命中边界记录占合法记录比例，用于判断批次是否集中在阶间临界。 */
    fun boundaryHitRatio(snapshots: List<ClaystepSnapshot>): Double {
        val summary = summarize(snapshots)
        if (summary.valid == 0) {
            return 0.0
        }
        return summary.boundaryHitCount.toDouble() / summary.valid
    }

    /** 指定阶段记录清单：按阶段序号取回合法记录，供工序单独备注。 */
    fun recordsOfStage(snapshots: List<ClaystepSnapshot>, stageIndex: Int): List<ClaystepResult> {
        return snapshots
            .filter { it.result.errorCode == ClaystepCode.OK && it.result.stageIndex == stageIndex }
            .map { it.result }
    }

    /** 阶段标签映射：序号到中文名，供报表列名与注记文案取用。 */
    fun stageLabels(snapshots: List<ClaystepSnapshot>): Map<Int, String> {
        val labels = HashMap<Int, String>()
        for (snap in snapshots) {
            if (snap.result.errorCode == ClaystepCode.OK) {
                labels[snap.result.stageIndex] = ClaystepRegistry.labelOf(snap.result.stageIndex)
            }
        }
        return labels
    }

    /** 最集中阶段：返回计数最高的阶段序号；空批回落 0。 */
    fun dominantStage(snapshots: List<ClaystepSnapshot>): Int {
        val summary = summarize(snapshots)
        if (summary.valid == 0) {
            return 0
        }
        return summary.stageDistribution.maxByOrNull { it.value }?.key ?: 0
    }
}
