package io.legado.app.core.host.stickpairstep

import kotlin.math.abs

/**
 * 配双分阶注记模型。
 *
 * 口径：按头尾径差 Δ = 头径 - 尾径，把筷身落入五道工序阶：
 * 断料 / 削头 / 磨圆 / 上漆 / 配双。
 * 适用条件：只做筷作工艺注记，不接其它工艺包；不抛异常，坏入参落错误码。
 */

/** 分阶结果码。 */
enum class StepCode {
    /** 差值有效，落阶成功。 */
    OK,

    /** 头径或尾径为负。 */
    ERR_NEGATIVE,

    /** 尾径大于头径，差值方向不成立。 */
    ERR_ORDER,

    /** 参数含 NaN。 */
    ERR_NAN
}

/** 入参：头尾直径（mm）。 */
data class StickPairStepInput(
    val headMm: Double,
    val tailMm: Double
)

/** 落阶结果。stageIndex 从 1 起；错误件为 0。 */
data class StickPairStepResult(
    val code: StepCode,
    val stageIndex: Int,
    val stageName: String,
    val stageNote: String,
    val deltaMm: Double,
    /** 当前阶区间下界（含）；阶 1 下界记 0。 */
    val bandLower: Double,
    /** 当前阶区间上界（含）；阶 5 上界记无穷大口径的大值。 */
    val bandUpper: Double,
    /** 是否恰落在分界值上（用于注记边界归属）。 */
    val boundaryHit: Boolean,
    val message: String
)

/** 工序阶常量。分界值即相邻两阶的收口线。 */
object StickPairStepSpec {
    /** 断料阶上界（mm）：Δ ≤ 此值归断料。 */
    const val BOUND_1 = 0.20

    /** 削头阶上界（mm）。 */
    const val BOUND_2 = 0.60

    /** 磨圆阶上界（mm）。 */
    const val BOUND_3 = 1.20

    /** 上漆阶上界（mm）：Δ > 此值归配双。 */
    const val BOUND_4 = 2.00

    /** 配双阶上界展示值：工艺上无硬上限，注记里用一个大值占位。 */
    const val OPEN_END = 999.0

    /** 分界值比较 FP 容差（mm）：头尾径相减有 ~1e-16 量级误差，吸收后临界仍归低阶。 */
    const val BOUND_EPS: Double = 1e-9

    /** 五阶定名，下标 1..5 对齐 stageIndex。 */
    val STAGE_NAMES = listOf("", "断料", "削头", "磨圆", "上漆", "配双")

    /** 五阶工艺注记，说明本阶主要处理什么。 */
    val STAGE_NOTES = listOf(
        "",
        "截取定长竹段，核对长短是否齐一",
        "削去粗端多余竹肉，校正头径",
        "周身磨圆修光，消除削痕棱角",
        "表面髹漆护色，等待干透定型",
        "按纹路与形色两两相配成筷对"
    )

    /** 阶数上下限，便于越界阶号统一拦截。 */
    const val STAGE_MIN = 1
    const val STAGE_MAX = 5
}

object StickPairStepModel {

    /** 校验：先拦 NaN，再拦负值与次序。 */
    fun validate(input: StickPairStepInput): StepCode {
        if (input.headMm.isNaN() || input.tailMm.isNaN()) {
            return StepCode.ERR_NAN
        }
        if (input.headMm < 0.0 || input.tailMm < 0.0) {
            return StepCode.ERR_NEGATIVE
        }
        if (input.tailMm > input.headMm) {
            return StepCode.ERR_ORDER
        }
        return StepCode.OK
    }

    /**
     * 计算头尾径差。
     * 校验通过后调用；差值非负，负值兜底为 0。
     */
    fun delta(input: StickPairStepInput): Double {
        return (input.headMm - input.tailMm).coerceAtLeast(0.0)
    }

    /** 判断一个差值是否恰好等于某条分界值；浮点比较用相等判定，口径内分界为定值。 */
    fun isBoundary(deltaMm: Double): Boolean {
        return abs(deltaMm - StickPairStepSpec.BOUND_1) <= StickPairStepSpec.BOUND_EPS ||
            abs(deltaMm - StickPairStepSpec.BOUND_2) <= StickPairStepSpec.BOUND_EPS ||
            abs(deltaMm - StickPairStepSpec.BOUND_3) <= StickPairStepSpec.BOUND_EPS ||
            abs(deltaMm - StickPairStepSpec.BOUND_4) <= StickPairStepSpec.BOUND_EPS
    }

    /** 取某阶的区间上下界；阶号越界返回零区间，不抛异常。 */
    fun boundsOf(stageIndex: Int): Pair<Double, Double> {
        return when (stageIndex) {
            1 -> 0.0 to StickPairStepSpec.BOUND_1
            2 -> StickPairStepSpec.BOUND_1 to StickPairStepSpec.BOUND_2
            3 -> StickPairStepSpec.BOUND_2 to StickPairStepSpec.BOUND_3
            4 -> StickPairStepSpec.BOUND_3 to StickPairStepSpec.BOUND_4
            5 -> StickPairStepSpec.BOUND_4 to StickPairStepSpec.OPEN_END
            else -> 0.0 to 0.0
        }
    }

