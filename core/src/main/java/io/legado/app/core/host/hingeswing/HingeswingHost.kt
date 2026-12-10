package io.legado.app.core.host.hingeswing

/**
 * 翻页轴位移诊断宿主。
 * 为什么要有这一层：首尾位移、撕页判定与建议角集中在此，壳层只渲染文案；
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 */
class HingeswingHost {

    /**
     * 诊断主入口：由轴长与翻页角折出首尾位移，按是否超过轴长四分之一判撕页风险并给建议角。
     * 位移推算与撕页判定集中在本层，壳层只按文案键渲染，避免阈值与建议散落到界面代码。
     */
    fun diagnose(input: HingeswingInput): HingeswingResult {
        if (input.swingAngle < 0 || input.spineLength < 0) {
            return HingeswingResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.swingAngle > ANGLE_FULL) {
            return HingeswingResult.Failed(
                code = CODE_ANGLE_ILLEGAL,
                reasonKey = KEY_ANGLE_ILLEGAL,
                suggestionKey = SUG_ANGLE_ILLEGAL,
                nowMs = input.nowMs
            )
        }
        if (input.spineLength == 0) {
            return HingeswingResult.Empty(
                reasonKey = KEY_SPINE_ZERO,
                suggestionKey = SUG_SPINE_ZERO,
                nowMs = input.nowMs
            )
        }
        // 轴长已在上文判过零，此处两处除法均安全。
        val quarter = input.spineLength / TEAR_DIVISOR
        val displacement = (input.spineLength.toLong() * input.swingAngle / ANGLE_FULL).toInt()
        val tearing = displacement > quarter
        val suggestedAngle = if (tearing) (quarter.toLong() * ANGLE_FULL / input.spineLength).toInt() else input.swingAngle
        if (tearing) {
            return HingeswingResult.Degraded(
                reasonKey = KEY_TEAR_RISK,
                suggestionKey = SUG_REDUCE_ANGLE,
                displacement = displacement,
                quarter = quarter,
                suggestedAngle = suggestedAngle,
                nowMs = input.nowMs
            )
        }
        return HingeswingResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            displacement = displacement,
            quarter = quarter,
            suggestedAngle = suggestedAngle,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: HingeswingResult): String = when (result) {
        is HingeswingResult.Ready -> result.titleKey
        is HingeswingResult.Degraded -> result.reasonKey
        is HingeswingResult.Empty -> result.reasonKey
        is HingeswingResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: HingeswingResult): String = when (result) {
        is HingeswingResult.Ready -> result.suggestionKey
        is HingeswingResult.Degraded -> result.suggestionKey
        is HingeswingResult.Empty -> result.suggestionKey
        is HingeswingResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: HingeswingResult): Long = when (result) {
        is HingeswingResult.Ready -> result.nowMs
        is HingeswingResult.Degraded -> result.nowMs
        is HingeswingResult.Empty -> result.nowMs
        is HingeswingResult.Failed -> result.nowMs
    }

    /** 是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: HingeswingResult): Boolean = when (result) {
        is HingeswingResult.Ready -> false
        is HingeswingResult.Degraded -> true
        is HingeswingResult.Empty -> true
        is HingeswingResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1
        const val CODE_ANGLE_ILLEGAL = 2

        private const val ANGLE_FULL = 180
        private const val TEAR_DIVISOR = 4

        const val KEY_NEGATIVE = "hinge.swing.negative"
        const val KEY_ANGLE_ILLEGAL = "hinge.swing.angle_illegal"
        const val KEY_SPINE_ZERO = "hinge.swing.spine_zero"
        const val KEY_TEAR_RISK = "hinge.swing.tear_risk"
        const val KEY_OK_TITLE = "hinge.swing.ok_title"
        const val KEY_OK_BODY = "hinge.swing.ok_body"

        const val SUG_NEGATIVE = "hinge.swing.sug_check_input"
        const val SUG_ANGLE_ILLEGAL = "hinge.swing.sug_pick_angle"
        const val SUG_SPINE_ZERO = "hinge.swing.sug_set_spine"
        const val SUG_REDUCE_ANGLE = "hinge.swing.sug_reduce_angle"
        const val SUG_NONE = "hinge.swing.sug_none"
    }
}
