package io.legado.app.core.host.borestemstep

import kotlin.math.isFinite

/**
 * 通膛分阶 Host：实测内径 → 边界比较 → 落档与工序映射 → 晋级建议。
 * 边界归属在 Model 写死为归高阶，Host 只按闭下界比较，不再另判相等。
 */
class BoreStemStepHost {

    /** 单件落档判定。非有限值、越界均返回错误码结果，不抛异常。 */
    fun classify(input: StepInput): StepResult {
        if (!input.airwayDiameterMm.isFinite()) {
            return fail(STEP_CODE_NON_FINITE, input.airwayDiameterMm)
        }
        if (input.airwayDiameterMm < STEP_DIAMETER_MIN_MM) {
            return fail(STEP_CODE_BELOW_MIN, input.airwayDiameterMm)
        }
        if (input.airwayDiameterMm > STEP_DIAMETER_MAX_MM) {
            return fail(STEP_CODE_ABOVE_MAX, input.airwayDiameterMm)
        }
        val tier = locateTier(input.airwayDiameterMm)
        val advice = buildAdvice(tier, input.airwayDiameterMm)
        return StepResult(
            ok = true,
            errorCode = STEP_CODE_OK,
            tier = tier.tier,
            tierLabel = tier.label,
            stageCode = tier.stageCode,
            stageLabel = tier.stageLabel,
            diameterMm = input.airwayDiameterMm,
            advice = advice,
            message = tier.note,
        )
    }

    /** 失败结果统一构造：advice 置空，文案取错误码表。 */
    private fun fail(code: Int, diameter: Double): StepResult {
        return StepResult(
            ok = false,
            errorCode = code,
            tier = 0,
            tierLabel = "",
            stageCode = 0,
            stageLabel = "",
            diameterMm = diameter,
            advice = null,
            message = STEP_CODE_MESSAGES[code] ?: "未知错误",
        )
    }

    /**
     * 按闭下界定位档级：d ≥ lower 且 d < upper 落入该档；边界 d == lower 归本档（高阶）。
     * 适用条件：内径已通过有限性与区间校验；TIERS 按档序排列。
     */
    private fun locateTier(diameterMm: Double): StepTier {
        TIERS.forEach { tier ->
            if (diameterMm >= tier.lowerMm && diameterMm < tier.upperMm) {
                return tier
            }
        }
        // 兜底：合法上限 10.0 不满足上界开区间，归入末档；防御循环空匹配。
        return TIERS.last()
    }

    /**
     * 生成晋级建议：距下一档下限的缺口 = 下一档下限 − 当前内径；末档缺口记 0.0。
     * 适用条件：当前档已确定；缺口为正表示仍需扩膛，为零表示已贴下一档边界。
     */
    private fun buildAdvice(tier: StepTier, diameterMm: Double): StepAdvice {
        val nextStageCode = TIER_NEXT_STAGE[tier.tier] ?: 0
        val nextLabel = STAGE_LABELS[nextStageCode] ?: "无后续"
        val nextTier = TIERS.firstOrNull { it.tier == tier.tier + 1 }
        val gap = if (nextTier == null) 0.0 else nextTier.lowerMm - diameterMm
        val note = if (nextTier == null) "已达完工档" else "距下一档下限还差 ${gap.coerceAtLeast(0.0)} mm"
        return StepAdvice(
            currentTier = tier.tier,
            nextStageCode = nextStageCode,
            nextStageLabel = nextLabel,
            gapToNextMm = gap.coerceAtLeast(0.0),
            note = note,
        )
    }

    /** 批量落档：顺序保留，失败条目标错不中断。 */
    fun classifyAll(inputs: List<StepInput>): List<StepResult> {
        return inputs.map { classify(it) }
    }

    /** 幂等校验：同值两次落档结果全等。 */
    fun classifyTwiceEqual(input: StepInput): Boolean {
        return classify(input) == classify(input)
    }

    /** 批次内是否存在末档完工件：空批回退 false，避免无数据误报达标。 */
    fun hasFinished(results: List<StepResult>): Boolean {
        return results.any { it.ok && it.tier == 4 }
    }

    /** 单件标准工时注记：取档级工时；失败条目回退 0.0，不计入工时口径。 */
    fun estimateLaborMin(result: StepResult): Double {
        if (!result.ok) return 0.0
        return TIERS.firstOrNull { it.tier == result.tier }?.laborMin ?: 0.0
    }

    /** 批次标准工时合计：只计成功条目，失败条目不摊入工时。 */
    fun batchLaborMin(results: List<StepResult>): Double {
        return results.filter { it.ok }.sumOf { estimateLaborMin(it) }
    }

    /** 单件距上档边界余量：落档条目取档级余量，失败条目回退 0.0。 */
    fun upperMargin(result: StepResult): Double {
        if (!result.ok) return 0.0
        val tier = TIERS.firstOrNull { it.tier == result.tier } ?: return 0.0
        return upperMarginMm(tier, result.diameterMm)
    }

    /** 批次拒收计数：与统计层 rejected 口径一致，供上层快速对齐批次长度。 */
    fun rejectedCount(results: List<StepResult>): Int {
        return results.count { !it.ok }
    }
}
