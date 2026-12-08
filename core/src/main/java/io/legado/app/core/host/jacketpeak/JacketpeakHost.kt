package io.legado.app.core.host.jacketpeak

/**
 * 护封上沿对位诊断宿主。
 * 为什么要有这一层：超出量与露内封判定的口径集中在这里，壳层只翻译 key，
 * 避免每个封面各写一套偏不偏的分支。
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 * 比较口径：超出量 >6 才判露内封，边界 6 保留给 Ready；下移建议量只取超出阈值的部分。
 */
class JacketpeakHost {

    private companion object {
        /** 露内封阈值：上沿超出严格大于该值即需下移。 */
        const val EXPOSE_AT = 6

        const val CODE_NEGATIVE = 1

        const val KEY_OK_TITLE = "jacket.peak.ok_title"
        const val KEY_OK_BODY = "jacket.peak.ok_body"
        const val KEY_EXPOSE = "jacket.peak.expose_inner"
        const val SUG_DOWN = "jacket.peak.sug_shift_down"
        const val KEY_HEIGHT_ZERO = "jacket.peak.height_zero"
        const val SUG_ADD_HEIGHT = "jacket.peak.sug_add_height"
        const val KEY_NEGATIVE = "jacket.peak.negative"
        const val SUG_CHECK_INPUT = "jacket.peak.sug_check_input"
        const val SUG_NONE = "jacket.peak.sug_none"
    }

    /** 诊断入口：纯函数，同一条入参重复诊断结果一致，不保留宿主内部状态。 */
    fun diagnose(input: JacketpeakInput): JacketpeakResult {
        if (input.jacketH < 0 || input.bookH < 0) {
            return JacketpeakResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        if (input.bookH == 0) {
            return JacketpeakResult.Empty(
                reasonKey = KEY_HEIGHT_ZERO,
                suggestionKey = SUG_ADD_HEIGHT,
                nowMs = input.nowMs
            )
        }

        val overhang = input.jacketH - input.bookH
        val expose = overhang > EXPOSE_AT
        val suggestDown = if (expose) overhang - EXPOSE_AT else 0

        if (expose) {
            return JacketpeakResult.Degraded(
                overhang = overhang,
                suggestDown = suggestDown,
                reasonKey = KEY_EXPOSE,
                suggestionKey = SUG_DOWN,
                nowMs = input.nowMs
            )
        }
        return JacketpeakResult.Ready(
            overhang = overhang,
            suggestDown = suggestDown,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底空串。 */
    fun reasonOf(result: JacketpeakResult): String = when (result) {
        is JacketpeakResult.Ready -> result.titleKey
        is JacketpeakResult.Degraded -> result.reasonKey
        is JacketpeakResult.Empty -> result.reasonKey
        is JacketpeakResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，Ready 无建议给 NONE。 */
    fun suggestionOf(result: JacketpeakResult): String = when (result) {
        is JacketpeakResult.Ready -> SUG_NONE
        is JacketpeakResult.Degraded -> result.suggestionKey
        is JacketpeakResult.Empty -> result.suggestionKey
        is JacketpeakResult.Failed -> result.suggestionKey
    }

    /** 是否挂可执行动作：Ready 无需动作，其余三态各有对应建议。 */
    fun hasAction(result: JacketpeakResult): Boolean = when (result) {
        is JacketpeakResult.Ready -> false
        is JacketpeakResult.Degraded -> true
        is JacketpeakResult.Empty -> true
        is JacketpeakResult.Failed -> true
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: JacketpeakResult): Long = when (result) {
        is JacketpeakResult.Ready -> result.nowMs
        is JacketpeakResult.Degraded -> result.nowMs
        is JacketpeakResult.Empty -> result.nowMs
        is JacketpeakResult.Failed -> result.nowMs
    }
}
