package io.legado.app.core.host.copperredstep

// Host 是落阶判定的执行层：校验氧分压后，按四道边界硬规则归入五阶。
// 为什么判定写成连续 if 而不是查表：边界归属规则（归高阶）在代码里逐条可见，
// 评审与改口径时一眼能核对；查表会把归属规则藏进数组下标，容易读反。
// 适用条件：输入单位 kPa；纯函数，同一读数两次落阶一致，不抛异常。

/** 还原分阶执行入口。 */
class CopperRedStepHost {

    /**
     * 单点落阶。
     * 校验顺序：非有限（NaN/无穷大）先判（NaN 比较恒 false，Inf 会被误当强氧）；再判负值；最后落阶。
     * 边界规则见 Model 边界注释：等于边界值归入高阶（更还原一侧）。
     */
    fun classify(pO2Kpa: Double): CopperRedStepOutput {
        if (!pO2Kpa.isFinite()) {
            return CopperRedStepOutput(
                step = CopperRedStep.STRONG_REDUCTION,
                stageIndex = CopperRedStep.STRONG_REDUCTION.stageIndex,
                boundaryNote = "非有限读数（NaN/无穷大），兜底强还原阶待复测",
                errorCode = CopperRedStepError.PO2_NAN
            )
        }
        if (pO2Kpa < 0.0) {
            return CopperRedStepOutput(
                step = CopperRedStep.OXIDATION,
                stageIndex = CopperRedStep.OXIDATION.stageIndex,
                boundaryNote = "负氧分压物理不成立，兜底氧化阶待复测",
                errorCode = CopperRedStepError.PO2_NEGATIVE
            )
        }

        val b1 = CopperRedStepBoundaries.B1_KPA
        val b2 = CopperRedStepBoundaries.B2_KPA
        val b3 = CopperRedStepBoundaries.B3_KPA
        val b4 = CopperRedStepBoundaries.B4_KPA

        return when {
            // 高于 b1 才是氧化；等于 b1 归轻还原（高阶）。
            pO2Kpa > b1 -> CopperRedStepOutput(
                CopperRedStep.OXIDATION, CopperRedStep.OXIDATION.stageIndex,
                "高于 b1=$b1 kPa，氧化", CopperRedStepError.OK
            )
            // b2 < pO2 ≤ b1：等于 b1 落这里，等于 b2 归中还原。
            pO2Kpa > b2 -> CopperRedStepOutput(
                CopperRedStep.LIGHT_REDUCTION, CopperRedStep.LIGHT_REDUCTION.stageIndex,
                "区间 ($b2, $b1] kPa，轻还原", CopperRedStepError.OK
            )
            // b3 < pO2 ≤ b2：等于 b2 落这里，等于 b3 归重还原。
            pO2Kpa > b3 -> CopperRedStepOutput(
                CopperRedStep.MEDIUM_REDUCTION, CopperRedStep.MEDIUM_REDUCTION.stageIndex,
                "区间 ($b3, $b2] kPa，中还原", CopperRedStepError.OK
            )
            // b4 < pO2 ≤ b3：等于 b3 落这里，等于 b4 归强还原。
            pO2Kpa > b4 -> CopperRedStepOutput(
                CopperRedStep.HEAVY_REDUCTION, CopperRedStep.HEAVY_REDUCTION.stageIndex,
                "区间 ($b4, $b3] kPa，重还原", CopperRedStepError.OK
            )
            // pO2 ≤ b4：含 b4 边界，归强还原。
            else -> CopperRedStepOutput(
                CopperRedStep.STRONG_REDUCTION, CopperRedStep.STRONG_REDUCTION.stageIndex,
                "≤ $b4 kPa，强还原", CopperRedStepError.OK
            )
        }
    }

    /** 批量落阶；逐项独立判定，顺序与输入一致，非法读数保留错误码。 */
    fun classifyMany(readings: List<Double>): List<CopperRedStepOutput> {
        return readings.map { classify(it) }
    }

    /** 相邻两次读数的转折：按阶位差定走向；任一侧非法记 INVALID，不比较兜底阶位。 */
    fun transition(prev: CopperRedStepOutput, curr: CopperRedStepOutput): CopperRedTransition {
        if (prev.errorCode != CopperRedStepError.OK || curr.errorCode != CopperRedStepError.OK) {
            return CopperRedTransition(prev.step, curr.step, CopperRedTrend.INVALID, 0)
        }
        val gap = curr.stageIndex - prev.stageIndex
        val trend = when {
            gap > 0 -> CopperRedTrend.REDUCING_DRIFT
            gap < 0 -> CopperRedTrend.OXIDIZING_DRIFT
            else -> CopperRedTrend.STEADY
        }
        return CopperRedTransition(prev.step, curr.step, trend, kotlin.math.abs(gap))
    }

    /** 整段序列走向：首末两个合法样比较；不足两个合法样（含全非法）记 INVALID。 */
    fun sequenceTrend(readings: List<Double>): CopperRedTrend {
        val valid = classifyMany(readings).filter { it.errorCode == CopperRedStepError.OK }
        if (valid.size < 2) return CopperRedTrend.INVALID
        val first = valid.first()
        val last = valid.last()
        val gap = last.stageIndex - first.stageIndex
        return when {
            gap > 0 -> CopperRedTrend.REDUCING_DRIFT
            gap < 0 -> CopperRedTrend.OXIDIZING_DRIFT
            else -> CopperRedTrend.STEADY
        }
    }

    /** 物理量程复核：读数落在 0–100 kPa 内才算物理可信；越量程交回复测。 */
    fun isPhysicallyPlausible(pO2Kpa: Double): Boolean {
        if (pO2Kpa.isNaN()) return false
        return pO2Kpa >= CopperRedStepPhysics.PO2_MIN_KPA &&
            pO2Kpa <= CopperRedStepPhysics.PO2_MAX_KPA
    }

    /** 阶位画像文本：标签 + 气氛描述 + 盯火提示，供报表直接取用。 */
    fun stageProfile(step: CopperRedStep): String {
        return "${step.label}：${step.description}；${step.firingNote}"
    }

    /**
     * 边界归属说明：供文档与测试对照。
     * 返回 true 表示边界值归高阶（更还原侧）；这是本写死规则的唯一出处，改规则只动这里与 Model。
     */
    fun boundaryOwnershipIsHigherStage(): Boolean {
        return true
    }
}
