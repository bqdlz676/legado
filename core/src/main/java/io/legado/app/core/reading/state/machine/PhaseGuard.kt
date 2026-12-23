package io.legado.app.core.reading.state.machine

/**
 * 进入某态的前置条件上下文：纯布尔口径，避免状态机反向依赖选区件。
 *
 * 〔字段口径〕
 * - hasSelection：当前是否已有选区（柄已落位，区间可空）。
 * - selectionEmpty：已有选区但区间长度为 0（起点等于终点）。
 */
data class GuardContext(
    val hasSelection: Boolean,
    val selectionEmpty: Boolean,
) {
    companion object {
        /** 无选区兜底上下文：供不校验选区的转移使用。 */
        val None: GuardContext = GuardContext(hasSelection = false, selectionEmpty = true)
    }
}

/**
 * 进入前置守卫：满足条件返 null，不满足返拒绝原因（不抛异常）。
 *
 * 〔规则〕
 * - [ReadPhase.Selection]：要求已有选区（选区柄已落位）。
 * - [ReadPhase.Translating]：要求已有选区且选区非空（空选区无可译文本）。
 * - 其余四态：无前置条件，一律放行。
 */
object PhaseGuard {

    /** 拒绝原因：尚无选区。 */
    const val REASON_NO_SELECTION = "selection-missing"

    /** 拒绝原因：选区长度为 0。 */
    const val REASON_SELECTION_EMPTY = "selection-empty"

    /**
     * 校验能否进入 [phase]。
     * @return null 放行；否则返回稳定拒绝原因串，供留痕与 UI 提示。
     */
    fun canEnter(phase: ReadPhase, ctx: GuardContext): String? = when (phase) {
        ReadPhase.Selection ->
            if (ctx.hasSelection) null else REASON_NO_SELECTION

        ReadPhase.Translating -> when {
            !ctx.hasSelection -> REASON_NO_SELECTION
            ctx.selectionEmpty -> REASON_SELECTION_EMPTY
            else -> null
        }

        ReadPhase.Loading,
        ReadPhase.Scrolling,
        ReadPhase.Menu,
        ReadPhase.Exiting -> null
    }
}
