package io.legado.app.core.host.cornerguard

/**
 * 护角适配诊断宿主。
 * 为什么要有这一层：边长与厚度的适配口径集中在这里，壳层只翻译 key，
 * 避免每个封面各写一套够不够包的分支。
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 * 除法口径：先判厚度为零再除，杜绝除零；比较厚度与半边长用乘二比较，避免整数除法丢余量。
 */
class CornerguardHost {

    fun diagnose(input: CornerguardInput): CornerguardResult {
        if (input.guardSide < 0 || input.pageThickness < 0) {
            return CornerguardResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        if (input.guardSide == 0) {
            return CornerguardResult.Empty(
                reasonKey = KEY_SIDE_ZERO,
                suggestionKey = SUG_ADD_SIDE,
                nowMs = input.nowMs
            )
        }
        if (input.pageThickness == 0) {
            return CornerguardResult.Empty(
                reasonKey = KEY_THICK_ZERO,
                suggestionKey = SUG_ADD_THICK,
                nowMs = input.nowMs
            )
        }
        val coveragePages = input.guardSide / input.pageThickness
        val requiredSide = input.pageThickness * 2
        val needLonger = requiredSide > input.guardSide
        if (needLonger) {
            return CornerguardResult.Degraded(
                coveragePages = coveragePages,
                suggestedSide = requiredSide,
                reasonKey = KEY_TOO_THICK,
                suggestionKey = SUG_LONGEN,
                nowMs = input.nowMs
            )
        }
        return CornerguardResult.Ready(
            coveragePages = coveragePages,
            enoughWrap = true,
            suggestedSide = input.guardSide,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: CornerguardResult): String = when (result) {
        is CornerguardResult.Ready -> result.titleKey
        is CornerguardResult.Degraded -> result.reasonKey
        is CornerguardResult.Empty -> result.reasonKey
        is CornerguardResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: CornerguardResult): String = when (result) {
        is CornerguardResult.Ready -> SUG_NONE
        is CornerguardResult.Degraded -> result.suggestionKey
        is CornerguardResult.Empty -> result.suggestionKey
        is CornerguardResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: CornerguardResult): Long = when (result) {
        is CornerguardResult.Ready -> result.nowMs
        is CornerguardResult.Degraded -> result.nowMs
        is CornerguardResult.Empty -> result.nowMs
        is CornerguardResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: CornerguardResult): Boolean = when (result) {
        is CornerguardResult.Ready -> false
        is CornerguardResult.Degraded -> true
        is CornerguardResult.Empty -> true
        is CornerguardResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "corner.guard.negative"
        const val KEY_SIDE_ZERO = "corner.guard.side_zero"
        const val KEY_THICK_ZERO = "corner.guard.thick_zero"
        const val KEY_TOO_THICK = "corner.guard.too_thick"
        const val KEY_OK_TITLE = "corner.guard.ok_title"
        const val KEY_OK_BODY = "corner.guard.ok_body"

        const val SUG_CHECK_INPUT = "corner.guard.sug_check_input"
        const val SUG_ADD_SIDE = "corner.guard.sug_add_side"
        const val SUG_ADD_THICK = "corner.guard.sug_add_thick"
        const val SUG_LONGEN = "corner.guard.sug_lengthen"
        const val SUG_NONE = "corner.guard.sug_none"
    }
}
