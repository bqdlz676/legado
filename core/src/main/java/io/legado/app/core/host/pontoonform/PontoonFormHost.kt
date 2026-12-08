package io.legado.app.core.host.pontoonform

import kotlin.math.min
import kotlin.math.sqrt

/** 矢跨比工程下限：坦拱再平也不宜低于 1/50，低于此值拱轴系数线性近似失真。 */
private const val RATIO_FLOOR = 0.02

/** 拱轴系数上沿：陡拱常用 m 不超过 2.2，封顶防止极端比值把指数放大。 */
private const val AXIS_FACTOR_CAP = 2.2

/**
 * 形制计算宿主：纯函数、无平台依赖、不抛异常。
 *
 * 适用条件：输入为米制双精度浮点数；本模块只做相对比较用的近似估算，
 * 不替代正式桥梁设计的查表与验算。任何越界输入都落成带错误码的确定对象。
 */
object PontoonFormHost {

    /**
     * 由跨径、拱矢、桥宽推导矢跨比、拱轴系数与承载能力指数。
     *
     * 计算口径：
     * 1. 矢跨比 = f / L；分子分母任一非有限先拦，错误码归属才不会错乱。
     * 2. 拱轴系数取经验近似 m = 1.0 + 2.2 * (f / L)：在常用区间 0.02–0.5 内
     *    与矢跨比近似单调，线性式便于无查表资源时复算；超出部分用 [AXIS_FACTOR_CAP] 封顶。
     * 3. 承载能力指数 = 桥宽 * sqrt(跨径) * 拱轴系数：宽幅线性贡献，跨径开方折减
     *    （长跨单位用料效率下降），拱轴系数反映拱肋受力优势；量纲为相对指数。
     */
    fun compute(input: PontoonFormInput): PontoonFormResult {
        val span = input.spanM
        val rise = input.riseM
        val width = input.widthM

        // 有限性必须先于大小比较检查：NaN 参与 <= 0 判定会落空，导致错误码归属错乱。
        if (!isFinite(span)) {
            return fail(PontoonFormInput.ERR_SPAN_NONFINITE, "跨径非有限", input)
        }
        if (span <= 0.0) {
            return fail(PontoonFormInput.ERR_SPAN_NONPOSITIVE, "跨径必须为正", input)
        }
        if (!isFinite(rise)) {
            return fail(PontoonFormInput.ERR_RISE_NONFINITE, "拱矢非有限", input)
        }
        if (rise < 0.0) {
            return fail(PontoonFormInput.ERR_RISE_NEGATIVE, "拱矢不能为负", input)
        }
        if (!isFinite(width)) {
            return fail(PontoonFormInput.ERR_WIDTH_NONFINITE, "桥宽非有限", input)
        }
        if (width <= 0.0) {
            return fail(PontoonFormInput.ERR_WIDTH_NONPOSITIVE, "桥宽必须为正", input)
        }
        if (rise > span) {
            return fail(PontoonFormInput.ERR_RISE_EXCEEDS_SPAN, "拱矢不能大于跨径", input)
        }

        val ratio = rise / span
        if (ratio < RATIO_FLOOR) {
            return fail(PontoonFormInput.ERR_FLAT_TOO_LOW, "矢跨比低于坦拱下限", input, ratio)
        }

        // 拱轴系数随矢跨比单调增大，封顶到陡拱常用上沿。
        val axisFactor = min(AXIS_FACTOR_CAP, 1.0 + 2.2 * ratio)

        // 承载指数：跨径按开方折减，反映长跨效率递减；拱轴系数乘在最后，保持可解释性。
        val capacity = width * sqrt(span) * axisFactor
        val band = bandOf(ratio)

        return PontoonFormResult(
            code = PontoonFormInput.OK,
            message = "计算成功",
            riseSpanRatio = ratio,
            axisFactor = axisFactor,
            capacityIndex = capacity,
            band = band,
            spanM = span,
            riseM = rise,
            widthM = width
        )
    }

