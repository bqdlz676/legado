package io.legado.app.core.text.layout.baseline

import kotlin.math.abs

/**
 * 上下标偏移：相对基线的抬升 / 下沉量与缩后字号。
 *
 * 口径：偏移量 = 基准字号 × 比例；上标向上、下标向下，符号相反。缩后字号 = 基准字号 × 比例。
 * 比例须在 (0,1)：越界钳到 [0,1] 并标 clamped。偏移绝对值不足最小可见值（默认 1px）时钳到下限、
 * 保留上下标方向并标 tiny——偏移小到肉眼分不出上下标就失去语义，必须抬到可读下限。
 *
 * 边界：基准字号 ≤0 视为输入缺损，返零偏移零字号，不补造。
 */
object ScriptShift {

    /** 偏移最小可见值（px）：低于此值上下标肉眼不可分。 */
    const val DEFAULT_MIN_VISIBLE_PX: Float = 1f

    /** 上下标方向：上标抬离基线向上，下标压向基线以下。 */
    enum class Script { SUPER, SUB }

    /**
     * @param baseSizePx 基准正文字号（px）。
     * @param script 上标 / 下标方向。
     * @param ratio 上下标相对基准字号的偏移与缩号比例。
     * @param minVisiblePx 偏移最小可见值（px）。
     */
    fun shift(
        baseSizePx: Float,
        script: Script,
        ratio: Float,
        minVisiblePx: Float = DEFAULT_MIN_VISIBLE_PX,
    ): ScriptShiftResult {
        if (baseSizePx <= 0f) {
            return ScriptShiftResult(0f, 0f, ratio = 0f, script = script, clamped = false, tiny = false)
        }
        val clamped = ratio <= 0f || ratio >= 1f
        val keptRatio = ratio.coerceIn(0f, 1f)
        val magnitude = baseSizePx * keptRatio
        val signed = if (script == Script.SUPER) magnitude else -magnitude

        val minVisible = minVisiblePx.coerceAtLeast(0f)
        val tiny = magnitude > 0f && abs(signed) < minVisible
        val offset = when {
            tiny && signed > 0f -> minVisible
            tiny && signed < 0f -> -minVisible
            else -> signed
        }
        return ScriptShiftResult(
            offsetPx = offset,
            scriptSizePx = baseSizePx * keptRatio,
            ratio = keptRatio,
            script = script,
            clamped = clamped,
            tiny = tiny,
        )
    }
}

/**
 * @property offsetPx 相对基线偏移（px，正=向上；上标正、下标负）。
 * @property scriptSizePx 缩后字号（px）。
 * @property ratio 钳制后比例。
 * @property script 方向，随结果带回便于统计分流。
 * @property clamped 原始比例越出 (0,1)，已钳到 [0,1]。
 * @property tiny 偏移不足最小可见值，已钳到下限并保留方向。
 */
data class ScriptShiftResult(
    val offsetPx: Float,
    val scriptSizePx: Float,
    val ratio: Float,
    val script: ScriptShift.Script,
    val clamped: Boolean,
    val tiny: Boolean,
)
