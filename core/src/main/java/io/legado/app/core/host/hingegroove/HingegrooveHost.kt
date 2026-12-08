package io.legado.app.core.host.hingegroove

/**
 * 压槽折角诊断宿主。
 * 为什么要有这一层：活动角度、加深判定与建议槽深集中在此，壳层只渲染文案；
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 */
class HingegrooveHost {

    /**
     * 诊断主入口：由封厚与槽深折出活动角度，按角度是否充裕判定四态并给建议槽深。
     * 角度推算与加深判定集中在本层，壳层只按文案键渲染，避免阈值与建议散落到界面代码。
     */
    fun diagnose(input: HingegrooveInput): HingegrooveResult {
        if (input.grooveDepth < 0 || input.coverThickness < 0) {
            return HingegrooveResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.coverThickness == 0) {
            return HingegrooveResult.Failed(
                code = CODE_COVER_ILLEGAL,
                reasonKey = KEY_COVER_ILLEGAL,
                suggestionKey = SUG_COVER_ILLEGAL,
                nowMs = input.nowMs
            )
        }
        if (input.grooveDepth == 0) {
            return HingegrooveResult.Empty(
                reasonKey = KEY_GROOVE_ZERO,
                suggestionKey = SUG_GROOVE_ZERO,
                nowMs = input.nowMs
            )
        }
        // 槽深已在上文判过零，此处除法安全；raw 越大折角越紧。
        val raw = input.coverThickness * ANGLE_FACTOR / input.grooveDepth
        val angle = if (raw >= ANGLE_FULL) 0 else ANGLE_FULL - raw
        val needDeepen = angle < ANGLE_MIN
        val suggestedDepth = if (needDeepen) input.coverThickness else input.grooveDepth
        if (needDeepen) {
            return HingegrooveResult.Degraded(
                reasonKey = KEY_TOO_SHALLOW,
                suggestionKey = SUG_DEEPEN,
                angle = angle,
                suggestedDepth = suggestedDepth,
                nowMs = input.nowMs
            )
        }
        return HingegrooveResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            angle = angle,
            needDeepen = false,
            suggestedDepth = suggestedDepth,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: HingegrooveResult): String = when (result) {
        is HingegrooveResult.Ready -> result.titleKey
        is HingegrooveResult.Degraded -> result.reasonKey
        is HingegrooveResult.Empty -> result.reasonKey
        is HingegrooveResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: HingegrooveResult): String = when (result) {
        is HingegrooveResult.Ready -> result.suggestionKey
        is HingegrooveResult.Degraded -> result.suggestionKey
        is HingegrooveResult.Empty -> result.suggestionKey
        is HingegrooveResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: HingegrooveResult): Long = when (result) {
        is HingegrooveResult.Ready -> result.nowMs
        is HingegrooveResult.Degraded -> result.nowMs
        is HingegrooveResult.Empty -> result.nowMs
        is HingegrooveResult.Failed -> result.nowMs
    }

    /** 是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: HingegrooveResult): Boolean = when (result) {
        is HingegrooveResult.Ready -> false
        is HingegrooveResult.Degraded -> true
        is HingegrooveResult.Empty -> true
        is HingegrooveResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1
        const val CODE_COVER_ILLEGAL = 2

        private const val ANGLE_FULL = 180
        private const val ANGLE_MIN = 60
        private const val ANGLE_FACTOR = 120

        const val KEY_NEGATIVE = "hinge.groove.negative"
        const val KEY_COVER_ILLEGAL = "hinge.groove.cover_illegal"
        const val KEY_GROOVE_ZERO = "hinge.groove.groove_zero"
        const val KEY_TOO_SHALLOW = "hinge.groove.too_shallow"
        const val KEY_OK_TITLE = "hinge.groove.ok_title"
        const val KEY_OK_BODY = "hinge.groove.ok_body"

        const val SUG_NEGATIVE = "hinge.groove.sug_check_input"
        const val SUG_COVER_ILLEGAL = "hinge.groove.sug_pick_cover"
        const val SUG_GROOVE_ZERO = "hinge.groove.sug_cut_groove"
        const val SUG_DEEPEN = "hinge.groove.sug_deepen"
        const val SUG_NONE = "hinge.groove.sug_none"
    }
}
