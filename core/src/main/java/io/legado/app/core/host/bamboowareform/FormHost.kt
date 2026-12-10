package io.legado.app.core.host.bamboowareform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 器形计算宿主：校验口径/底径/高/篾距，再算侧面积、篾条总长、收口曲率。
 *
 * 适用条件：把器物近似为圆台（截头圆锥），篾料分横编走圈；
 * 异形器（提梁、双耳、收口外翻）不在本模型覆盖范围，由上层另行注记。
 * 设计约束：任何非法入参都返回带错误码的确定结果，不抛异常、不除零。
 */
object FormHost {

    /** 直径类参数下限：厘米；低于此值视为点底，几何上退化为无法成形。 */
    const val DIM_MIN = 1e-6

    /** 直径类参数上限：厘米；超过即视为工艺不可实现的极巨器形。 */
    const val DIM_MAX = 1e4

    /** 器高下限：厘米；高为零时器壁退化为平面，侧面积不成立。 */
    const val HEIGHT_MIN = 1e-6

    /** 器高上限：厘米。 */
    const val HEIGHT_MAX = 1e4

    /** 篾距下限：厘米；篾距过小会让圈数爆炸，也逼近除零。 */
    const val SPACING_MIN = 0.01

    /** 篾距上限：厘米；篾距过大则横篾圈数不足，器壁编不牢。 */
    const val SPACING_MAX = 10.0

    /**
     * 第一道闸：有限值检查。
     * 为什么先查有限值：NaN/∞ 参与比较会全部落空，先挡掉才能让越界判断可信。
     */
    private fun checkFinite(input: FormInput): FormErrorCode {
        if (!input.topDiameter.isFinite()) return FormErrorCode.NON_FINITE_TOP
        if (!input.bottomDiameter.isFinite()) return FormErrorCode.NON_FINITE_BOTTOM
        if (!input.height.isFinite()) return FormErrorCode.NON_FINITE_HEIGHT
        if (!input.stripSpacing.isFinite()) return FormErrorCode.NON_FINITE_SPACING
        return FormErrorCode.OK
    }

    /**
     * 第二道闸：区间检查。
     * 顺序按输入字段排列，每个区间独立判定，命中即返回，便于上层定位是哪一档料不对。
     */
    private fun checkRange(input: FormInput): FormErrorCode {
        if (input.topDiameter < DIM_MIN || input.topDiameter > DIM_MAX) {
            return FormErrorCode.TOP_OUT_OF_RANGE
        }
        if (input.bottomDiameter < DIM_MIN || input.bottomDiameter > DIM_MAX) {
            return FormErrorCode.BOTTOM_OUT_OF_RANGE
        }
        if (input.height < HEIGHT_MIN || input.height > HEIGHT_MAX) {
            return FormErrorCode.HEIGHT_OUT_OF_RANGE
        }
        if (input.stripSpacing < SPACING_MIN || input.stripSpacing > SPACING_MAX) {
            return FormErrorCode.SPACING_OUT_OF_RANGE
        }
        return FormErrorCode.OK
    }

    /** 校验总入口：先有限值后区间；返回 OK 表示可以进入几何计算。 */
    fun validate(input: FormInput): FormErrorCode {
        val finite = checkFinite(input)
        if (finite != FormErrorCode.OK) return finite
        return checkRange(input)
    }

    /** 兜底结果工厂：非法时全部工艺量落零，错误码原样带出，绝不留 null 字段。 */
    private fun zeroResult(error: FormErrorCode): FormResult = FormResult(
        valid = false,
        errorCode = error.code,
        topRadius = 0.0,
        bottomRadius = 0.0,
        slantLength = 0.0,
        lateralArea = 0.0,
        stripTotalLength = 0.0,
        rimCurvature = 0.0,
        wrapCount = 0.0
    )

