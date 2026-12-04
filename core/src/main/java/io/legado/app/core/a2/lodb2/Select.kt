package io.legado.app.core.a2.lodb2

/**
 * 细节层级选择结果。
 *
 * @param level 选定层级；越界已钳到 [0, maxLevel]
 * @param thresholdPx 生效的屏幕误差阈值（像素）；非法输入兜底默认 1px
 * @param clamped 期望层级越出 [0, maxLevel]，已钳制
 * @param invalid 阈值 ≤0 或最大层级非法，结果按兜底口径给出、不可信
 */
data class LevelChoice(
    val level: Int,
    val thresholdPx: Double,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 细节层级选择器。
 *
 * 为什么阈值 ≤0 要兜底 1px：误差阈值是「屏幕上允许多大偏差仍用粗层」的门限，
 * 0 或负值没有几何意义；若直接按 0 选层，任何细节都会被逼到最细层，层级优化
 * 等于失效。兜底取 1px 并把 invalid 外露，交上层决定是否回退到默认档位。
 */
object LevelSelector {

    /** 非法阈值兜底的默认屏幕误差（像素）。 */
    const val DEFAULT_THRESHOLD: Double = 1.0

    /**
     * 由期望层级 [desired]、层级上限 [maxLevel]、误差阈值 [thresholdPx] 定层。
     *
     * 期望层级越界钳到 [0, maxLevel] 标 clamped；阈值 ≤0 或 maxLevel <0 判 invalid，
     * 阈值取默认 1px、层级落 0。
     */
    fun select(desired: Int, maxLevel: Int, thresholdPx: Double): LevelChoice {
        val thresholdInvalid = thresholdPx <= 0.0 || thresholdPx.isNaN()
        val levelInvalid = maxLevel < 0
        val invalid = thresholdInvalid || levelInvalid

        val threshold = if (thresholdInvalid) DEFAULT_THRESHOLD else thresholdPx
        val upper = if (levelInvalid) 0 else maxLevel
        val clamped = desired < 0 || desired > upper
        val level = desired.coerceIn(0, upper)

        return LevelChoice(level, threshold, clamped, invalid)
    }
}
