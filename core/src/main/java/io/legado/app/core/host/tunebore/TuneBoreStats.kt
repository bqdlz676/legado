package io.legado.app.core.host.tunebore

/** 分阶批量分布：各工序件数、各档平均壁厚与非法码计票。 */
data class StageDistResult(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val stageCounts: Map<Stage, Int>,
    val avgThicknessByStage: Map<Stage, Double>,
    val invalidCodes: Map<StageCode, Int>
)

/**
 * 分阶统计主机。
 * 为什么独立成层：落阶属于单件判定，分布属于二次加工；
 * 分开后 Host 不持有批量状态，空批次也能给出全零结果。
 */
class TuneBoreStats {

    /** 分布入口：合法件按 stage 归桶，非法件按错误码归桶，互不混入。 */
    fun distribute(results: List<StageResult>): StageDistResult {
        val valid = results.filter { it.ok }
        val invalid = results.filter { !it.ok }
        val counts = countByStage(valid)
        val avgs = averageByStage(valid)
        val codes = tallyInvalid(invalid)
        return StageDistResult(
            total = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            stageCounts = counts,
            avgThicknessByStage = avgs,
            invalidCodes = codes
        )
    }

    /** 指定工序占比：分母为零返回零，空批次不除零。 */
    fun fractionAtStage(results: List<StageResult>, stage: Stage): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val hit = results.count { it.ok && it.stage == stage }
        return hit.toDouble() / results.size.toDouble()
    }

    /** 指定工序的平均壁厚；该档无件返回零。 */
    fun averageThickness(results: List<StageResult>, stage: Stage): Double {
        val values = results.filter { it.ok && it.stage == stage }.map { it.wallMm }
        if (values.isEmpty()) {
            return 0.0
        }
        return values.sum() / values.size.toDouble()
    }

    /** 合法件壁厚极差：最大减最小；不足两件返回零。 */
    fun thicknessSpread(results: List<StageResult>): Double {
        val values = results.filter { it.ok }.map { it.wallMm }
        if (values.size <= 1) {
            return 0.0
        }
        return (values.maxOrNull() ?: 0.0) - (values.minOrNull() ?: 0.0)
    }

    /** 进度最靠前（序号最小）的工序；无合法件返回 null。 */
    fun leastAdvancedStage(results: List<StageResult>): Stage? {
        val stages = results.filter { it.ok }.mapNotNull { it.stage }
        if (stages.isEmpty()) {
            return null
        }
        return stages.minByOrNull { it.index }
    }

    /** 非法件占比：空批次返回零，不除零。 */
    fun invalidFraction(dist: StageDistResult): Double {
        if (dist.total <= 0) {
            return 0.0
        }
        return dist.invalidCount.toDouble() / dist.total.toDouble()
    }

    /** 各工序件数占比表：按工序顺序输出，供进度条固定渲染。 */
    fun progressTable(results: List<StageResult>): List<Pair<Stage, Double>> {
        if (results.isEmpty()) {
            return emptyList()
        }
        return Stage.entries.map { stage ->
            val ratio = fractionAtStage(results, stage)
            stage to ratio
        }
    }

    /** 工序件数表：五道工序全部建键，缺档补零，渲染层无需判空。 */
    private fun countByStage(valid: List<StageResult>): Map<Stage, Int> {
        val bucket = HashMap<Stage, Int>()
        for (stage in Stage.entries) {
            bucket[stage] = 0
        }
        for (result in valid) {
            val stage = result.stage ?: continue
            bucket[stage] = (bucket[stage] ?: 0) + 1
        }
        return bucket.toMap()
    }

    /** 各工序平均壁厚：无件的工序记零。 */
    private fun averageByStage(valid: List<StageResult>): Map<Stage, Double> {
        val avg = HashMap<Stage, Double>()
        for (stage in Stage.entries) {
            val values = valid.filter { it.stage == stage }.map { it.wallMm }
            avg[stage] = if (values.isEmpty()) 0.0 else values.sum() / values.size.toDouble()
        }
        return avg.toMap()
    }

    /** 非法错误码计票：未出现的码不建键。 */
    private fun tallyInvalid(invalid: List<StageResult>): Map<StageCode, Int> {
        val tally = HashMap<StageCode, Int>()
        for (result in invalid) {
            tally[result.code] = (tally[result.code] ?: 0) + 1
        }
        return tally.toMap()
    }
}
