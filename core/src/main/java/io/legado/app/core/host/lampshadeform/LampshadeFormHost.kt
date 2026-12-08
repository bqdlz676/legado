package io.legado.app.core.host.lampshadeform

import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 灯罩几何计算宿主。
 * 适用条件：输入为实数尺寸；所有非法情况以错误码返回 Model，绝不抛异常。
 * 为什么不抛：批量排版/地图链路会喂入脏数据，抛异常会中断整批；错误码可被 Stats 归类兜底。
 */
class LampshadeFormHost {

    /**
     * 主入口：高 / 径 / 孔 → 遮光角、照度衰减率、均匀度。
     * 为什么六道闸与几何折算收口在本入口：非有限/负向/零径/超孔/零高/超量程的先后拦截顺序只随本入口固定，
     * 外部不就地改尺寸口径，保证同一入参重复评估错误码与几何值一致，非法件落成带错误码的确定快照。
     */
    fun evaluate(heightMm: Double, diameterMm: Double, apertureMm: Double): LampshadeFormModel {
        // 第一道闸：NaN/Inf 会让任何算术扩散成 NaN，必须在入口拦下，不进几何公式。
        if (!heightMm.isFinite() || !diameterMm.isFinite() || !apertureMm.isFinite()) {
            return LampshadeFormModel.invalid(
                heightMm, diameterMm, apertureMm,
                LampshadeFormModel.ERR_NAN, "入参含非有限数值"
            )
        }
        // 第二道闸：负尺寸在几何上无意义，统一归为负向非法，不区分哪一项为负。
        if (heightMm < 0.0 || diameterMm < 0.0 || apertureMm < 0.0) {
            return LampshadeFormModel.invalid(
                heightMm, diameterMm, apertureMm,
                LampshadeFormModel.ERR_NEGATIVE, "尺寸不允许为负"
            )
        }
        // 第三道闸：口径为零则半径分母不可用，遮光角无从谈起。
        if (diameterMm == 0.0) {
            return LampshadeFormModel.invalid(
                heightMm, diameterMm, apertureMm,
                LampshadeFormModel.ERR_ZERO_DIAMETER, "灯罩口径为零"
            )
        }
        // 第四道闸：孔径大于口径自相矛盾，开孔不可能超出罩面。
        if (apertureMm > diameterMm) {
            return LampshadeFormModel.invalid(
                heightMm, diameterMm, apertureMm,
                LampshadeFormModel.ERR_APERTURE_OVER, "孔径大于口径"
            )
        }
        // 第五道闸：高度为零时退避量除以零，遮光角成为不定式。
        if (heightMm == 0.0) {
            return LampshadeFormModel.invalid(
                heightMm, diameterMm, apertureMm,
                LampshadeFormModel.ERR_ZERO_HEIGHT, "灯罩高度为零"
            )
        }
        // 第六道闸：极巨值超量程，封顶前先判非法，避免下游统计被极值拉偏。
        if (heightMm > LampshadeFormModel.MAX_DIM_MM ||
            diameterMm > LampshadeFormModel.MAX_DIM_MM ||
            apertureMm > LampshadeFormModel.MAX_DIM_MM
        ) {
            return LampshadeFormModel.invalid(
                heightMm, diameterMm, apertureMm,
                LampshadeFormModel.ERR_OUT_OF_RANGE, "尺寸超出量程"
            )
        }

        // 极微值钳到下限：分母安全，同时保留"接近零"的几何趋势。
        val h = max(heightMm, LampshadeFormModel.MIN_DIM_MM)
        val d = max(diameterMm, LampshadeFormModel.MIN_DIM_MM)
        val a = apertureMm.coerceIn(0.0, d)

        val rimRadius = d / 2.0
        val holeRadius = a / 2.0
        // 遮光角：侧壁从开孔边缘到罩口边缘的水平退避量除以净高，反正切取角。
        // 为什么用 atan2(退避, 高)：退避为零（孔与口同径）时角为 0°，符合直筒无遮光直觉；
        // 孔半径不大于口半径，退避非负，角度落在 0..90°。
        val backOff = rimRadius - holeRadius
        val angleRad = atan2(backOff, h)
        val angleDeg = Math.toDegrees(angleRad)

        // 衰减率：孔口面积占罩口面积的平方比，剩余被罩面截获；孔为零时截走全部光。
        val apertureRatio = if (rimRadius <= 0.0) 1.0 else holeRadius / rimRadius
        val attenuation = 1.0 - apertureRatio * apertureRatio

        // 均匀度：遮光角越接近水平（退避大、角小），出光越往中心聚，均匀度越低；
        // 用 sin(角) 刻画竖向铺开程度，再乘孔口开放比，钳到 0..1 防止浮点越界。
        val openness = apertureRatio
        val uniformity = min(1.0, max(0.0, sin(angleRad) * (0.5 + 0.5 * openness)))

        return LampshadeFormModel(
            heightMm = h,
            diameterMm = d,
            apertureMm = a,
            shieldingAngleDeg = angleDeg,
            attenuationRate = attenuation,
            uniformity = uniformity,
            errorCode = 0,
            errorMessage = ""
        )
    }

