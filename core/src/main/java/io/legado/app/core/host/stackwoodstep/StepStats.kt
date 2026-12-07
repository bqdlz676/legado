package io.legado.app.core.host.stackwoodstep

/**
 * 分阶批次统计：汇总多次落阶结果，给出各阶计数、占比、主阶与阶间推移次数。
 * 空列表返回全零确定结构；占比按有效读数计算，异常读数单独计数。
 */
data class StepTally(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val counts: Map<StepStage, Int>,
    val distribution: Map<StepStage, Double>,
    val dominant: StepStage,
    val transitions: Int,
)

class StepStats {

    /** 汇总入口：五阶计数固定齐全，缺省阶记 0，避免上层按缺键取值。 */
    fun tally(results: List<StepResult>): StepTally {
        if (results.isEmpty()) {
            return emptyTally()
        }

        val counts = linkedMapOf(
            StepStage.PREP to 0,
            StepStage.LOAD to 0,
            StepStage.IGNITE to 0,
            StepStage.SMOTHER to 0,
            StepStage.EXTRACT to 0,
        )
        var valid = 0
        var error = 0

        for (result in results) {
            if (result.status == StepCode.OK) {
                valid += 1
                counts[result.stage] = (counts[result.stage] ?: 0) + 1
            } else {
                error += 1
            }
        }

        val distribution = distributionOf(counts, valid)
        val dominant = dominantOf(counts)
        val transitions = countTransitions(results)

        return StepTally(
            total = results.size,
            validCount = valid,
            errorCount = error,
            counts = counts,
            distribution = distribution,
            dominant = dominant,
            transitions = transitions,
        )
    }

    /** 占比：各阶计数除以有效读数；无有效读数时全阶占比为 0。 */
    private fun distributionOf(counts: Map<StepStage, Int>, valid: Int): Map<StepStage, Double> {
        val out = linkedMapOf<StepStage, Double>()
        for ((stage, count) in counts) {
            out[stage] = if (valid > 0) count.toDouble() / valid else 0.0
        }
        return out
    }

    /** 主阶：计数最多的一阶；并列时按阶序靠前者为准，保证结果确定。 */
    private fun dominantOf(counts: Map<StepStage, Int>): StepStage {
        var best = StepStage.PREP
        var bestCount = -1
        for (stage in StepStage.values()) {
            val count = counts[stage] ?: 0
            if (count > bestCount) {
                best = stage
                bestCount = count
            }
        }
        return best
    }

    /** 阶间推移：相邻两次读数阶序不同即计一次，用于判断升温过程是否连贯。 */
    private fun countTransitions(results: List<StepResult>): Int {
        var transitions = 0
        for (index in 1 until results.size) {
            if (results[index - 1].stage != results[index].stage) {
                transitions += 1
            }
        }
        return transitions
    }

    /** 处于指定阶的读数条数；无结果返回 0。 */
    fun countStage(results: List<StepResult>, stage: StepStage): Int {
        return results.count { it.status == StepCode.OK && it.stage == stage }
    }

    /** 有效读数占比：异常读数不计入分母之外，单独给出比例供注记参考。 */
    fun validRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val tally = tally(results)
        return tally.validCount.toDouble() / tally.total
    }

    /** 推移连贯度：阶间推移次数占相邻读数对数的比例，越高升温过程越连贯。 */
    fun transitionRatio(results: List<StepResult>): Double {
        if (results.size < 2) return 0.0
        val tally = tally(results)
        return tally.transitions.toDouble() / (results.size - 1)
    }

    /** 焖窑段占比：闭窑焖烧读数在有效读数中的比例。 */
    fun smotherShare(results: List<StepResult>): Double {
        val tally = tally(results)
        val count = tally.counts[StepStage.SMOTHER] ?: 0
        return if (tally.validCount > 0) count.toDouble() / tally.validCount else 0.0
    }

    /** 有效读数温度区间：返回最低与最高读数；无有效读数返回 0 到 0。 */
    fun temperatureRange(results: List<StepResult>): Pair<Double, Double> {
        val valid = results.filter { it.status == StepCode.OK }
        if (valid.isEmpty()) return Pair(0.0, 0.0)
        val temps = valid.map { it.temperatureC }
        return Pair(temps.minOrNull() ?: 0.0, temps.maxOrNull() ?: 0.0)
    }

    /** 是否全程推进到出炭阶：末条有效读数须为出炭。 */
    fun reachedExtract(results: List<StepResult>): Boolean {
        val valid = results.filter { it.status == StepCode.OK }
        if (valid.isEmpty()) return false
        return valid.last().stage == StepStage.EXTRACT
    }

    /** 出炭段占比：成炭读数在有效读数中的比例，反映窑次是否烧到末段。 */
    fun extractShare(results: List<StepResult>): Double {
        val tally = tally(results)
        val count = tally.counts[StepStage.EXTRACT] ?: 0
        return if (tally.validCount > 0) count.toDouble() / tally.validCount else 0.0
    }

    /** 备柴段读数条数：入窑前准备阶段的记录量。 */
    fun prepCount(results: List<StepResult>): Int {
        return countStage(results, StepStage.PREP)
    }

    /** 空态兜底：五阶计数为零，主阶回备柴，推移次数为零。 */
    private fun emptyTally(): StepTally {
        val zeros = linkedMapOf(
            StepStage.PREP to 0,
            StepStage.LOAD to 0,
            StepStage.IGNITE to 0,
            StepStage.SMOTHER to 0,
            StepStage.EXTRACT to 0,
        )
        return StepTally(
            total = 0,
            validCount = 0,
            errorCount = 0,
            counts = zeros,
            distribution = distributionOf(zeros, 0),
            dominant = StepStage.PREP,
            transitions = 0,
        )
    }
}
