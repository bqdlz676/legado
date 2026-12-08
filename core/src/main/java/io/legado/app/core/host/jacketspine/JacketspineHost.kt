package io.legado.app.core.host.jacketspine

/**
 * 书脊压脊诊断宿主。
 * 为什么要有这一层：脊宽余量与压脊线偏移的判定口径集中在这里，壳层只翻译 key，
 * 避免每个书脊各写一套紧不紧的分支。
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 * 除法口径：纸厚作除数，取参前先判零；余量平分脊线偏移时除数恒为常数 2。
 */
class JacketspineHost {

    private companion object {
        /** 余量偏紧阈值：脊宽余量 ≤ 该值即判需压脊线。 */
        const val CREASE_AT = 12

        /** 两侧铰链条数：预留宽 = 纸厚 × 该条数。 */
        const val HINGE_STRIPS = 2

        /** 脊线偏移平分所用的除数。 */
        const val DIV_SIDE = 2

        const val CODE_NEGATIVE = 1
        const val CODE_PAPER_ZERO = 2

        const val KEY_OK_TITLE = "jacket.spine.ok_title"
        const val KEY_OK_BODY = "jacket.spine.ok_body"
        const val KEY_TIGHT = "jacket.spine.tight"
        const val SUG_CREASE = "jacket.spine.sug_crease"
        const val KEY_WIDTH_ZERO = "jacket.spine.width_zero"
        const val SUG_ADD_WIDTH = "jacket.spine.sug_add_width"
        const val KEY_NEGATIVE = "jacket.spine.negative"
        const val KEY_PAPER_ZERO = "jacket.spine.paper_zero"
        const val SUG_CHECK_INPUT = "jacket.spine.sug_check_input"
        const val SUG_ADD_PAPER = "jacket.spine.sug_add_paper"
        const val SUG_NONE = "jacket.spine.sug_none"
    }

    /** 诊断入口：纯函数，同一条入参重复诊断结果一致，不保留宿主内部状态。 */
    fun diagnose(input: JacketspineInput): JacketspineResult {
        if (input.spineW < 0) {
            return JacketspineResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        if (input.paperT <= 0) {
            return JacketspineResult.Failed(
                code = CODE_PAPER_ZERO,
                reasonKey = KEY_PAPER_ZERO,
                suggestionKey = SUG_ADD_PAPER,
                nowMs = input.nowMs
            )
        }
        if (input.spineW == 0) {
            return JacketspineResult.Empty(
                reasonKey = KEY_WIDTH_ZERO,
                suggestionKey = SUG_ADD_WIDTH,
                nowMs = input.nowMs
            )
        }

        val sheets = input.spineW / input.paperT
        val reserve = input.paperT.toLong() * HINGE_STRIPS
        val spare = input.spineW.toLong() - reserve
        val lineOffset = spare / DIV_SIDE

        if (spare <= CREASE_AT) {
            return JacketspineResult.Degraded(
                sheets = sheets,
                spare = spare.toInt(),
                lineOffset = lineOffset.toInt(),
                reasonKey = KEY_TIGHT,
                suggestionKey = SUG_CREASE,
                nowMs = input.nowMs
            )
        }
        return JacketspineResult.Ready(
            sheets = sheets,
            spare = spare.toInt(),
            lineOffset = lineOffset.toInt(),
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底空串。 */
    fun reasonOf(result: JacketspineResult): String = when (result) {
        is JacketspineResult.Ready -> result.titleKey
        is JacketspineResult.Degraded -> result.reasonKey
        is JacketspineResult.Empty -> result.reasonKey
        is JacketspineResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，Ready 无建议给 NONE。 */
    fun suggestionOf(result: JacketspineResult): String = when (result) {
        is JacketspineResult.Ready -> SUG_NONE
        is JacketspineResult.Degraded -> result.suggestionKey
        is JacketspineResult.Empty -> result.suggestionKey
        is JacketspineResult.Failed -> result.suggestionKey
    }

    /** 是否挂可执行动作：Ready 无需动作，其余三态各有对应建议。 */
    fun hasAction(result: JacketspineResult): Boolean = when (result) {
        is JacketspineResult.Ready -> false
        is JacketspineResult.Degraded -> true
        is JacketspineResult.Empty -> true
        is JacketspineResult.Failed -> true
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: JacketspineResult): Long = when (result) {
        is JacketspineResult.Ready -> result.nowMs
        is JacketspineResult.Degraded -> result.nowMs
        is JacketspineResult.Empty -> result.nowMs
        is JacketspineResult.Failed -> result.nowMs
    }
}
