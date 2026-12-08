package io.legado.app.core.host.potplanterform

/**
 * 盆身形制批量汇总（potplanterform）。
 * 对一批候选盆样统计有效率、平均容积、最大容积与总用壁泥面积，供选型表排序前摸底。
 */

/** 批量汇总结果。 */
data class PotplanterFormStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val avgVolume: Double,
    val maxVolume: Double,
    val totalWallArea: Double,
    val validRate: Double
)

/** 汇总计算器：纯函数，重复调用同批输入得到同一结果。 */
object PotplanterFormStatsKeeper {

    /**
     * 汇总一批出参。
     * 只统计有效样的几何均值；无效样计入 invalid 但不参与均值，
     * 避免零值失败样把平均容积拉偏。
     */
    fun summarize(outcomes: List<PotplanterFormOutcome>): PotplanterFormStats {
        val total = outcomes.size
        val validOnes = outcomes.filter { it.isValid }
        val valid = validOnes.size
        val invalid = total - valid

        val avgVolume = if (valid == 0) {
            0.0
        } else {
            validOnes.map { it.measure.volume }.average()
        }

        val maxVolume = if (valid == 0) {
            0.0
        } else {
            validOnes.map { it.measure.volume }.maxOrNull() ?: 0.0
        }

        val totalWallArea = validOnes.map { it.measure.wallArea }.sum()

        val validRate = if (total == 0) {
            0.0
        } else {
            valid.toDouble() / total
        }

        return PotplanterFormStats(
            total = total,
            valid = valid,
            invalid = invalid,
            avgVolume = avgVolume,
            maxVolume = maxVolume,
            totalWallArea = totalWallArea,
            validRate = validRate
        )
    }

    /** 直接对输入批次汇总：先走主机逐条测算再聚合。 */
    fun summarizeInputs(inputs: List<PotplanterFormInput>): PotplanterFormStats =
        summarize(PotplanterFormHost.computeAll(inputs))

    /** 有效样中容积不小于给定下限的条数，用于筛大盆。 */
    fun countVolumeAtLeast(outcomes: List<PotplanterFormOutcome>, threshold: Double): Int =
        outcomes.count { it.isValid && it.measure.volume >= threshold }

    /** 有效样中壁面积不大于给定上限的条数，用于控泥料成本。 */
    fun countWallAreaAtMost(outcomes: List<PotplanterFormOutcome>, cap: Double): Int =
        outcomes.count { it.isValid && it.measure.wallArea <= cap }

    /** 有效样容积中位数；空集返回 0，偶数个取中间两值平均。 */
    fun medianVolume(outcomes: List<PotplanterFormOutcome>): Double {
        val vals = outcomes.filter { it.isValid }.map { it.measure.volume }.sorted()
        if (vals.isEmpty()) return 0.0
        val mid = vals.size / 2
        return if (vals.size % 2 == 1) vals[mid] else (vals[mid - 1] + vals[mid]) / 2.0
    }

    /** 有效样最小容积；空集返回 0。 */
    fun minVolume(outcomes: List<PotplanterFormOutcome>): Double =
        outcomes.filter { it.isValid }.map { it.measure.volume }.minOrNull() ?: 0.0

    /** 有效样平均口径；空集返回 0。 */
    fun averageMouth(outcomes: List<PotplanterFormOutcome>): Double =
        outcomes.filter { it.isValid }.map { it.measure.rimCircumference }.average()

    /** 全部有效样口沿周长合计，用于批量备口沿泥条。 */
    fun totalRimLength(outcomes: List<PotplanterFormOutcome>): Double =
        outcomes.filter { it.isValid }.map { it.measure.rimCircumference }.sum()

    /** 按尺寸档归组，返回各档盆样条数；未出现的档不计键。 */
    fun sizeClassBreakdown(inputs: List<PotplanterFormInput>): Map<PotplanterFormSizeClass, Int> {
        val outs = computeAndPair(inputs)
        return outs.groupingBy { PotplanterFormHost.sizeClass(it.first.mouthDia) }.eachCount()
    }

    /** 内部配对：输入与测算结果并排，供归组与复核共用。 */
    private fun computeAndPair(inputs: List<PotplanterFormInput>): List<Pair<PotplanterFormInput, PotplanterFormOutcome>> =
        inputs.map { it to PotplanterFormHost.compute(it) }

    /** 有效样里口径最阔的盆样 id 占位：返回口径数值，便于横向比阔。 */
    fun widestMouth(outcomes: List<PotplanterFormOutcome>): Double =
        outcomes.filter { it.isValid }.maxOfOrNull { it.measure.rimCircumference } ?: 0.0

    /** 全部有效样盆口面积合计，用于批量备口沿片料。 */
    fun totalMouthArea(outcomes: List<PotplanterFormOutcome>): Double =
        outcomes.filter { it.isValid }
            .map { it.measure.rimCircumference / Math.PI }
            .sumOf { PotplanterFormHost.mouthArea(it) }

    /** 有效样平均深径比；空集返回 0。 */
    fun averageDeepRatio(inputs: List<PotplanterFormInput>): Double {
        val ratios = inputs.map { PotplanterFormHost.deepRatio(it.height, it.mouthDia) }
        return if (ratios.isEmpty()) 0.0 else ratios.average()
    }

    /** 深径比超过给定阈值的阔口样条数。 */
    fun countWideMouth(inputs: List<PotplanterFormInput>, threshold: Double): Int =
        inputs.count { PotplanterFormHost.deepRatio(it.height, it.mouthDia) < threshold }

    /** 稳当盆样条数：底径达到口径一半以上。 */
    fun countStable(inputs: List<PotplanterFormInput>): Int =
        inputs.count { PotplanterFormHost.isStable(it.mouthDia, it.baseDia) }
}
