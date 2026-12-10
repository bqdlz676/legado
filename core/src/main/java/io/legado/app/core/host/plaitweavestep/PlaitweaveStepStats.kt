package io.legado.app.core.host.plaitweavestep

/**
 * 编辫分阶的批量统计（Stats 层）。
 *
 * 用途：看一批草茎各落在哪一阶、哪一阶占比最高、有多少根贴在边界上。
 * 无效条目不进直径均值，但计入总数，避免分母被悄悄改小。
 */
data class StepBandStat(
    val step: PlaitStep,
    val count: Int,
    val share: Double
)

data class PlaitweaveStepStats(
    val total: Int,
    val validCount: Int,
    val bands: List<StepBandStat>,
    val dominantStep: PlaitStep,
    val dominantValid: Boolean,
    val avgDiameterMm: Double,
    val boundaryHits: Int,
    val boundaryShare: Double
)

class PlaitweaveStepStatsHost {

    /** 汇总一批分阶结果。 */
    fun tally(results: List<PlaitweaveStepResult>): PlaitweaveStepStats {
        val total = results.size
        var valid = 0
        var boundaryHits = 0
        var diameterSum = 0.0
        val counts = Array(PlaitStep.entries.size) { 0 }

        for (r in results) {
            if (!r.valid) {
                continue
            }
            valid += 1
            counts[r.step.code] += 1
            if (r.hitBoundary) {
                boundaryHits += 1
            }
            // 均值只累加有效条目的代表直径；失败条目没有可信直径。
            diameterSum += representativeDiameter(r)
        }

        val bands = ArrayList<StepBandStat>(counts.size)
        var dominant = PlaitStep.SORT
        var dominantCount = -1
        for (step in PlaitStep.entries) {
            val c = counts[step.code]
            val share = if (total > 0) c.toDouble() / total else 0.0
            bands.add(StepBandStat(step, c, share))
            if (c > dominantCount) {
                dominantCount = c
                dominant = step
            }
        }

        val avg = if (valid > 0) diameterSum / valid else 0.0
        val boundaryShare = if (total > 0) boundaryHits.toDouble() / total else 0.0

        return PlaitweaveStepStats(
            total = total,
            validCount = valid,
            bands = bands,
            dominantStep = dominant,
            dominantValid = dominantCount > 0,
            avgDiameterMm = avg,
            boundaryHits = boundaryHits,
            boundaryShare = boundaryShare
        )
    }

    /**
     * 取结果区间代表直径：落阶结果本身不存原始直径，
     * 用上下界中点作代表值；收边阶上界无穷，就取下界加一档步长。
     */
    private fun representativeDiameter(r: PlaitweaveStepResult): Double {
        if (r.upperMm.isInfinite()) {
            return r.lowerMm + (PlaitweaveStepConst.BAND_4 - PlaitweaveStepConst.BAND_3)
        }
        return (r.lowerMm + r.upperMm) / 2.0
    }

    /** 负荷分布：按轻、中、重汇总有效条数，无效条目不进表。 */
    fun loadTally(results: List<PlaitweaveStepResult>): Map<StepLoad, Int> {
        val counts = HashMap<StepLoad, Int>()
        for (r in results) {
            if (r.valid) {
                val load = StepLoad.of(r.step)
                counts[load] = (counts[load] ?: 0) + 1
            }
        }
        return counts
    }

    /**
     * 各阶区间平均跨度（毫米）。
     * 收边阶上界无穷，按相邻一档步长折算代表跨度，避免无穷值参与均值。
     */
    fun averageBandSpan(bands: List<StepBand>): Double {
        if (bands.isEmpty()) {
            return 0.0
        }
        val spanSum = bands.sumOf { b ->
            if (b.upperMm.isInfinite()) {
                PlaitweaveStepConst.BAND_4 - PlaitweaveStepConst.BAND_3
            } else {
                b.upperMm - b.lowerMm
            }
        }
        return spanSum / bands.size
    }
}
