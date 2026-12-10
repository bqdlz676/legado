package io.legado.app.core.host.coinageform

import kotlin.math.PI
import kotlin.math.max

/**
 * 钱形估算宿主：纯 JVM 几何推算，不依赖平台类型；越界转错误码，全程不抛异常。
 * 本层只出 State/Action，不写日志、不读系统钟；时间类需求由上层入参带入。
 */
class CoinageFormHost(private val spec: CoinageFormSpec? = null) {

    private var state: CoinageFormState = CoinageFormState.Idle
    private var lastResult: CoinageFormResult? = null

    /** 当前状态只读出口：上层拿 State 分流，不直接摸内部可变字段。 */
    fun state(): CoinageFormState = state

    /**
     * 动作分派：Measure 走校验加估算，Reset 归零；两分支各自单语句，无需加花括号。
     * 为什么收口在这一个分派：状态流转与失败回执只此一处改内部可变字段，
     * 外部不直接置 state/lastResult，保证 Idle/Ready/Failed 三态迁移口径一致。
     */
    fun dispatch(action: CoinageFormAction): CoinageFormState {
        return when (action) {
            is CoinageFormAction.Measure -> measure(action.diameterMm, action.holeMm, action.thicknessMm)
            CoinageFormAction.Reset -> reset()
        }
    }

    /**
     * 校验顺序：先有限性，再直径正负，再穿径合法，再厚度。
     * 闸序有讲究：NaN 先于正负判，否则 `NaN <= 0` 恒假会漏进下一道闸。
     */
    private fun measure(diameterMm: Double, holeMm: Double, thicknessMm: Double): CoinageFormState {
        val finite = diameterMm.isFinite() && holeMm.isFinite() && thicknessMm.isFinite()
        if (!finite) {
            return fail(CoinageFormError.E_DIM_NON_FINITE, diameterMm, holeMm, thicknessMm)
        }
        if (diameterMm <= CoinageFormRules.MIN_DIAMETER_MM) {
            return fail(CoinageFormError.E_DIAMETER_NON_POSITIVE, diameterMm, holeMm, thicknessMm)
        }
        if (holeMm < CoinageFormRules.MIN_HOLE_MM) {
            return fail(CoinageFormError.E_HOLE_NEGATIVE, diameterMm, holeMm, thicknessMm)
        }
        if (holeMm >= diameterMm) {
            return fail(CoinageFormError.E_HOLE_GE_DIAMETER, diameterMm, holeMm, thicknessMm)
        }
        if (thicknessMm <= CoinageFormRules.MIN_THICKNESS_MM) {
            return fail(CoinageFormError.E_THICKNESS_NON_POSITIVE, diameterMm, holeMm, thicknessMm)
        }
        val result = compute(diameterMm, holeMm, thicknessMm)
        lastResult = result
        state = CoinageFormState.Ready(result)
        return state
    }

    /** 几何推算：有效面积=外圆减穿孔当量圆；穿口按等效圆孔折减，方穿需另算方孔面积。 */
    private fun compute(d: Double, h: Double, t: Double): CoinageFormResult {
        val material = spec?.material ?: CoinageMaterial.BRONZE
        val solidAreaMm2 = PI / 4.0 * d * d
        val holeAreaMm2 = PI / 4.0 * h * h
        val areaMm2 = solidAreaMm2 - holeAreaMm2
        val outerPerimeterMm = PI * d
        val innerPerimeterMm = PI * h
        val volumeMm3 = areaMm2 * t
        val volumeCm3 = volumeMm3 * CoinageFormRules.CM3_PER_MM3
        val weightG = volumeCm3 * material.densityGPerCm3
        val areaCm2 = areaMm2 * CoinageFormRules.CM2_PER_MM2
        val holeRatio = h / d
        val thicknessRatio = t / d
        val profile = classifyProfile(thicknessRatio)
        val safeArea = max(areaMm2, 0.0)
        val safeVolume = max(volumeMm3, 0.0)
        val safeWeight = max(weightG, 0.0)
        return CoinageFormResult(
            diameterMm = d,
            holeMm = h,
            thicknessMm = t,
            material = material,
            solidAreaMm2 = max(solidAreaMm2, 0.0),
            holeAreaMm2 = max(holeAreaMm2, 0.0),
            areaMm2 = safeArea,
            areaCm2 = max(areaCm2, 0.0),
            outerPerimeterMm = outerPerimeterMm,
            innerPerimeterMm = innerPerimeterMm,
            volumeMm3 = safeVolume,
            weightG = safeWeight,
            holeRatio = holeRatio,
            thicknessRatio = thicknessRatio,
            profile = profile,
            error = CoinageFormError.OK,
        )
    }

    /**
     * 廓型判定：厚径比 ≥0.12 为厚型，0.07–0.12 为常规，低于 0.07 为薄型。
     * 阈值取传世圆钱常见区间；等值归属写死：0.12 归厚型，0.07 归常规。
     */
    private fun classifyProfile(thicknessRatio: Double): CoinageFormProfile {
        // 等值归属边界加 1e-9 容差，避免 t/d 浮点误差把恰好落在阈值上的比值压到下一档。
        val eps = 1.0e-9
        return when {
            thicknessRatio + eps >= CoinageFormProfile.THICK.upperRatio -> CoinageFormProfile.THICK
            thicknessRatio + eps >= CoinageFormProfile.REGULAR.upperRatio -> CoinageFormProfile.REGULAR
            else -> CoinageFormProfile.THIN
        }
    }

    /** 铸重误差带：按估算重量上下浮动 8%，供入库标重区间，超出带宽提示偏铸或残损。 */
    fun weightBand(result: CoinageFormResult): Pair<Double, Double> {
        val low = result.weightG * (1.0 - CoinageFormRules.MINT_TOLERANCE)
        val high = result.weightG * (1.0 + CoinageFormRules.MINT_TOLERANCE)
        return max(low, 0.0) to high
    }

    /** 两枚对照：差值=本枚减对照枚；等值时 heavier 取 false，避免并列误判。 */
    fun compare(other: CoinageFormResult): CoinageFormComparison? {
        val base = lastResult ?: return null
        val delta = base.weightG - other.weightG
        return CoinageFormComparison(
            baseWeightG = base.weightG,
            otherWeightG = other.weightG,
            deltaG = delta,
            heavier = delta > 0.0,
        )
    }

    private fun fail(error: CoinageFormError, d: Double, h: Double, t: Double): CoinageFormState {
        lastResult = null
        state = CoinageFormState.Failed(error, d, h, t)
        return state
    }

    private fun reset(): CoinageFormState {
        lastResult = null
        state = CoinageFormState.Idle
        return state
    }

    /** 最近一次成功结果供统计件取用；无记录返回 null，由 Stats 层兜底。 */
    fun lastResult(): CoinageFormResult? = lastResult

    /** 最近重量直读，空态返回 0.0，避免上层拆箱判空。 */
    fun lastWeightG(): Double = lastResult?.weightG ?: 0.0
}
