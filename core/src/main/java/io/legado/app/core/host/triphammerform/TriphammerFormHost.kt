package io.legado.app.core.host.triphammerform

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.max

/**
 * 碓身形制宿主：把规格换算成抬锤角、抬升高度、单次冲击功与每分钟捣击次数。
 *
 * 工艺模型（水碓舂捣）：
 * 1. 水轮凸轮每转一周把碓杆尾端抬起一个行程，行程近似取轮半径；
 * 2. 碓杆绕支点转动，抬锤角由行程与杆长的几何比反推；
 * 3. 碓头抬升高度 = 杆长 × (1 − cos 抬锤角)；
 * 4. 单次冲击功 = 碓头重 × 重力 × 抬升高度（势能落锤，不计回弹与摩擦损耗）；
 * 5. 单凸轮结构下，每分钟捣击次数 = 额定转速（次/分与转/分一一对应）。
 *
 * 越界一律返回错误码与 Invalid 状态，不抛异常；除零在前置校验里挡死。
 */
class TriphammerFormHost {

    /**
     * 校验规格，返回错误码。
     * 为什么先判 NaN/无穷：isFinite 为否时后续任何比较都会失真，必须最先挡。
     */
    fun validate(spec: TriphammerFormSpec): TriphammerFormCode {
        if (!spec.wheelRadius.isFinite() || !spec.leverLength.isFinite() ||
            !spec.headWeight.isFinite() || !spec.nominalRpm.isFinite()
        ) {
            return TriphammerFormCode.NOT_FINITE
        }
        if (spec.wheelRadius < TRIPHAMMER_FORM_RADIUS_MIN ||
            spec.wheelRadius > TRIPHAMMER_FORM_RADIUS_MAX
        ) {
            return TriphammerFormCode.RADIUS_INVALID
        }
        if (spec.leverLength < TRIPHAMMER_FORM_LEVER_MIN ||
            spec.leverLength > TRIPHAMMER_FORM_LEVER_MAX
        ) {
            return TriphammerFormCode.LEVER_INVALID
        }
        if (spec.headWeight < TRIPHAMMER_FORM_WEIGHT_MIN ||
            spec.headWeight > TRIPHAMMER_FORM_WEIGHT_MAX
        ) {
            return TriphammerFormCode.HEAD_INVALID
        }
        if (spec.nominalRpm < TRIPHAMMER_FORM_RPM_MIN ||
            spec.nominalRpm > TRIPHAMMER_FORM_RPM_MAX
        ) {
            return TriphammerFormCode.RPM_INVALID
        }
        // 凸轮行程不可能超过杆长，否则几何上抬不起来；此判断在正数校验之后，避免与负参混淆。
        if (spec.wheelRadius > spec.leverLength) {
            return TriphammerFormCode.GEOMETRY_INVALID
        }
        return TriphammerFormCode.OK
    }

    /** 主入口：整段求值，返回 Ready / Invalid / Empty 三态之一，状态本身永不为 null。 */
    fun evaluate(spec: TriphammerFormSpec): TriphammerFormState {
        if (spec.isBlank) {
            return TriphammerFormState.Empty
        }
        val code = validate(spec)
        if (!code.valid) {
            return TriphammerFormState.Invalid(code, code.label)
        }
        val angleDeg = liftAngleDeg(spec.wheelRadius, spec.leverLength)
        val raised = raisedHeightM(spec.leverLength, angleDeg)
        val energy = impactEnergyJ(spec.headWeight, raised)
        val strokes = strokesPerMinute(spec.nominalRpm)
        return TriphammerFormState.Ready(
            spec = spec,
            angleDeg = angleDeg,
            raisedHeightM = raised,
            impactEnergyJ = energy,
            strokesPerMinute = strokes
        )
    }

    /** 便捷入口：裸四参求值，内部组装规格，便于调用方少传一个对象。 */
    fun evaluate(
        wheelRadius: Double,
        leverLength: Double,
        headWeight: Double,
        nominalRpm: Double
    ): TriphammerFormState = evaluate(
        TriphammerFormSpec(wheelRadius, leverLength, headWeight, nominalRpm)
    )

