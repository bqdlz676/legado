package io.legado.app.core.host.sleeveopen

/**
 * 护书套开口匹配宿主。
 * 为什么要有这一层：余量、束带判定与建议宽集中在纯内存里算，壳层只翻译 key，
 * 避免每个页面各写一套开口分支；不做 IO，不等异步，时间戳由入参带入。
 * 适用条件：开口宽与书厚均为毫米整数，除数先判零再除。
 */
class SleeveopenHost {

    fun diagnose(input: SleeveopenInput): SleeveopenResult {
        if (input.openingWidth < 0 || input.bookThickness < 0) {
            return SleeveopenResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.bookThickness == 0) {
            return SleeveopenResult.Empty(
                reasonKey = KEY_THICK_ZERO,
                suggestionKey = SUG_THICK_ZERO,
                nowMs = input.nowMs
            )
        }
        val margin = input.openingWidth - input.bookThickness
        val targetMargin = input.bookThickness / BAND_MARGIN_DENOM
        val suggestedWidth = input.bookThickness + targetMargin
        if (margin < 0) {
            return SleeveopenResult.Degraded(
                margin = margin,
                suggestedWidth = suggestedWidth,
                reasonKey = KEY_NARROW,
                suggestionKey = SUG_NARROW,
                nowMs = input.nowMs
            )
        }
        val needsBand = margin > targetMargin
        return SleeveopenResult.Ready(
            margin = margin,
            needsBand = needsBand,
            suggestedWidth = suggestedWidth,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = if (needsBand) SUG_BAND else SUG_NONE,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: SleeveopenResult): String = when (result) {
        is SleeveopenResult.Ready -> result.titleKey
        is SleeveopenResult.Degraded -> result.reasonKey
        is SleeveopenResult.Empty -> result.reasonKey
        is SleeveopenResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: SleeveopenResult): String = when (result) {
        is SleeveopenResult.Ready -> result.suggestionKey
        is SleeveopenResult.Degraded -> result.suggestionKey
        is SleeveopenResult.Empty -> result.suggestionKey
        is SleeveopenResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: SleeveopenResult): Long = when (result) {
        is SleeveopenResult.Ready -> result.nowMs
        is SleeveopenResult.Degraded -> result.nowMs
        is SleeveopenResult.Empty -> result.nowMs
        is SleeveopenResult.Failed -> result.nowMs
    }

    /** 是否需要引导动作：需束带的 Ready 也要动作，其余非 Ready 必给建议。 */
    fun hasAction(result: SleeveopenResult): Boolean = when (result) {
        is SleeveopenResult.Ready -> result.needsBand
        is SleeveopenResult.Degraded -> true
        is SleeveopenResult.Empty -> true
        is SleeveopenResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "sleeve.open.negative"
        const val KEY_THICK_ZERO = "sleeve.open.thick_zero"
        const val KEY_NARROW = "sleeve.open.narrow"
        const val KEY_OK_TITLE = "sleeve.open.ok_title"
        const val KEY_OK_BODY = "sleeve.open.ok_body"

        const val SUG_NEGATIVE = "sleeve.open.sug_check_input"
        const val SUG_THICK_ZERO = "sleeve.open.sug_add_book"
        const val SUG_NARROW = "sleeve.open.sug_pick_larger"
        const val SUG_BAND = "sleeve.open.sug_add_band"
        const val SUG_NONE = "sleeve.open.sug_none"

        private const val BAND_MARGIN_DENOM = 4
    }
}
