package io.legado.app.core.host.plowform

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tan
import kotlin.math.isfinite

/**
 * 犁具器形计算主持者：先验量程，再按楔入几何成算切入深度、阻力系数与磨损率。
 * 设计取向：越界返回带错误码的确定对象，绝不向上抛异常，
 * 保证批量注记时单条失实不会打断整链。
 */
class PlowFormHost {

    /**
     * 逐项校验入参，返回首项失败对应的错误码；全部通过返回 OK。
     * 校验顺序固定为「长—宽—角」，同一条记录只报最先失实的一项，
     * 避免一次回执堆满无关错误，便于农事人员逐件返修。
     */
    fun validate(input: PlowFormInput): Int {
        when {
            !input.lengthMm.isFinite() -> return PlowFormError.ERR_LENGTH_NAN
            input.lengthMm <= 0.0 -> return PlowFormError.ERR_LENGTH_NON_POS
            input.lengthMm > PlowFormRange.MAX_MM -> return PlowFormError.ERR_LENGTH_OVER
            !input.widthMm.isFinite() -> return PlowFormError.ERR_WIDTH_NAN
            input.widthMm <= 0.0 -> return PlowFormError.ERR_WIDTH_NON_POS
            input.widthMm > PlowFormRange.MAX_MM -> return PlowFormError.ERR_WIDTH_OVER
            !input.edgeAngleDeg.isFinite() -> return PlowFormError.ERR_ANGLE_NAN
            input.edgeAngleDeg <= 0.0 -> return PlowFormError.ERR_ANGLE_NON_POS
            input.edgeAngleDeg > PlowFormRange.MAX_ANGLE_DEG -> return PlowFormError.ERR_ANGLE_OVER
            else -> return PlowFormError.OK
        }
    }

    /**
     * 主入口：对单条器形成算三项力程指标。
     * 非法入参返回零值与错误码，错误消息同步给出；合法入参才进入几何公式。
     */
    fun evaluate(input: PlowFormInput): PlowFormResult {
        val code = validate(input)
        if (code != PlowFormError.OK) {
            return PlowFormResult(0.0, 0.0, 0.0, code, messageOf(code))
        }
        val angleRad = input.edgeAngleDeg * PI / 180.0
        val depthMm = computeDepth(input.widthMm, input.lengthMm, angleRad)
        val resistanceCoef = computeResistance(input.edgeAngleDeg)
        val wearRate = computeWear(input.lengthMm, input.widthMm, angleRad)
        return PlowFormResult(depthMm, resistanceCoef, wearRate, code, messageOf(code))
    }

    /**
     * 切入深度：刃宽在垂直方向的投影为宽 × sin(楔角)；
     * 再以刃长的六成封顶——穿土深度不得超过刃长的六成，否则刃体受力过长易折。
     * 适用条件：刃长、刃宽、楔角均已通过量程校验。
     */
    private fun computeDepth(widthMm: Double, lengthMm: Double, angleRad: Double): Double {
        val raw = widthMm * sin(angleRad)
        val cap = lengthMm * DEPTH_CAP_RATIO
        return if (raw > cap) cap else raw
    }

    /**
     * 阻力系数：1 度最锐取基底 0.35，90 度近垂直取上限 1.0，按角度线性插值。
     * 线性取向的理由：犁耕阻力随楔角变化在常规区间内近似单调，线性足够注记使用，
     * 不引入未经实测支持的高次曲线；适用 1–90 度量程。
     */
    private fun computeResistance(edgeAngleDeg: Double): Double {
        val ratio = edgeAngleDeg / PlowFormRange.MAX_ANGLE_DEG
        return RESIST_BASE + RESIST_SPAN * ratio
    }

    /**
     * 磨损率：薄刃（小楔角）刃口更薄、压强更集中，故以 1/tan(楔角/2) 表征刃口厚薄；
     * 再乘长宽悬殊比——刃长相对刃宽越悬殊，刃尖压强越大，磨损越快。
     * 结果夹在 WEAR_MIN 与 WEAR_MAX 之间，防止极端比例下磨损率发散。
     */
    private fun computeWear(lengthMm: Double, widthMm: Double, angleRad: Double): Double {
        val edgeThin = 1.0 / (tan(angleRad / 2.0) + WEAR_SMOOTH)
        val aspect = lengthMm / widthMm
        val raw = WEAR_BASE * edgeThin * aspect
        return raw.coerceIn(WEAR_MIN, WEAR_MAX)
    }

