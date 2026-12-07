package io.legado.app.core.host.chopstickform

/**
 * 筷身形制批量汇总（Stats 层）。
 *
 * 职责：对一批 evaluate 结果做计数、均值、极值汇总。
 * 边界：空列表返回全零确定对象，不抛异常；错误件不计入均值与极值，
 * 避免坏数据把汇总拉偏。
 */

/** 批量汇总结果。 */
data class ChopstickFormSummary(
    /** 校验通过的件数。 */
    val validCount: Int,
    /** 校验未通过的件数。 */
    val invalidCount: Int,
    /** 有效件平均握持区长度（mm）；无有效件时为 0。 */
    val avgGripLengthMm: Double,
    /** 有效件双筷耗料合计（mm³）。 */
    val totalPairVolumeMm3: Double,
    /** 有效件最小截面积递减率；无有效件时为 0。 */
    val minTaperRate: Double,
    /** 有效件最大截面积递减率；无有效件时为 0。 */
    val maxTaperRate: Double,
    /** 有效件平均单根净重（g）。 */
    val avgSingleMassG: Double,
    /** 有效件双根净重合计（g）。 */
    val totalPairMassG: Double,
    /** 有效件最小长径比；无有效件时为 0。 */
    val minLengthToDiameter: Double,
    /** 有效件最大长径比；无有效件时为 0。 */
    val maxLengthToDiameter: Double,
    /** 有效件平均头尾径差（mm）。 */
    val avgDiameterDropMm: Double,
    /** 有效件平均半锥角（度）。 */
    val avgTaperAngleDeg: Double
)

object ChopstickFormStats {

    /**
     * 汇总一批形制结果。
     *
     * 为什么错误件单列计数：耗料与递减率是工艺派生量，错误件本身没有可信派生值，
     * 混入均值会同时拉低均值并污染极值；单列后上层可单独看良率。
     * 幂等：只读入参列表，不修改元素，重复调用结果一致。
     */
    fun summarize(results: List<ChopstickFormResult>): ChopstickFormSummary {
        val valid = results.filter { it.code == FormCode.OK }
        val invalid = results.size - valid.size

        if (valid.isEmpty()) {
            return ChopstickFormSummary(
                validCount = 0,
                invalidCount = invalid,
                avgGripLengthMm = 0.0,
                totalPairVolumeMm3 = 0.0,
                minTaperRate = 0.0,
                maxTaperRate = 0.0,
                avgSingleMassG = 0.0,
                totalPairMassG = 0.0,
                minLengthToDiameter = 0.0,
                maxLengthToDiameter = 0.0,
                avgDiameterDropMm = 0.0,
                avgTaperAngleDeg = 0.0
            )
        }

        val gripSum = valid.sumOf { it.gripLengthMm }
        val pairSum = valid.sumOf { it.pairVolumeMm3 }
        val taperMin = valid.minOf { it.taperRate }
        val taperMax = valid.maxOf { it.taperRate }
        val massSum = valid.sumOf { it.singleMassG }
        val pairMassSum = valid.sumOf { it.pairMassG }
        val ldrMin = valid.minOf { it.lengthToDiameterRatio }
        val ldrMax = valid.maxOf { it.lengthToDiameterRatio }
        val dropSum = valid.sumOf { it.diameterDropMm }
        val angleSum = valid.sumOf { it.taperAngleDeg }
        val n = valid.size

        return ChopstickFormSummary(
            validCount = n,
            invalidCount = invalid,
            avgGripLengthMm = gripSum / n,
            totalPairVolumeMm3 = pairSum,
            minTaperRate = taperMin,
            maxTaperRate = taperMax,
            avgSingleMassG = massSum / n,
            totalPairMassG = pairMassSum,
            minLengthToDiameter = ldrMin,
            maxLengthToDiameter = ldrMax,
            avgDiameterDropMm = dropSum / n,
            avgTaperAngleDeg = angleSum / n
        )
    }

    /**
     * 良率：有效件占比，落在 [0,1]。
     * 适用条件：汇总后供注记展示；空批返回 0，不做除零。
     */
    fun yield(summary: ChopstickFormSummary): Double {
        val total = summary.validCount + summary.invalidCount
        if (total == 0) {
            return 0.0
        }
        return summary.validCount.toDouble() / total
    }

    /**
     * 耗料离散度：最大递减率与最小递减率之差。
     * 为什么看离散度：同批筷身锥度越齐，配双越省工；差值大说明料形参差。
     * 无有效件返回 0，不抛异常。
     */
    fun taperSpread(summary: ChopstickFormSummary): Double {
        return (summary.maxTaperRate - summary.minTaperRate).coerceAtLeast(0.0)
    }
}
