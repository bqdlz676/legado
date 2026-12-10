package io.legado.app.core.host.meteorstep

/**
 * 分阶统计快照。
 * levelCounts 按阶序 0–4 计数；coverage 为成功落阶占比，Unknown 不计入分子；
 * darkestLevelId / brightestLevelId 描述批次覆盖的阶位区间，levelSpread 为跨度，
 * unknownRate 为非法值占比，bandWidths 透传各阶带宽供疏密复核。
 */
data class MeteorStepStats(
    val classifiedCount: Int,
    val unknownCount: Int,
    val levelCounts: List<Int>,
    val meanLevel: Double,
    val dominantLevelId: Int,
    val coverage: Double,
    val darkestLevelId: Int,
    val brightestLevelId: Int,
    val unknownRate: Double,
    val levelSpread: Int,
    val bandWidths: List<Double>
) {
    /** 快照恒等返回：计数在构造时定型，后续不随宿主变化。 */
    fun snapshot(): MeteorStepStats = this

    companion object {
        /** 空态兜底：五阶计数全零，主导阶与明暗端记 -1，带宽列表为空。 */
        val Empty = MeteorStepStats(
            classifiedCount = 0,
            unknownCount = 0,
            levelCounts = listOf(0, 0, 0, 0, 0),
            meanLevel = 0.0,
            dominantLevelId = -1,
            coverage = 0.0,
            darkestLevelId = -1,
            brightestLevelId = -1,
            unknownRate = 0.0,
            levelSpread = 0,
            bandWidths = emptyList()
        )
    }
}

/** 统计计算器：从一批落阶状态派生直方图、区间与占比，纯函数。 */
class MeteorStepStatsCalculator {

    /** 汇总状态列表；levelCount 默认五阶，bands 由宿主剖面透传，缺省时带宽列表为空。 */
    fun summarize(
        states: List<MeteorStepState>,
        levelCount: Int = 5,
        bands: List<MeteorStepBand> = emptyList()
    ): MeteorStepStats {
        if (states.isEmpty()) {
            return MeteorStepStats.Empty
        }
        val counts = MutableList(levelCount) { 0 }
        var unknown = 0
        var levelSum = 0
        for (state in states) {
            when (state) {
                is MeteorStepState.Classified -> {
                    val id = state.level.id.coerceIn(0, levelCount - 1)
                    counts[id] += 1
                    levelSum += state.level.id
                }
                is MeteorStepState.Unknown -> unknown += 1
            }
        }
        val classified = states.size - unknown
        val mean = if (classified > 0) levelSum.toDouble() / classified else 0.0
        val dominant = dominantId(counts)
        val coverage = classified.toDouble() / states.size
        val unknownRate = unknown.toDouble() / states.size
        val darkest = extremityId(counts, ascending = true)
        val brightest = extremityId(counts, ascending = false)
        val spread = if (darkest >= 0 && brightest >= 0) brightest - darkest else 0
        val widths = bands.map { it.width }
        return MeteorStepStats(
            classifiedCount = classified,
            unknownCount = unknown,
            levelCounts = counts,
            meanLevel = mean,
            dominantLevelId = dominant,
            coverage = coverage,
            darkestLevelId = darkest,
            brightestLevelId = brightest,
            unknownRate = unknownRate,
            levelSpread = spread,
            bandWidths = widths
        )
    }

    /** 主导阶取计数最大者；等值并列时取阶序较小者，保证结果唯一可复现。 */
    private fun dominantId(counts: List<Int>): Int {
        var best = -1
        var bestCount = 0
        for (i in counts.indices) {
            if (counts[i] > bestCount) {
                best = i
                bestCount = counts[i]
            }
        }
        return best
    }

    /** 端点阶位：ascending 取最小非零阶，否则取最大非零阶；全无命中返回 -1。 */
    private fun extremityId(counts: List<Int>, ascending: Boolean): Int {
        if (ascending) {
            for (i in counts.indices) {
                if (counts[i] > 0) {
                    return i
                }
            }
        } else {
            for (i in counts.indices.reversed()) {
                if (counts[i] > 0) {
                    return i
                }
            }
        }
        return -1
    }
}
