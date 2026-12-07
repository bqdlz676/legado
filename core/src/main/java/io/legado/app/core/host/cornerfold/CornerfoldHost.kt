package io.legado.app.core.host.cornerfold

/**
 * 折角适配诊断宿主。
 * 为什么要有这一层：可见宽与盖字判定集中在这里，壳层只翻译 key，
 * 避免每个阅读页各写一套折宽分支。
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 * 盖字口径：折边长超过页宽六分之一即盖字；用乘六比较，避免整数除法把临界值压平。
 */
class CornerfoldHost {

    fun diagnose(input: CornerfoldInput): CornerfoldResult {
        if (input.foldSide < 0 || input.pageWidth < 0) {
            return CornerfoldResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        if (input.pageWidth == 0) {
            return CornerfoldResult.Empty(
                reasonKey = KEY_WIDTH_ZERO,
                suggestionKey = SUG_ADD_WIDTH,
                nowMs = input.nowMs
            )
        }
        if (input.foldSide == 0) {
            return CornerfoldResult.Empty(
                reasonKey = KEY_FOLD_ZERO,
                suggestionKey = SUG_CHECK_FOLD,
                nowMs = input.nowMs
            )
        }
        val visibleWidth = if (input.foldSide >= input.pageWidth) {
            0
        } else {
            input.pageWidth - input.foldSide
        }
        val coversText = input.foldSide * 6 > input.pageWidth
        val suggestedFold = input.pageWidth / 6
        if (coversText) {
            return CornerfoldResult.Degraded(
                visibleWidth = visibleWidth,
                suggestedFold = suggestedFold,
                reasonKey = KEY_COVER,
                suggestionKey = SUG_SMALLER,
                nowMs = input.nowMs
            )
        }
        return CornerfoldResult.Ready(
            visibleWidth = visibleWidth,
            coversText = false,
            suggestedFold = suggestedFold,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: CornerfoldResult): String = when (result) {
        is CornerfoldResult.Ready -> result.titleKey
        is CornerfoldResult.Degraded -> result.reasonKey
        is CornerfoldResult.Empty -> result.reasonKey
        is CornerfoldResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: CornerfoldResult): String = when (result) {
        is CornerfoldResult.Ready -> SUG_NONE
        is CornerfoldResult.Degraded -> result.suggestionKey
        is CornerfoldResult.Empty -> result.suggestionKey
        is CornerfoldResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: CornerfoldResult): Long = when (result) {
        is CornerfoldResult.Ready -> result.nowMs
        is CornerfoldResult.Degraded -> result.nowMs
        is CornerfoldResult.Empty -> result.nowMs
        is CornerfoldResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: CornerfoldResult): Boolean = when (result) {
        is CornerfoldResult.Ready -> false
        is CornerfoldResult.Degraded -> true
        is CornerfoldResult.Empty -> true
        is CornerfoldResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "corner.fold.negative"
        const val KEY_WIDTH_ZERO = "corner.fold.width_zero"
        const val KEY_FOLD_ZERO = "corner.fold.fold_zero"
        const val KEY_COVER = "corner.fold.covers_text"
        const val KEY_OK_TITLE = "corner.fold.ok_title"
        const val KEY_OK_BODY = "corner.fold.ok_body"

        const val SUG_CHECK_INPUT = "corner.fold.sug_check_input"
        const val SUG_ADD_WIDTH = "corner.fold.sug_add_width"
        const val SUG_CHECK_FOLD = "corner.fold.sug_check_fold"
        const val SUG_SMALLER = "corner.fold.sug_smaller"
        const val SUG_NONE = "corner.fold.sug_none"
    }
}
