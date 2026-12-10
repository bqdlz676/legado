package io.legado.app.core.host.loomshuttleform

import kotlin.math.PI
import kotlin.math.abs

/**
 * 构件模型：记录梭箱构件的公称尺寸与安装角（机械构件层，不接平台视图）。
 *
 * 口径说明：
 * - 长度、宽度单位均为毫米（mm），安装角单位为角度制（°）。
 * - 本模型只承载原始录入值，合法性判定集中在 [validate]，Host 层不重复造规则。
 * - 形状与长宽比等派生量也挂在模型上，保证多处取用同一口径。
 */
data class FormModel(
    val lengthMm: Double,
    val widthMm: Double,
    val angleDeg: Double
) {

    /** 录入校验结果码：越界一律返回码，不抛异常，调用方按码取兜底对象。 */
    enum class FormCode {
        /** 全部入参合法，可参与冲程计算。 */
        OK,

        /** 任一尺寸或角度为 NaN：无法参与几何投影，先拦在数值层。 */
        NAN_INPUT,

        /** 长度非正：构件长度必须大于 0，0 与负值都不是可用实体。 */
        INVALID_LENGTH,

        /** 宽度非正：宽度同理必须大于 0。 */
        INVALID_WIDTH,

        /** 安装角超出 ±90°：投影几何在直角之外不再有工程意义。 */
        INVALID_ANGLE,

        /** 尺寸超上限：录入值过大，视为单位错误或脏数据。 */
        DIM_OUT_OF_RANGE
    }

    /** 长宽比形状分类：用于判断构件是长件、近方件还是宽件。 */
    enum class FormShape(val label: String) {
        LONG("长件"),
        SQUARE("近方"),
        WIDE("宽件")
    }

    companion object {
        /** 构件长度/宽度上限：100000 mm（100 m），超过即判定为录入越界。 */
        const val MAX_DIM_MM: Double = 100000.0

        /** 安装角绝对值上限：90°，与冲程方向垂直为止。 */
        const val ANGLE_LIMIT_DEG: Double = 90.0

        /** 尺寸非正的判定阈值：≤0 即非法，不使用负零模糊地带。 */
        const val MIN_DIM_MM: Double = 0.0

        /** 长宽比上界：≥2 判长件。 */
        const val ASPECT_LONG: Double = 2.0

        /** 长宽比下界：≤0.5 判宽件，介于两者之间为近方件。 */
        const val ASPECT_WIDE: Double = 0.5
    }

    /**
     * 逐条校验并返回最先命中的错误码。
     *
     * 为什么先查 NaN：NaN 与任何值比较都为 false，若先比大小会漏判，
     * 因此 NaN 判定必须排在数值区间判定之前。
     * 适用条件：所有从外部录入构件尺寸的入口都应先过本方法。
     */
    fun validate(): FormCode {
        if (lengthMm.isNaN() || widthMm.isNaN() || angleDeg.isNaN()) {
            return FormCode.NAN_INPUT
        }
        if (lengthMm <= MIN_DIM_MM) {
            return FormCode.INVALID_LENGTH
        }
        if (widthMm <= MIN_DIM_MM) {
            return FormCode.INVALID_WIDTH
        }
        if (abs(angleDeg) > ANGLE_LIMIT_DEG) {
            return FormCode.INVALID_ANGLE
        }
        if (lengthMm > MAX_DIM_MM || widthMm > MAX_DIM_MM) {
            return FormCode.DIM_OUT_OF_RANGE
        }
        return FormCode.OK
    }

    /**
     * 全量诊断：返回所有命中的错误码，便于清单页一次性标出多处问题。
     *
     * 与 [validate] 的区别：validate 只取首错用于主流程放行；
     * diagnostics 不截断，供批量体检列出全部缺陷。
     */
    fun diagnostics(): List<FormCode> {
        val hits = mutableListOf<FormCode>()
        if (lengthMm.isNaN() || widthMm.isNaN() || angleDeg.isNaN()) {
            hits.add(FormCode.NAN_INPUT)
        }
        if (!lengthMm.isNaN() && lengthMm <= MIN_DIM_MM) {
            hits.add(FormCode.INVALID_LENGTH)
        }
        if (!widthMm.isNaN() && widthMm <= MIN_DIM_MM) {
            hits.add(FormCode.INVALID_WIDTH)
        }
        if (!angleDeg.isNaN() && abs(angleDeg) > ANGLE_LIMIT_DEG) {
            hits.add(FormCode.INVALID_ANGLE)
        }
        if (!lengthMm.isNaN() && !widthMm.isNaN() &&
            (lengthMm > MAX_DIM_MM || widthMm > MAX_DIM_MM)
        ) {
            hits.add(FormCode.DIM_OUT_OF_RANGE)
        }
        return hits
    }

    /** 是否可进入几何计算：仅 OK 码允许 Host 投影。 */
    fun isValid(): Boolean = validate() == FormCode.OK

    /**
     * 长宽比 = 长度 / 宽度。
     *
     * 适用条件：宽度已通过非正校验；宽度为零时比值无意义，返回 NaN 由上层兜底。
     */
    fun aspectRatio(): Double = if (widthMm > 0.0) lengthMm / widthMm else Double.NaN

    /** 按长宽比分类形状；比值为 NaN 时归近方件作为兜底。 */
    fun shape(): FormShape {
        val ratio = aspectRatio()
        if (ratio.isNaN()) return FormShape.SQUARE
        return when {
            ratio >= ASPECT_LONG -> FormShape.LONG
            ratio <= ASPECT_WIDE -> FormShape.WIDE
            else -> FormShape.SQUARE
        }
    }

    /** 角度弧度值：Host 取三角前统一由此换算，避免各处重复乘 π/180。 */
    fun angleInRadians(): Double = angleDeg * PI / 180.0

    /** 是否长件：长宽比达到长件阈值，用于构件分组展示。 */
    fun isElongated(): Boolean = shape() == FormShape.LONG

    /** 是否宽件：长宽比落到宽件阈值以下。 */
    fun isWide(): Boolean = shape() == FormShape.WIDE

    /** 形状文字标签：与形状枚举同源，供列表直接展示。 */
    fun shapeLabel(): String = shape().label
}
