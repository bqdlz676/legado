package io.legado.app.core.host.sleeveblank

/**
 * 护书套空态诊断宿主。
 * 为什么要有这一层：空数据必须有兜底文案与可执行建议，不允许白屏；
 * 判定集中在这里，壳层只翻译 key，避免每个页面各写一套空态分支。
 * 适用条件：纯内存判定，不做 IO，不等异步，时间戳由入参带入。
 */
class SleeveblankHost {

    fun diagnose(input: SleeveblankInput): SleeveblankResult {
        if (input.sleeveLength < 0) {
            return SleeveblankResult.Failed(
                code = CODE_LENGTH_ILLEGAL,
                reasonKey = KEY_LENGTH_ILLEGAL,
                suggestionKey = SUG_PICK_LENGTH,
                nowMs = input.nowMs
            )
        }
        if (input.openingWidth < 0 || input.bookHeight < 0) {
            return SleeveblankResult.Failed(
                code = CODE_DIMENSION_NEGATIVE,
                reasonKey = KEY_DIMENSION_NEGATIVE,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        if (input.sleeveLength == 0) {
            return SleeveblankResult.Degraded(
                reasonKey = KEY_LENGTH_ZERO,
                suggestionKey = SUG_ADD_LENGTH,
                nowMs = input.nowMs
            )
        }
        if (input.openingWidth == 0) {
            return SleeveblankResult.Empty(
                reasonKey = KEY_OPENING_ZERO,
                suggestionKey = SUG_ADD_OPENING,
                nowMs = input.nowMs
            )
        }
        if (input.bookHeight == 0) {
            return SleeveblankResult.Empty(
                reasonKey = KEY_HEIGHT_ZERO,
                suggestionKey = SUG_ADD_BOOK,
                nowMs = input.nowMs
            )
        }
        return SleeveblankResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: SleeveblankResult): String = when (result) {
        is SleeveblankResult.Ready -> result.titleKey
        is SleeveblankResult.Degraded -> result.reasonKey
        is SleeveblankResult.Empty -> result.reasonKey
        is SleeveblankResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: SleeveblankResult): String = when (result) {
        is SleeveblankResult.Ready -> result.suggestionKey
        is SleeveblankResult.Degraded -> result.suggestionKey
        is SleeveblankResult.Empty -> result.suggestionKey
        is SleeveblankResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: SleeveblankResult): Long = when (result) {
        is SleeveblankResult.Ready -> result.nowMs
        is SleeveblankResult.Degraded -> result.nowMs
        is SleeveblankResult.Empty -> result.nowMs
        is SleeveblankResult.Failed -> result.nowMs
    }

    /** 空态与非法必须引导动作：Degraded、Empty、Failed 有建议，Ready 无。 */
    fun hasAction(result: SleeveblankResult): Boolean = when (result) {
        is SleeveblankResult.Ready -> false
        is SleeveblankResult.Degraded -> true
        is SleeveblankResult.Empty -> true
        is SleeveblankResult.Failed -> true
    }

    companion object {
        const val CODE_LENGTH_ILLEGAL = 1
        const val CODE_DIMENSION_NEGATIVE = 2

        const val KEY_LENGTH_ILLEGAL = "sleeve.blank.length_illegal"
        const val KEY_DIMENSION_NEGATIVE = "sleeve.blank.dimension_negative"
        const val KEY_LENGTH_ZERO = "sleeve.blank.length_zero"
        const val KEY_OPENING_ZERO = "sleeve.blank.opening_zero"
        const val KEY_HEIGHT_ZERO = "sleeve.blank.height_zero"
        const val KEY_OK_TITLE = "sleeve.blank.ok_title"
        const val KEY_OK_BODY = "sleeve.blank.ok_body"

        const val SUG_PICK_LENGTH = "sleeve.blank.sug_pick_length"
        const val SUG_CHECK_INPUT = "sleeve.blank.sug_check_input"
        const val SUG_ADD_LENGTH = "sleeve.blank.sug_add_length"
        const val SUG_ADD_OPENING = "sleeve.blank.sug_add_opening"
        const val SUG_ADD_BOOK = "sleeve.blank.sug_add_book"
        const val SUG_NONE = "sleeve.blank.sug_none"
    }
}