    /** 便捷重载：直接传三个标量，便于脚本与测试构造输入。 */
    fun compute(spanM: Double, riseM: Double, widthM: Double): PontoonFormResult =
        compute(PontoonFormInput(spanM, riseM, widthM))

    /**
     * 拱型分档：按矢跨比切坦拱 / 浅拱 / 陡拱。
     * 为什么按 0.1 与 0.2 分界：这两段对应拱肋受力形态的常见变化点，
     * 分档只做展示与统计归组，不参与承载力计算。
     */
    fun bandOf(ratio: Double): String = when {
        ratio <= PontoonFormInput.RATIO_FLAT -> "坦拱"
        ratio <= PontoonFormInput.RATIO_MID -> "浅拱"
        else -> "陡拱"
    }

    /**
     * 拱肋厚度估算：0.08 * sqrt(跨径) * 拱轴系数。
     * 为什么用开方：肋厚随跨径增长但非线性，开方折减与承载指数口径一致；
     * 结果为相对估算值，仅用于同批比较，不替代结构验算。
     */
    fun thicknessEstimate(result: PontoonFormResult): Double {
        if (!result.isOk()) return 0.0
        return 0.08 * sqrt(result.spanM) * result.axisFactor
    }

    /**
     * 输入级警示：不改变错误码，只列出需要人工复核的边界倾向。
     * 适用条件：成功记录上附带提示；窄桥、长跨各成一条，便于界面分级展示。
     */
    fun sanityWarnings(result: PontoonFormResult): List<String> {
        val warnings = mutableListOf<String>()
        if (!result.isOk()) return warnings
        if (result.widthM < PontoonFormInput.NARROW_DECK_WIDTH) {
            warnings.add("桥宽偏窄，需复核人行与会车条件")
        }
        if (result.spanM >= PontoonFormInput.LONG_SPAN) {
            warnings.add("跨径达到长跨区间，需复核施工与挠度控制")
        }
        if (result.riseSpanRatio <= PontoonFormInput.RATIO_FLAT) {
            warnings.add("矢跨比偏低，水平推力偏大")
        }
        return warnings
    }

    /** 单位跨径承载指数：承载指数除以跨径，用于比较同跨径量级下的用料效率。 */
    fun loadPerSpan(result: PontoonFormResult): Double {
        if (!result.isOk() || result.spanM <= 0.0) return 0.0
        return result.capacityIndex / result.spanM
    }

    /** 是否窄桥：桥宽低于警示值；失败记录一律判否，避免错误值参与筛选。 */
    fun isNarrow(result: PontoonFormResult): Boolean =
        result.isOk() && result.widthM < PontoonFormInput.NARROW_DECK_WIDTH

    /** 是否长跨：跨径达到警示值；失败记录一律判否。 */
    fun isLongSpan(result: PontoonFormResult): Boolean =
        result.isOk() && result.spanM >= PontoonFormInput.LONG_SPAN

    /** 人话摘要：把关键派生量拼成一行，供列表副标题与空态提示直接使用。 */
    fun describe(result: PontoonFormResult): String {
        if (!result.isOk()) return "未通过形制校验：${result.message}"
        return "${result.band}｜矢跨比 ${"%.3f".format(result.riseSpanRatio)}｜" +
            "拱轴系数 ${"%.2f".format(result.axisFactor)}｜承载指数 ${"%.2f".format(result.capacityIndex)}"
    }

    /** 失败回包：派生量清零，原始入参原样保留，便于上层回溯是哪一条记录出了问题。 */
    private fun fail(
        code: Int,
        message: String,
        input: PontoonFormInput,
        ratio: Double = 0.0
    ): PontoonFormResult = PontoonFormResult(
        code = code,
        message = message,
        riseSpanRatio = ratio,
        axisFactor = 0.0,
        capacityIndex = 0.0,
        band = "非法",
        spanM = input.spanM,
        riseM = input.riseM,
        widthM = input.widthM
    )

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