    /**
     * 抬锤角（度）。
     * 几何关系：行程 h = 轮半径，杆长 L，sin α = h / L；比值先夹到 [0,1] 防浮点越界反三角。
     * 适用条件：调用前已确认 L > 0 且 h ≤ L，这里不再重复除零防护。
     */
    private fun liftAngleDeg(wheelRadius: Double, leverLength: Double): Double {
        val ratio = wheelRadius / leverLength
        val clamped = max(0.0, min(1.0, ratio))
        return Math.toDegrees(asin(clamped))
    }

    /** 碓头抬升高度（米）：杆长沿竖直方向的投影差，1 − cos α 是被抬高的无量纲系数。 */
    private fun raisedHeightM(leverLength: Double, angleDeg: Double): Double {
        return leverLength * (1.0 - cos(Math.toRadians(angleDeg)))
    }

    /** 单次冲击功（焦耳）：重力势能 m·g·h；raised 已由合格几何保证非负。 */
    private fun impactEnergyJ(headWeight: Double, raisedHeightM: Double): Double {
        return headWeight * TRIPHAMMER_FORM_GRAVITY * raisedHeightM
    }

    /** 每分钟捣击次数：单凸轮每转一抬，转速即频次；转速已在上游校验为正。 */
    private fun strokesPerMinute(nominalRpm: Double): Double {
        return nominalRpm
    }

    /**
     * 逐字段体检：复用 Bounds 区间口径，返回四段布尔。
     * 适用条件：调用方只需定位越界字段、不需要完整状态时走此入口。
     */
    fun checkFields(spec: TriphammerFormSpec): TriphammerFormFieldCheck {
        return TriphammerFormFieldCheck(
            radiusOk = TriphammerFormBounds.radiusOk(spec.wheelRadius),
            leverOk = TriphammerFormBounds.leverOk(spec.leverLength),
            weightOk = TriphammerFormBounds.weightOk(spec.headWeight),
            rpmOk = TriphammerFormBounds.rpmOk(spec.nominalRpm)
        )
    }

    /** 凸轮抬升行程（米）：近似取轮半径；行程越大抬锤角越大。 */
    fun liftTravelM(spec: TriphammerFormSpec): Double = spec.wheelRadius

    /**
     * 杠杆行程比：行程 / 杆长，即 sin 抬锤角。
     * 为什么单列：几何越界（行程大于杆长）先看比值是否超过 1，比直接看角度更直观。
     */
    fun mechanicalRatio(spec: TriphammerFormSpec): Double {
        if (spec.leverLength <= 0.0) return 0.0
        return spec.wheelRadius / spec.leverLength
    }

    /**
     * 每小时冲击功总量（焦耳/时）：单次功 × 每分钟次数 × 60。
     * 适用条件：状态已 Ready；非 Ready 状态回 0，不凑数。
     */
    fun energyPerHourJ(state: TriphammerFormState): Double {
        return when (state) {
            is TriphammerFormState.Ready -> state.impactEnergyJ * state.strokesPerMinute * 60.0
            else -> 0.0
        }
    }

    /** 状态转快照：Ready 落数值，其余落 Empty 快照，保持映射非 null。 */
    fun toStats(state: TriphammerFormState): TriphammerFormStats {
        return when (state) {
            is TriphammerFormState.Ready -> TriphammerFormStats(
                angleDeg = state.angleDeg,
                raisedHeightM = state.raisedHeightM,
                impactEnergyJ = state.impactEnergyJ,
                strokesPerMinute = state.strokesPerMinute,
                isValid = true
            )
            else -> TriphammerFormStats.Empty
        }
    }

    /** 工艺注记短句：把状态压成一行人读文本，供注记层直出；不抛异常。 */
    fun describe(state: TriphammerFormState): String {
        return when (state) {
            is TriphammerFormState.Ready ->
                "抬锤 ${state.angleDeg}°，单次功 ${state.impactEnergyJ} J，每分 ${state.strokesPerMinute} 捣"
            is TriphammerFormState.Invalid -> "形制不合格：${state.reason}"
            TriphammerFormState.Empty -> "碓身未配置"
        }
    }

