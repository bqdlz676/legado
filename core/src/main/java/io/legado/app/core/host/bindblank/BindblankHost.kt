package io.legado.app.core.host.bindblank

/**
 * 装订空态诊断宿主。
 * 为什么要有这一层：空数据必须有兜底文案与可执行建议，不允许白屏；
 * 判定集中在这里，壳层只翻译 key，避免每个页面各写一套空态分支。
 * 适用条件：纯内存判定，不做 IO，不等异步，时间戳由入参带入。
 */
class BindblankHost {

    fun diagnose(input: BindblankInput): BindblankResult {
        if (input.quires < 0 || input.pagesPerSig < 0) {
            return BindblankResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.threadDiameter <= 0) {
            return BindblankResult.Failed(
                code = CODE_THREAD_ILLEGAL,
                reasonKey = KEY_THREAD_ILLEGAL,
                suggestionKey = SUG_THREAD_ILLEGAL,
                nowMs = input.nowMs
            )
        }
        if (input.quires == 0) {
            return BindblankResult.Empty(
                reasonKey = KEY_QUIRE_ZERO,
                suggestionKey = SUG_QUIRE_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.pagesPerSig == 0) {
            return BindblankResult.Empty(
                reasonKey = KEY_PAGE_ZERO,
                suggestionKey = SUG_PAGE_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.pagesPerSig > THICK_MAX_PAGES) {
            return BindblankResult.Degraded(
                reasonKey = KEY_TOO_THICK,
                suggestionKey = SUG_SPLIT_SIG,
                nowMs = input.nowMs
            )
        }
        return BindblankResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: BindblankResult): String = when (result) {
        is BindblankResult.Ready -> result.titleKey
        is BindblankResult.Degraded -> result.reasonKey
        is BindblankResult.Empty -> result.reasonKey
        is BindblankResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: BindblankResult): String = when (result) {
        is BindblankResult.Ready -> result.suggestionKey
        is BindblankResult.Degraded -> result.suggestionKey
        is BindblankResult.Empty -> result.suggestionKey
        is BindblankResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: BindblankResult): Long = when (result) {
        is BindblankResult.Ready -> result.nowMs
        is BindblankResult.Degraded -> result.nowMs
        is BindblankResult.Empty -> result.nowMs
        is BindblankResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: BindblankResult): Boolean = when (result) {
        is BindblankResult.Ready -> false
        is BindblankResult.Degraded -> true
        is BindblankResult.Empty -> true
        is BindblankResult.Failed -> true
    }

    companion object {
        const val CODE_NEGATIVE = 1
        const val CODE_THREAD_ILLEGAL = 2

        const val KEY_NEGATIVE = "bind.blank.negative"
        const val KEY_THREAD_ILLEGAL = "bind.blank.thread_illegal"
        const val KEY_QUIRE_ZERO = "bind.blank.quire_zero"
        const val KEY_PAGE_ZERO = "bind.blank.page_zero"
        const val KEY_TOO_THICK = "bind.blank.too_thick"
        const val KEY_OK_TITLE = "bind.blank.ok_title"
        const val KEY_OK_BODY = "bind.blank.ok_body"

        const val SUG_NEGATIVE = "bind.blank.sug_check_input"
        const val SUG_THREAD_ILLEGAL = "bind.blank.sug_pick_thread"
        const val SUG_QUIRE_ZERO = "bind.blank.sug_add_quire"
        const val SUG_PAGE_ZERO = "bind.blank.sug_add_page"
        const val SUG_SPLIT_SIG = "bind.blank.sug_split_sig"
        const val SUG_NONE = "bind.blank.sug_none"

        private const val THICK_MAX_PAGES = 32
    }
}
