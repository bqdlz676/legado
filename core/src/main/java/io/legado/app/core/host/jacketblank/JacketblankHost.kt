package io.legado.app.core.host.jacketblank

/**
 * 护封空态诊断宿主。
 * 为什么要有这一层：空数据必须有兜底文案与可执行建议，不允许白屏；
 * 判定集中在这里，壳层只翻译 key，避免每个页面各写一套空态分支。
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 * 优先级口径：先封宽为零，再书厚非法，再书高为零；同一条输入只落最先命中的一态。
 */
class JacketblankHost {

    private companion object {
        const val CODE_ILLEGAL_THICK = 1
        const val CODE_ILLEGAL_HEIGHT = 2

        const val CASE_ZERO_WIDTH = "zero_width"
        const val CASE_ILLEGAL_THICK = "illegal_thickness"
        const val CASE_ZERO_HEIGHT = "zero_height"
        const val CASE_ILLEGAL_HEIGHT = "illegal_height"

        const val KEY_OK_TITLE = "jacket.blank.ok_title"
        const val KEY_OK_BODY = "jacket.blank.ok_body"
        const val KEY_ZERO_WIDTH = "jacket.blank.zero_width"
        const val SUG_ADD_WIDTH = "jacket.blank.sug_add_width"
        const val KEY_ILLEGAL_THICK = "jacket.blank.illegal_thickness"
        const val SUG_CHECK_THICK = "jacket.blank.sug_check_thickness"
        const val KEY_ZERO_HEIGHT = "jacket.blank.zero_height"
        const val SUG_ADD_HEIGHT = "jacket.blank.sug_add_height"
        const val KEY_HEIGHT_NEG = "jacket.blank.height_negative"
        const val SUG_CHECK_INPUT = "jacket.blank.sug_check_input"
        const val SUG_NONE = "jacket.blank.sug_none"
    }

    /** 诊断入口：纯函数，同一条入参重复诊断结果一致，不保留宿主内部状态。 */
    fun diagnose(input: JacketblankInput): JacketblankResult {
        if (input.coverW == 0) {
            return JacketblankResult.Empty(
                caseKey = CASE_ZERO_WIDTH,
                reasonKey = KEY_ZERO_WIDTH,
                suggestionKey = SUG_ADD_WIDTH,
                nowMs = input.nowMs
            )
        }
        if (input.bookThick < 0) {
            return JacketblankResult.Failed(
                code = CODE_ILLEGAL_THICK,
                caseKey = CASE_ILLEGAL_THICK,
                reasonKey = KEY_ILLEGAL_THICK,
                suggestionKey = SUG_CHECK_THICK,
                nowMs = input.nowMs
            )
        }
        if (input.bookH == 0) {
            return JacketblankResult.Empty(
                caseKey = CASE_ZERO_HEIGHT,
                reasonKey = KEY_ZERO_HEIGHT,
                suggestionKey = SUG_ADD_HEIGHT,
                nowMs = input.nowMs
            )
        }
        if (input.bookH < 0) {
            return JacketblankResult.Failed(
                code = CODE_ILLEGAL_HEIGHT,
                caseKey = CASE_ILLEGAL_HEIGHT,
                reasonKey = KEY_HEIGHT_NEG,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        return JacketblankResult.Ready(
            coverW = input.coverW,
            bookThick = input.bookThick,
            bookH = input.bookH,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底空串。 */
    fun reasonOf(result: JacketblankResult): String = when (result) {
        is JacketblankResult.Ready -> result.titleKey
        is JacketblankResult.Degraded -> result.reasonKey
        is JacketblankResult.Empty -> result.reasonKey
        is JacketblankResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，Ready 无建议给 NONE。 */
    fun suggestionOf(result: JacketblankResult): String = when (result) {
        is JacketblankResult.Ready -> SUG_NONE
        is JacketblankResult.Degraded -> result.suggestionKey
        is JacketblankResult.Empty -> result.suggestionKey
        is JacketblankResult.Failed -> result.suggestionKey
    }

    /** 是否挂可执行动作：Ready 无需动作，其余三态各有对应建议。 */
    fun hasAction(result: JacketblankResult): Boolean = when (result) {
        is JacketblankResult.Ready -> false
        is JacketblankResult.Degraded -> true
        is JacketblankResult.Empty -> true
        is JacketblankResult.Failed -> true
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: JacketblankResult): Long = when (result) {
        is JacketblankResult.Ready -> result.nowMs
        is JacketblankResult.Degraded -> result.nowMs
        is JacketblankResult.Empty -> result.nowMs
        is JacketblankResult.Failed -> result.nowMs
    }
}