    /** 批量评估：逐条独立计算，单条失败不连累其余条目。 */
    fun evaluateAll(inputs: List<Triple<Double, Double, Double>>): List<LampshadeFormModel> =
        inputs.map { evaluate(it.first, it.second, it.third) }

    /** 合法判读：供 Stats 与测试复用，避免各处各写一套错误码口径。 */
    fun isValid(model: LampshadeFormModel): Boolean = model.isValid

    /**
     * 两条结果按均匀度排序比较：均匀度高者在前；非法条目排在合法条目之后。
     * 适用条件：灯位初选阶段做横向对比，不修改原模型。
     */
    fun compareByUniformity(a: LampshadeFormModel, b: LampshadeFormModel): Int = when {
        a.isValid && b.isValid -> b.uniformity.compareTo(a.uniformity)
        a.isValid -> -1
        b.isValid -> 1
        else -> 0
    }

    /** 单字段预检：返回首个非法错误码；全合法返回 0，供上层表单即时校验。 */
    fun firstErrorCode(heightMm: Double, diameterMm: Double, apertureMm: Double): Int =
        evaluate(heightMm, diameterMm, apertureMm).errorCode

    /**
     * 斜距衰减：沿侧壁斜线方向的距离平方反比系数。
     * 为什么补这一项：平面面积比只刻画截光，斜距衰减刻画工作面照度随距离的跌落，二者口径不同。
     * 适用条件：模型合法时才计算；非法快照返回 NaN，不参与排序与统计。
     */
    fun slantDecay(model: LampshadeFormModel): Double {
        if (!model.isValid) return Double.NaN
        val slant = Math.sqrt(model.heightMm * model.heightMm + model.backOffMm * model.backOffMm)
        if (slant <= 0.0) return 0.0
        val ratio = model.heightMm / slant
        return ratio * ratio
    }

    /** 按均匀度降序返回排序后的快照副本；非法条目沉底，不改原列表。 */
    fun rankByUniformity(models: List<LampshadeFormModel>): List<LampshadeFormModel> =
        models.sortedWith { a, b -> compareByUniformity(a, b) }

    /** 高度单项预检：供表单逐字段提示，错误码与主入口保持同一套口径。 */
    fun heightErrorCode(heightMm: Double): Int = when {
        !heightMm.isFinite() -> LampshadeFormModel.ERR_NAN
        heightMm < 0.0 -> LampshadeFormModel.ERR_NEGATIVE
        heightMm == 0.0 -> LampshadeFormModel.ERR_ZERO_HEIGHT
        heightMm > LampshadeFormModel.MAX_DIM_MM -> LampshadeFormModel.ERR_OUT_OF_RANGE
        else -> 0
    }

    /** 口径单项预检：零径与负径分别对应不同错误码，便于定位表单问题字段。 */
    fun diameterErrorCode(diameterMm: Double): Int = when {
        !diameterMm.isFinite() -> LampshadeFormModel.ERR_NAN
        diameterMm < 0.0 -> LampshadeFormModel.ERR_NEGATIVE
        diameterMm == 0.0 -> LampshadeFormModel.ERR_ZERO_DIAMETER
        diameterMm > LampshadeFormModel.MAX_DIM_MM -> LampshadeFormModel.ERR_OUT_OF_RANGE
        else -> 0
    }

    /** 开孔单项预检：负孔、超口径、超量程分别收口，错误码语义与主入口一致。 */
    fun apertureErrorCode(apertureMm: Double, diameterMm: Double): Int = when {
        !apertureMm.isFinite() -> LampshadeFormModel.ERR_NAN
        apertureMm < 0.0 -> LampshadeFormModel.ERR_NEGATIVE
        apertureMm > diameterMm -> LampshadeFormModel.ERR_APERTURE_OVER
        apertureMm > LampshadeFormModel.MAX_DIM_MM -> LampshadeFormModel.ERR_OUT_OF_RANGE
        else -> 0
    }

    /** 量程预检：三项是否都在有限区间内，供表单提交前整体判读，不触发几何计算。 */
    fun isWithinRange(heightMm: Double, diameterMm: Double, apertureMm: Double): Boolean =
        heightMm.isFinite() && diameterMm.isFinite() && apertureMm.isFinite() &&
            heightMm >= LampshadeFormModel.MIN_DIM_MM &&
            heightMm <= LampshadeFormModel.MAX_DIM_MM &&
            diameterMm >= LampshadeFormModel.MIN_DIM_MM &&
            diameterMm <= LampshadeFormModel.MAX_DIM_MM &&
            apertureMm >= 0.0 && apertureMm <= LampshadeFormModel.MAX_DIM_MM

    /** 遮光角弧度访问器：需要三角复用的上层直接取弧度，不必再由角度反算。 */
    fun shieldingAngleRad(model: LampshadeFormModel): Double =
        if (model.isValid) Math.toRadians(model.shieldingAngleDeg) else Double.NaN

    /** 两条结果平均均匀度：非法条目按 0 沉底，供初选清单概览，不改原模型。 */
    fun averageUniformity(a: LampshadeFormModel, b: LampshadeFormModel): Double {
        val ua = if (a.isValid) a.uniformity else 0.0
        val ub = if (b.isValid) b.uniformity else 0.0
        return (ua + ub) / 2.0
    }
}
