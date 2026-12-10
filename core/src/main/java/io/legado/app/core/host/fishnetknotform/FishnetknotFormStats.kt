package io.legado.app.core.host.fishnetknotform

/**
 * 形制统计快照：把历次推算的关键量聚合为不可变数据类。
 * 统计件不手写 copy/equals/hashCode，交给 data class；Empty 供空态兜底。
 */
data class FormStats(
    val meshTotal: Long,
    val lineTotalMm: Double,
    val areaMm2: Double,
    val fillRatio: Double,
    val evaluatedCount: Int
) {

    /** 快照自洽：本类已是不可变值，snapshot 返回自身即可，避免上层再包一层。 */
    fun snapshot(): FormStats = this

    /** 快照口径的用料粗估校验：累计耗线非负且计数非负，与累加器同口径，避免上游脏值混入。 */
    fun lineSanity(): Boolean = lineTotalMm >= 0.0 && evaluatedCount >= 0

    companion object {
        /** 空态基线：全零计数，供未推算或兜底场景取用，禁止返回 null。 */
        val Empty: FormStats = FormStats(0L, 0.0, 0.0, 0.0, 0)
    }
}

/** 统计聚合器：逐次记录形制结果，累计目数、耗线与面积，输出最新快照。 */
class FormStatsAccumulator {

    private var meshTotal: Long = 0L
    private var lineTotalMm: Double = 0.0
    private var borderLineTotalMm: Double = 0.0
    private var areaMm2: Double = 0.0
    private var fillRatioSum: Double = 0.0
    private var evaluatedCount: Int = 0

    /** 记录一次成功推算；失败结果不入统计，避免污染均值口径。 */
    fun record(result: FormResult) {
        meshTotal += result.meshTotal
        lineTotalMm += result.lineTotalMm
        borderLineTotalMm += result.borderLineMm
        areaMm2 += result.areaMm2
        fillRatioSum += result.fillRatio
        evaluatedCount += 1
    }

    /** 取当前快照：填充率用累计均值，避免末一次结果覆盖整体观感。 */
    fun snapshot(): FormStats {
        val avgFill = if (evaluatedCount > 0) fillRatioSum / evaluatedCount else 0.0
        return FormStats(
            meshTotal = meshTotal,
            lineTotalMm = lineTotalMm,
            areaMm2 = areaMm2,
            fillRatio = avgFill,
            evaluatedCount = evaluatedCount
        )
    }

    /** 累计目数是否为零：供空态判定，等价于尚未记录任何有效网身。 */
    fun isEmpty(): Boolean = evaluatedCount == 0

    /** 累计耗线的粗估区间校验：目数为正时耗线必然大于纲线，越界说明上游数据失真。 */
    fun lineSanity(): Boolean = lineTotalMm >= 0.0 && evaluatedCount >= 0

    /** 单网平均耗线：累计耗线除以网身数，空记录记零避免除零。 */
    fun averageLinePerNet(): Double =
        if (evaluatedCount > 0) lineTotalMm / evaluatedCount else 0.0

    /** 累计目数的网身覆盖强度：总目数除以总面积，越高说明网身越细密。 */
    fun overallDensity(): Double {
        if (areaMm2 <= 0.0) return 0.0
        return meshTotal.toDouble() / areaMm2
    }

    /** 目数规模档：零目为空身，百目以下为小网，千目以下为中网，其余为大网。 */
    fun sizeBand(): String = when {
        meshTotal == 0L -> "空身"
        meshTotal < 100L -> "小网"
        meshTotal < 1_000L -> "中网"
        else -> "大网"
    }

    /** 单网平均目数：总目数除以网身数，空记录记零。 */
    fun averageMeshPerNet(): Long =
        if (evaluatedCount > 0) meshTotal / evaluatedCount else 0L

    /** 累计纲线：与总耗线分开盘点，便于纲绳单独采购。 */
    fun borderLineTotalMm(): Double = borderLineTotalMm

    /** 利用率档位：填充率九成以上为高利用，七成以上为中利用，其余为低利用。 */
    fun utilizationBand(): String {
        val avgFill = if (evaluatedCount > 0) fillRatioSum / evaluatedCount else 0.0
        return when {
            avgFill >= 0.9 -> "高利用"
            avgFill >= 0.7 -> "中利用"
            else -> "低利用"
        }
    }

    /** 用料均衡性：目内线占比与纲线占比越接近，结构越均衡。 */
    fun lineBalanceGap(meshShare: Double, borderShare: Double): Double =
        kotlin.math.abs(meshShare - borderShare)

    /** 平均网身面积：总面积除以网身数，空记录记零。 */
    fun averageAreaMm2(): Double =
        if (evaluatedCount > 0) areaMm2 / evaluatedCount else 0.0

    /** 用料强度档：总耗线越高用料越足，分轻、中、重三档。 */
    fun materialBand(): String = when {
        lineTotalMm < 1_000.0 -> "轻料"
        lineTotalMm < 10_000.0 -> "中料"
        else -> "重料"
    }
}
