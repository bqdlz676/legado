package io.legado.app.core.host.hatweavestep

/**
 * 分阶结果汇总 Stats：统计各阶落阶数量、主力工序与合法篾宽均值。
 * 空集合时计数归零、均值退回 0.0；分布表固定五档，缺档记 0，便于上游直接画阶位条。
 */

/** 汇总产物：总数、合法数、五档计数、主力阶号、合法篾宽均值。 */
data class StepStatsResult(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val countStage1: Int,
    val countStage2: Int,
    val countStage3: Int,
    val countStage4: Int,
    val countStage5: Int,
    val dominantStageIndex: Int,
    val averageValidWidth: Double
)

class HatweavestepStats {

    /** 归集：合法条目按阶号累加，非法条目只进 invalidCount。 */
    fun summarize(results: List<StepResult>): StepStatsResult {
        val valid = results.filter { it.ok }
        val total = results.size
        val validCount = valid.size
        val invalidCount = total - validCount

        var c1 = 0
        var c2 = 0
        var c3 = 0
        var c4 = 0
        var c5 = 0
        for (r in valid) {
            when (r.stageIndex) {
                1 -> c1 += 1
                2 -> c2 += 1
                3 -> c3 += 1
                4 -> c4 += 1
                5 -> c5 += 1
            }
        }

        val counts = listOf(c1, c2, c3, c4, c5)
        val dominant = dominantIndex(counts)
        val averageWidth = if (validCount == 0) 0.0 else valid.map { it.widthMm }.sum() / validCount

        return StepStatsResult(
            total = total,
            validCount = validCount,
            invalidCount = invalidCount,
            countStage1 = c1,
            countStage2 = c2,
            countStage3 = c3,
            countStage4 = c4,
            countStage5 = c5,
            dominantStageIndex = dominant,
            averageValidWidth = averageWidth
        )
    }

    /**
     * 找计数最多的阶号；并列时取阶号较小者（粗工序优先），保证结果确定可复现。
     * 全空时退回 0，表示无主力工序。
     */
    private fun dominantIndex(counts: List<Int>): Int {
        if (counts.all { it == 0 }) {
            return 0
        }
        var bestIndex = 1
        var bestValue = counts[0]
        for (i in 1 until counts.size) {
            if (counts[i] > bestValue) {
                bestValue = counts[i]
                bestIndex = i + 1
            }
        }
        return bestIndex
    }

    /** 平均阶号：阶号越大工艺越细，均值高说明这批料偏精加工；空样本退回 0。 */
    fun averageStageIndex(results: List<StepResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.map { it.stageIndex }.sum().toDouble() / valid.size
    }

    /** 粗工序（前两阶）占比：用于看出一批料里下料与骨架活的分量。 */
    fun coarseRatio(results: List<StepResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) {
            return 0.0
        }
        val coarse = valid.count { it.stageIndex <= 2 }
        return coarse.toDouble() / valid.size
    }

    /** 细工序（后两阶）占比：与粗工序占比对照，可看出一批料的精加工分量。 */
    fun fineRatio(results: List<StepResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) {
            return 0.0
        }
        val fine = valid.count { it.stageIndex >= 4 }
        return fine.toDouble() / valid.size
    }

    /** 落阶最粗的样本阶号：全非法退回 0，供异常排查定位最下料的一档。 */
    fun coarsestStage(results: List<StepResult>): Int {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) {
            return 0
        }
        return valid.minOf { it.stageIndex }
    }

    /** 各阶档名（由粗到细）：固定五段顺序，供工序卡逐行渲染。 */
    fun stageLabels(): List<String> {
        return StepStage.values().map { it.label }
    }

    /** 某阶是否属粗工序：阶号不超过 2 为粗，与 coarseRatio 口径一致。 */
    fun isCoarseStage(stageIndex: Int): Boolean = stageIndex in 1..2

    /** 合法样本占比：总数为 0 时退回 0.0，供工序合格率看板直接取用。 */
    fun validRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.ok }.toDouble() / results.size
    }

    /** 边界命中样本数：供质检核对边界归属口径是否被遵守。 */
    fun boundaryHitCount(results: List<StepResult>): Int {
        return results.count { it.ok && it.boundaryHit }
    }
}
