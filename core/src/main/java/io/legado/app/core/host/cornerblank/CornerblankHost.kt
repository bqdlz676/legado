package io.legado.app.core.host.cornerblank

/**
 * 书角空态诊断宿主。
 * 为什么要有这一层：空数据必须有兜底文案与可执行建议，不允许白屏；
 * 判定集中在这里，壳层只翻译 key，避免每个页面各写一套空态分支。
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 * 空态口径：边长为零、页厚为零（非法）、页宽为零三态分列；
 * 三项齐备后再判边长对折厚的余量，余量不足给加长建议。
 */
class CornerblankHost {

    fun diagnose(input: CornerblankInput): CornerblankResult {
        if (input.guardSide < 0 || input.pageThickness < 0 || input.pageWidth < 0) {
            return CornerblankResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        if (input.guardSide == 0) {
            return CornerblankResult.Empty(
                reasonKey = KEY_SIDE_ZERO,
                suggestionKey = SUG_ADD_SIDE,
                nowMs = input.nowMs
            )
        }
        if (input.pageThickness == 0) {
            return CornerblankResult.Empty(
                reasonKey = KEY_THICK_ILLEGAL,
                suggestionKey = SUG_CHECK_THICK,
                nowMs = input.nowMs
            )
        }
        if (input.pageWidth == 0) {
            return CornerblankResult.Empty(
                reasonKey = KEY_WIDTH_ZERO,
                suggestionKey = SUG_ADD_WIDTH,
                nowMs = input.nowMs
            )
        }
        if (input.guardSide < input.pageThickness * 2) {
            return CornerblankResult.Degraded(
                reasonKey = KEY_TOO_THIN,
                suggestionKey = SUG_LONGEN,
                nowMs = input.nowMs
            )
        }
        return CornerblankResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: CornerblankResult): String = when (result) {
        is CornerblankResult.Ready -> result.titleKey
        is CornerblankResult.Degraded -> result.reasonKey
        is CornerblankResult.Empty -> result.reasonKey
        is CornerblankResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: CornerblankResult): String = when (result) {
        is CornerblankResult.Ready -> SUG_NONE
        is CornerblankResult.Degraded -> result.suggestionKey
        is CornerblankResult.Empty -> result.suggestionKey
        is CornerblankResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: CornerblankResult): Long = when (result) {
        is CornerblankResult.Ready -> result.nowMs
        is CornerblankResult.Degraded -> result.nowMs
        is CornerblankResult.Empty -> result.nowMs
        is CornerblankResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: CornerblankResult): Boolean = when (result) {
        is CornerblankResult.Ready -> false
        is CornerblankResult.Degraded -> true
        is CornerblankResult.Empty -> true
        is CornerblankResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "corner.blank.negative"
        const val KEY_SIDE_ZERO = "corner.blank.side_zero"
        const val KEY_THICK_ILLEGAL = "corner.blank.thick_illegal"
        const val KEY_WIDTH_ZERO = "corner.blank.width_zero"
        const val KEY_TOO_THIN = "corner.blank.too_thin"
        const val KEY_OK_TITLE = "corner.blank.ok_title"
        const val KEY_OK_BODY = "corner.blank.ok_body"

        const val SUG_CHECK_INPUT = "corner.blank.sug_check_input"
        const val SUG_ADD_SIDE = "corner.blank.sug_add_side"
        const val SUG_CHECK_THICK = "corner.blank.sug_check_thick"
        const val SUG_ADD_WIDTH = "corner.blank.sug_add_width"
        const val SUG_LONGEN = "corner.blank.sug_lengthen"
        const val SUG_NONE = "corner.blank.sug_none"
    }
}
