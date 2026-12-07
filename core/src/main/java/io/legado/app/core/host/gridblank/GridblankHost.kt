package io.legado.app.core.host.gridblank

/**
 * 方格空态诊断宿主。
 * 为什么要有这一层：空数据必须有兜底文案与可执行建议，不允许白屏；
 * 判定集中在这里，壳层只翻译 key，避免每个页面各写一套空态分支。
 * 适用条件：纯内存判定，不做 IO，不等异步，时间戳由入参带入。
 */
class GridblankHost {

    /**
     * 诊断入口：先挡负值，再按边长为零、版心非法、压深为零的顺序落空态，
     * 格大于版心进 Degraded，全部合规进 Ready（判据④）。
     */
    fun diagnose(input: GridblankInput): GridblankResult {
        if (input.side < 0 || input.pageWidth < 0 || input.pageHeight < 0 || input.depth < 0) {
            return GridblankResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.side == 0) {
            return GridblankResult.Empty(
                reasonKey = KEY_SIDE_ZERO,
                suggestionKey = SUG_SIDE_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.pageWidth == 0 || input.pageHeight == 0) {
            return GridblankResult.Empty(
                reasonKey = KEY_PAGE_ILLEGAL,
                suggestionKey = SUG_PAGE_ILLEGAL,
                nowMs = input.nowMs
            )
        }
        if (input.depth == 0) {
            return GridblankResult.Empty(
                reasonKey = KEY_DEPTH_ZERO,
                suggestionKey = SUG_DEPTH_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.side > input.pageWidth || input.side > input.pageHeight) {
            return GridblankResult.Degraded(
                reasonKey = KEY_OVERSIZE,
                suggestionKey = SUG_SHRINK,
                nowMs = input.nowMs
            )
        }
        return GridblankResult.Ready(
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，空态/拒入给原因键。 */
    fun reasonOf(result: GridblankResult): String = when (result) {
        is GridblankResult.Ready -> result.titleKey
        is GridblankResult.Degraded -> result.reasonKey
        is GridblankResult.Empty -> result.reasonKey
        is GridblankResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: GridblankResult): String = when (result) {
        is GridblankResult.Ready -> result.suggestionKey
        is GridblankResult.Degraded -> result.suggestionKey
        is GridblankResult.Empty -> result.suggestionKey
        is GridblankResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: GridblankResult): Long = when (result) {
        is GridblankResult.Ready -> result.nowMs
        is GridblankResult.Degraded -> result.nowMs
        is GridblankResult.Empty -> result.nowMs
        is GridblankResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: GridblankResult): Boolean = when (result) {
        is GridblankResult.Ready -> false
        is GridblankResult.Degraded -> true
        is GridblankResult.Empty -> true
        is GridblankResult.Failed -> true
    }

    /** 结果错误码：仅 Failed 携带非零码，其余态为 0。 */
    fun codeOf(result: GridblankResult): Int = when (result) {
        is GridblankResult.Failed -> result.code
        else -> 0
    }

    companion object {
        /** 拒入错误码：输入含负值。 */
        const val CODE_NEGATIVE = 1

        const val KEY_NEGATIVE = "grid.blank.negative"
        const val KEY_SIDE_ZERO = "grid.blank.side_zero"
        const val KEY_PAGE_ILLEGAL = "grid.blank.page_illegal"
        const val KEY_DEPTH_ZERO = "grid.blank.depth_zero"
        const val KEY_OVERSIZE = "grid.blank.oversize"
        const val KEY_OK_TITLE = "grid.blank.ok_title"
        const val KEY_OK_BODY = "grid.blank.ok_body"

        const val SUG_NEGATIVE = "grid.blank.sug_check_input"
        const val SUG_SIDE_ZERO = "grid.blank.sug_add_side"
        const val SUG_PAGE_ILLEGAL = "grid.blank.sug_set_page"
        const val SUG_DEPTH_ZERO = "grid.blank.sug_add_depth"
        const val SUG_SHRINK = "grid.blank.sug_shrink_side"
        const val SUG_NONE = "grid.blank.sug_none"
    }
}
