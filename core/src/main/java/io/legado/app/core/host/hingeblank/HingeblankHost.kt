package io.legado.app.core.host.hingeblank

/**
 * 压槽空态诊断宿主。
 * 为什么要有这一层：空数据必须有兜底文案与可执行建议，不允许白屏；
 * 判定集中在这里，壳层只翻译 key，避免每个页面各写一套空态分支。
 * 适用条件：纯内存判定，不做 IO，不等异步，时间戳由入参带入。
 */
class HingeblankHost {

    /**
     * 诊断主入口：按槽深、封厚、轴长依次判定四态，各态挂自己的文案键与建议键。
     * 空态分支集中在本层，壳层只翻译 key，避免各页面各写一套空态判定与建议。
     */
    fun diagnose(input: HingeblankInput): HingeblankResult {
        if (input.grooveDepth < 0 || input.coverThickness < 0 || input.spineLength < 0) {
            return HingeblankResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.coverThickness == 0) {
            return HingeblankResult.Failed(
                code = CODE_COVER_ILLEGAL,
                reasonKey = KEY_COVER_ILLEGAL,
                suggestionKey = SUG_COVER_ILLEGAL,
                nowMs = input.nowMs
            )
        }
        if (input.grooveDepth == 0) {
            return HingeblankResult.Empty(
                reasonKey = KEY_GROOVE_ZERO,
                suggestionKey = SUG_GROOVE_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.spineLength == 0) {
            return HingeblankResult.Empty(
                reasonKey = KEY_SPINE_ZERO,
                suggestionKey = SUG_SPINE_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.grooveDepth < input.coverThickness) {
            return HingeblankResult.Degraded(
                reasonKey = KEY_TOO_SHALLOW,
                suggestionKey = SUG_DEEPEN,
                nowMs = input.nowMs
            )
        }
        return HingeblankResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: HingeblankResult): String = when (result) {
        is HingeblankResult.Ready -> result.titleKey
        is HingeblankResult.Degraded -> result.reasonKey
        is HingeblankResult.Empty -> result.reasonKey
        is HingeblankResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: HingeblankResult): String = when (result) {
        is HingeblankResult.Ready -> result.suggestionKey
        is HingeblankResult.Degraded -> result.suggestionKey
        is HingeblankResult.Empty -> result.suggestionKey
        is HingeblankResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: HingeblankResult): Long = when (result) {
        is HingeblankResult.Ready -> result.nowMs
        is HingeblankResult.Degraded -> result.nowMs
        is HingeblankResult.Empty -> result.nowMs
        is HingeblankResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: HingeblankResult): Boolean = when (result) {
        is HingeblankResult.Ready -> false
        is HingeblankResult.Degraded -> true
        is HingeblankResult.Empty -> true
        is HingeblankResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1
        const val CODE_COVER_ILLEGAL = 2

        const val KEY_NEGATIVE = "hinge.blank.negative"
        const val KEY_COVER_ILLEGAL = "hinge.blank.cover_illegal"
        const val KEY_GROOVE_ZERO = "hinge.blank.groove_zero"
        const val KEY_SPINE_ZERO = "hinge.blank.spine_zero"
        const val KEY_TOO_SHALLOW = "hinge.blank.too_shallow"
        const val KEY_OK_TITLE = "hinge.blank.ok_title"
        const val KEY_OK_BODY = "hinge.blank.ok_body"

        const val SUG_NEGATIVE = "hinge.blank.sug_check_input"
        const val SUG_COVER_ILLEGAL = "hinge.blank.sug_pick_cover"
        const val SUG_GROOVE_ZERO = "hinge.blank.sug_cut_groove"
        const val SUG_SPINE_ZERO = "hinge.blank.sug_set_spine"
        const val SUG_DEEPEN = "hinge.blank.sug_deepen"
        const val SUG_NONE = "hinge.blank.sug_none"
    }
}