    /**
     * 几何体检：行程比夹到 [0,1]，是否可抬锤按轮径不超杆长判定。
     * 适用条件：杆长已校验为正；杆长非正回比值 0、几何不成立。
     */
    fun geometryCheck(spec: TriphammerFormSpec): TriphammerFormGeometryCheck {
        if (spec.leverLength <= 0.0) return TriphammerFormGeometryCheck(0.0, false)
        val ratio = (spec.wheelRadius / spec.leverLength).coerceIn(0.0, 1.0)
        return TriphammerFormGeometryCheck(ratio, spec.wheelRadius <= spec.leverLength)
    }

    /** 抬锤角弧度：供需要三角运算的上层直取，避免再由角度反算。 */
    fun angleRadians(state: TriphammerFormState): Double {
        return when (state) {
            is TriphammerFormState.Ready -> Math.toRadians(state.angleDeg)
            else -> 0.0
        }
    }

    /** 每小时捣击次数：频次 × 60；非 Ready 回 0。 */
    fun hourlyStrokes(state: TriphammerFormState): Double {
        return when (state) {
            is TriphammerFormState.Ready -> state.strokesPerMinute * 60.0
            else -> 0.0
        }
    }

    /** 字段注记清单：四段入参连同取值列成文本行，供注记层逐行列出。 */
    fun describeFields(spec: TriphammerFormSpec): List<String> {
        return listOf(
            "水轮半径 ${spec.wheelRadius} 米",
            "碓杆长 ${spec.leverLength} 米",
            "碓头重 ${spec.headWeight} 千克",
            "额定转速 ${spec.nominalRpm} 转/分"
        )
    }

    /** 形制是否可入算：状态为 Ready 即合格，其余一律 false。 */
    fun isReady(state: TriphammerFormState): Boolean = state is TriphammerFormState.Ready

    /** 单次冲击功（千焦）：焦耳值除以 1000，供大数值注记；非 Ready 回 0。 */
    fun impactEnergyKJ(state: TriphammerFormState): Double {
        return when (state) {
            is TriphammerFormState.Ready -> state.impactEnergyJ / 1000.0
            else -> 0.0
        }
    }

    /** 碓头抬升高度（厘米）：米值乘 100，贴合传统注记习惯；非 Ready 回 0。 */
    fun raisedHeightCm(state: TriphammerFormState): Double {
        return when (state) {
            is TriphammerFormState.Ready -> state.raisedHeightM * 100.0
            else -> 0.0
        }
    }

    /** 碓头重力（牛）：m·g；重量已在上游校验为正，这里只做换算。 */
    fun headForceN(headWeight: Double): Double = headWeight * TRIPHAMMER_FORM_GRAVITY

    /** 规格是否空身：直读 Spec.isBlank，封装成方法便于上层调用。 */
    fun isBlankSpec(spec: TriphammerFormSpec): Boolean = spec.isBlank

    /** 合格状态的规格原样回传；非 Ready 回空规格，保持返回非 null。 */
    fun specOf(state: TriphammerFormState): TriphammerFormSpec {
        return when (state) {
            is TriphammerFormState.Ready -> state.spec
            else -> TriphammerFormSpec.Empty
        }
    }

    /** 抬锤角文字注记：度值带单位；非 Ready 回空串。 */
    fun angleText(state: TriphammerFormState): String {
        return when (state) {
            is TriphammerFormState.Ready -> "${state.angleDeg}°"
            else -> ""
        }
    }

    /** 频次文字注记：每分捣击次数带单位；非 Ready 回空串。 */
    fun strokeText(state: TriphammerFormState): String {
        return when (state) {
            is TriphammerFormState.Ready -> "${state.strokesPerMinute} 次/分"
            else -> ""
        }
    }
}