    /** 取某阶工艺注记；阶号越界返回空串。 */
    fun noteOf(stageIndex: Int): String {
        if (stageIndex in StickPairStepSpec.STAGE_MIN..StickPairStepSpec.STAGE_MAX) {
            return StickPairStepSpec.STAGE_NOTES[stageIndex]
        }
        return ""
    }

    /** 阶号合法性：合法阶号为 1..5。 */
    fun isValidStage(stageIndex: Int): Boolean {
        return stageIndex in StickPairStepSpec.STAGE_MIN..StickPairStepSpec.STAGE_MAX
    }

    /**
     * 落阶判定。
     *
     * 边界归属写死为「归低阶」：恰等于分界值时留在当前低阶。
     * 理由：分界值是低阶工序的合格收口线，临界件先按低阶验收，
     * 避免被推入高阶返工；高阶一律从分界值之上一丝起算。
     * 例如 Δ = 0.20 归断料，Δ = 0.2001 才进削头。
     */
    fun classify(deltaMm: Double): StickPairStepResult {
        val (index, lower, upper) = when {
            deltaMm <= StickPairStepSpec.BOUND_1 + StickPairStepSpec.BOUND_EPS ->
                Triple(1, 0.0, StickPairStepSpec.BOUND_1)
            deltaMm <= StickPairStepSpec.BOUND_2 + StickPairStepSpec.BOUND_EPS ->
                Triple(2, StickPairStepSpec.BOUND_1, StickPairStepSpec.BOUND_2)
            deltaMm <= StickPairStepSpec.BOUND_3 + StickPairStepSpec.BOUND_EPS ->
                Triple(3, StickPairStepSpec.BOUND_2, StickPairStepSpec.BOUND_3)
            deltaMm <= StickPairStepSpec.BOUND_4 + StickPairStepSpec.BOUND_EPS ->
                Triple(4, StickPairStepSpec.BOUND_3, StickPairStepSpec.BOUND_4)
            else ->
                Triple(5, StickPairStepSpec.BOUND_4, StickPairStepSpec.OPEN_END)
        }

        return StickPairStepResult(
            code = StepCode.OK,
            stageIndex = index,
            stageName = StickPairStepSpec.STAGE_NAMES[index],
            stageNote = noteOf(index),
            deltaMm = deltaMm,
            bandLower = lower,
            bandUpper = upper,
            boundaryHit = isBoundary(deltaMm),
            message = "落${StickPairStepSpec.STAGE_NAMES[index]}阶"
        )
    }

    /** 某阶区间跨度 = 上界 - 下界；阶号越界返回 0。 */
    fun spanOf(stageIndex: Int): Double {
        val (lo, hi) = boundsOf(stageIndex)
        return (hi - lo).coerceAtLeast(0.0)
    }

    /** 某阶区间中值，供看板标注阶内典型差值；越界返回 0。 */
    fun centerOf(stageIndex: Int): Double {
        val (lo, hi) = boundsOf(stageIndex)
        return if (hi >= lo) (lo + hi) / 2.0 else 0.0
    }

    /** 复核落阶结果是否确实落在自报区间内；自检用，越界阶号返回 false。 */
    fun inBand(result: StickPairStepResult): Boolean {
        if (!isValidStage(result.stageIndex)) {
            return false
        }
        return result.deltaMm >= result.bandLower && result.deltaMm <= result.bandUpper
    }

    /** 阶号的上一阶名称；阶 1 无上阶，返回空串。 */
    fun lowerStageName(stageIndex: Int): String {
        if (stageIndex <= StickPairStepSpec.STAGE_MIN) {
            return ""
        }
        return StickPairStepSpec.STAGE_NAMES[stageIndex - 1]
    }

    /** 阶号的下一阶名称；阶 5 无下阶，返回空串。 */
    fun upperStageName(stageIndex: Int): String {
        if (stageIndex >= StickPairStepSpec.STAGE_MAX) {
            return ""
        }
        return StickPairStepSpec.STAGE_NAMES[stageIndex + 1]
    }

    /** 结果一句话描述：阶名 + 差值 + 是否临界；错误件直接回原文案。 */
    fun describe(result: StickPairStepResult): String {
        if (result.code != StepCode.OK) {
            return result.message
        }
        val hit = if (result.boundaryHit) "（临界归低阶）" else ""
        return result.stageName + "阶 Δ=" + result.deltaMm + "mm" + hit
    }

    /** 错误码文案。 */
    fun messageFor(code: StepCode): String {
        return when (code) {
            StepCode.OK -> "分阶有效"
            StepCode.ERR_NEGATIVE -> "直径为负"
            StepCode.ERR_ORDER -> "尾径大于头径"
            StepCode.ERR_NAN -> "参数含非数值"
        }
    }
}