    /**
     * 主计算入口。
     * 流程：校验 → 折半径 → 算母线 → 算壁面 → 算用料 → 算收口。
     * 任一档校验不过，直接回兜底结果，不进入后续除法与开方。
     */
    fun compute(input: FormInput): FormResult {
        val error = validate(input)
        if (error != FormErrorCode.OK) return zeroResult(error)

        val topRadius = input.topDiameter / 2.0
        val bottomRadius = input.bottomDiameter / 2.0

        // 母线长：圆台腰长，由高差与半径差用 hypot 合成，避免平方后溢出。
        val slant = hypot(input.height, topRadius - bottomRadius)

        // 侧面积：圆台侧面积公式 π(R+r)l；R+r 为上下半径和，l 为母线。
        val area = PI * (topRadius + bottomRadius) * slant

        // 缠绕圈数：器高除以篾距；篾距已被区间闸护住为正，此处仍显式判一次以防后续改参。
        val wrap = if (input.stripSpacing > 0.0) {
            input.height / input.stripSpacing
        } else {
            0.0
        }

        // 横篾总长：圈数乘以平均周长。周长随高度线性变化，取上下口周长均值估算；
        // 纵走篾（经篾）的长度另由母线口径注记，不重复计入横篾总长。
        val averageCircumference = PI * (topRadius + bottomRadius)
        val stripLength = averageCircumference * wrap

        // 收口曲率：半径差除以器高。上宽下窄为正（收底），上窄下宽为负（撇口），
        // 上下同径记零（直筒无收口）。分母高已被区间闸护住为正。
        val curvature = if (input.height > 0.0) {
            (topRadius - bottomRadius) / input.height
        } else {
            0.0
        }

        // 容积：圆台体积公式 πh/3·(R²+Rr+r²)；用于估算盛装量，不参与用料排序。
        val volume = PI * input.height / 3.0 * (
            topRadius * topRadius + topRadius * bottomRadius + bottomRadius * bottomRadius
        )

        // 收分比：口径与底径之比；底径为正已被区间闸护住，此处再判一次防改参。
        val taperRatio = if (bottomRadius > 0.0) {
            input.topDiameter / input.bottomDiameter
        } else {
            0.0
        }

        // 圈足稳定性：底径不足口径六成时提示倾侧风险；比值越接近 1 越稳。
        val stabilityNote = when {
            taperRatio <= 0.0 -> "底径不可信，稳定性未评"
            taperRatio > 1.6 -> "底径偏窄，圈足稳定性偏弱"
            else -> "圈足宽度在常用稳定区间"
        }

        return FormResult(
            valid = true,
            errorCode = FormErrorCode.OK.code,
            topRadius = topRadius,
            bottomRadius = bottomRadius,
            slantLength = slant,
            lateralArea = area,
            stripTotalLength = stripLength,
            rimCurvature = curvature,
            wrapCount = wrap,
            volume = volume,
            taperRatio = taperRatio,
            stabilityNote = stabilityNote
        )
    }

    /** 厘米折算英寸：工艺单对海外注记时使用；1 英寸 = 2.54 厘米。 */
    fun cmToInch(cm: Double): Double = if (cm > 0.0) cm / 2.54 else 0.0

    /**
     * 用料密度：侧面积除以篾条总长，反映单位用料覆盖的壁面大小。
     * 分母为零（非法条目）时记零，避免除零。
     */
    fun materialDensity(result: FormResult): Double {
        if (!result.valid || result.stripTotalLength <= 0.0) return 0.0
        return result.lateralArea / result.stripTotalLength
    }

    /**
     * 工艺注记文案：把错误码与几何特征翻成一句可读说明。
     * 适用条件：批量出报告时逐条附带；不参与排序与计算，允许为空串兜底。
     */
    fun describe(result: FormResult): String {
        if (!result.valid) {
            return "器形不成立：${FormErrorCode.fromCode(result.errorCode).reason}"
        }
        val taper = when {
            result.rimCurvature > 1e-9 -> "收底（上宽下窄）"
            result.rimCurvature < -1e-9 -> "撇口（上窄下宽）"
            else -> "直筒"
        }
        return "侧面积 %.2f 平方厘米，横篾总长 %.2f 厘米，形制%s".format(
            result.lateralArea,
            result.stripTotalLength,
            taper
        )
    }

    /** 对比两件器形的用料差：返回甲相对乙多出的篾条长度；乙非法时退化为甲的绝对值。 */
    fun stripLengthDelta(a: FormResult, b: FormResult): Double {
        if (!a.valid) return 0.0
        if (!b.valid) return abs(a.stripTotalLength)
        return a.stripTotalLength - b.stripTotalLength
    }
}
