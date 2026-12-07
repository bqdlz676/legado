package io.legado.app.core.host.weighbeamstep

/**
 * 权衡精度阶模型（step 包）。
 * 按最小分度（克）把权衡器具切为粗、略、准、精、密五阶；只做落阶判定与边界注记。
 */

/** 粗阶：分度最粗，日用衡器大秤一类。 */
const val STEP_LEVEL_COARSE = 0

/** 略阶：分度次粗。 */
const val STEP_LEVEL_ROUGH = 1

/** 准阶：分度中等。 */
const val STEP_LEVEL_FAIR = 2

/** 精阶：分度较细。 */
const val STEP_LEVEL_FINE = 3

/** 密阶：分度最细，精密天平一类。 */
const val STEP_LEVEL_PRECISE = 4

/** 分度非法：非正、NaN 或无穷，不能落阶。 */
const val STEP_CODE_INVALID = 9

/** 阶边界：粗阶下界（克），恰为 100 归粗。 */
const val STEP_BOUND_COARSE = 100.0

/** 阶边界：略阶下界（克），恰为 10 归略。 */
const val STEP_BOUND_ROUGH = 10.0

/** 阶边界：准阶下界（克），恰为 1 归准。 */
const val STEP_BOUND_FAIR = 1.0

/** 阶边界：精阶下界（克），恰为 0.1 归精。 */
const val STEP_BOUND_FINE = 0.1

/**
 * 落阶结果。
 *
 * @param resolutionG 原始最小分度（克）。
 * @param level 阶号，见 STEP_LEVEL_* 常量。
 * @param levelName 阶名（粗/略/准/精/密）。
 * @param lowerBoundG 本阶闭下界（克）；密阶下界记 0。
 * @param upperBoundG 本阶开上界（克）；粗阶上界记无穷大的占位。
 * @param code 结果码，成功为 0，非法为 STEP_CODE_INVALID。
 * @param note 边界归属或非法原因注记。
 */
data class WeighBeamStepModel(
    val resolutionG: Double,
    val level: Int,
    val levelName: String,
    val lowerBoundG: Double,
    val upperBoundG: Double,
    val code: Int,
    val note: String,
) {

    val isValid: Boolean
        get() = code == 0

    companion object {

        /** 非法兜底对象：阶号记 -1，区间记零，保证不返 null。 */
        val INVALID = WeighBeamStepModel(
            resolutionG = 0.0,
            level = -1,
            levelName = "非法",
            lowerBoundG = 0.0,
            upperBoundG = 0.0,
            code = STEP_CODE_INVALID,
            note = "分度非法兜底",
        )

        /** 阶号到阶名的固定对照；新增阶必须同步这里。 */
        fun levelNameOf(level: Int): String = when (level) {
            STEP_LEVEL_COARSE -> "粗"
            STEP_LEVEL_ROUGH -> "略"
            STEP_LEVEL_FAIR -> "准"
            STEP_LEVEL_FINE -> "精"
            STEP_LEVEL_PRECISE -> "密"
            else -> "非法"
        }
    }
}

/** 五阶从粗到密的固定次序；升阶向粗、降阶向密都沿这条链走。 */
val STEP_ORDER_COARSE_TO_PRECISE: List<Int> = listOf(
    STEP_LEVEL_COARSE,
    STEP_LEVEL_ROUGH,
    STEP_LEVEL_FAIR,
    STEP_LEVEL_FINE,
    STEP_LEVEL_PRECISE,
)

/**
 * 阶边界人话描述。
 * 闭下界开上界的口径在这里落文字，验收对照边界值时直接引用，避免注释与代码两处漂移。
 */
fun describeBounds(level: Int): String = when (level) {
    STEP_LEVEL_COARSE -> "[100, ∞) 克"
    STEP_LEVEL_ROUGH -> "[10, 100) 克"
    STEP_LEVEL_FAIR -> "[1, 10) 克"
    STEP_LEVEL_FINE -> "[0.1, 1) 克"
    STEP_LEVEL_PRECISE -> "(0, 0.1) 克"
    else -> "非法区间"
}