    /** 锋利度评级：刃角小为锐，大为钝，中间为中；阈值见 Model 常量。 */
    fun sharpnessOf(edgeAngleDeg: Double): String {
        return when {
            edgeAngleDeg <= PlowSharpness.SHARP_DEG -> PlowSharpness.LABEL_SHARP
            edgeAngleDeg >= PlowSharpness.DULL_DEG -> PlowSharpness.LABEL_DULL
            else -> PlowSharpness.LABEL_MID
        }
    }

    /** 磨损档位：按磨损率切轻 / 中 / 重三档。 */
    fun wearBandOf(wearRate: Double): String {
        return when {
            wearRate < PlowWearBand.LIGHT -> PlowWearBand.LABEL_LIGHT
            wearRate > PlowWearBand.HEAVY -> PlowWearBand.LABEL_HEAVY
            else -> PlowWearBand.LABEL_MID
        }
    }

    /** 长宽悬殊比：刃长除以刃宽；宽度为零时返回 0，避免除零。 */
    fun aspectRatio(lengthMm: Double, widthMm: Double): Double {
        if (widthMm <= 0.0) return 0.0
        return lengthMm / widthMm
    }

    /** 估算耕作阻力：切入深度乘阻力系数，深度为负时按零计。 */
    fun estimateForce(depthMm: Double, resistanceCoef: Double): Double {
        val safeDepth = if (depthMm < 0.0) 0.0 else depthMm
        return safeDepth * resistanceCoef
    }

    /** 单件检修注记：失实记录给出返修提示，不强行评级；角度取自原入参。 */
    fun noteOf(input: PlowFormInput, result: PlowFormResult): PlowFormNote {
        if (!result.isOk()) {
            return PlowFormNote(PlowWearBand.LABEL_MID, PlowSharpness.LABEL_MID, "器形失实，待返修后再评级")
        }
        val wearBand = wearBandOf(result.wearRate)
        val sharpness = sharpnessOf(input.edgeAngleDeg)
        val advice = when (wearBand) {
            PlowWearBand.LABEL_HEAVY -> "磨损偏重，安排磨砺刃口"
            PlowWearBand.LABEL_LIGHT -> "刃况尚好，继续使用"
            else -> "磨损中等，记入下次检修"
        }
        return PlowFormNote(wearBand, sharpness, advice)
    }

    /** 错误码到中文注记的映射；新增错误码必须在此补注，否则回执落空。 */
    private fun messageOf(code: Int): String = when (code) {
        PlowFormError.OK -> "成算正常"
        PlowFormError.ERR_LENGTH_NAN -> "刃长非有限值"
        PlowFormError.ERR_LENGTH_NON_POS -> "刃长非正"
        PlowFormError.ERR_LENGTH_OVER -> "刃长超出上限"
        PlowFormError.ERR_WIDTH_NAN -> "刃宽非有限值"
        PlowFormError.ERR_WIDTH_NON_POS -> "刃宽非正"
        PlowFormError.ERR_WIDTH_OVER -> "刃宽超出上限"
        PlowFormError.ERR_ANGLE_NAN -> "刃角非有限值"
        PlowFormError.ERR_ANGLE_NON_POS -> "刃角非正"
        PlowFormError.ERR_ANGLE_OVER -> "刃角超出直角"
        else -> "未知错误码"
    }

    companion object {

        /** 切入深度占刃长的封顶比例。 */
        private const val DEPTH_CAP_RATIO = 0.6

        /** 阻力系数基底（最锐刃口）。 */
        private const val RESIST_BASE = 0.35

        /** 阻力系数可调跨度，加基底后落在 0.35–1.0。 */
        private const val RESIST_SPAN = 0.65

        /** 磨损率基础倍率。 */
        private const val WEAR_BASE = 0.08

        /** 磨损率平滑项，避免楔角趋零时分母坍缩。 */
        private const val WEAR_SMOOTH = 0.15

        /** 磨损率下限。 */
        private const val WEAR_MIN = 0.01

        /** 磨损率上限。 */
        private const val WEAR_MAX = 1.0
    }
}
