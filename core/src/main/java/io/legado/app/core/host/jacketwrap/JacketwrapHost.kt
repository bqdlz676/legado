package io.legado.app.core.host.jacketwrap

import kotlin.math.min

/**
 * 护封套合诊断宿主。
 * 为什么要有这一层：展开总宽与四边包边余量的判定口径集中在这里，壳层只翻译 key，
 * 避免每个封面各写一套够不够包的分支。
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 * 除法口径：除数恒为常数 2，不接外部输入为除数，杜绝除零；左右、上下余量先算总数再平分，
 * 余数留在后一条边，避免整数除法两边同时丢余量。
 */
class JacketwrapHost {

    private companion object {
        /** 单边包边下限：小于该值即判需接长（判据：包边 <10）。 */
        const val MIN_WRAP_AT = 10

        /** 平分余量所用的除数。 */
        const val DIV_SIDE = 2

        const val CODE_NEGATIVE = 1

        const val KEY_OK_TITLE = "jacket.wrap.ok_title"
        const val KEY_OK_BODY = "jacket.wrap.ok_body"
        const val KEY_EDGE_SHORT = "jacket.wrap.edge_short"
        const val SUG_LONGEN = "jacket.wrap.sug_lengthen"
        const val KEY_WIDTH_ZERO = "jacket.wrap.width_zero"
        const val SUG_ADD_WIDTH = "jacket.wrap.sug_add_width"
        const val KEY_HEIGHT_ZERO = "jacket.wrap.height_zero"
        const val SUG_ADD_HEIGHT = "jacket.wrap.sug_add_height"
        const val KEY_NEGATIVE = "jacket.wrap.negative"
        const val SUG_CHECK_INPUT = "jacket.wrap.sug_check_input"
        const val SUG_NONE = "jacket.wrap.sug_none"
    }

    /** 诊断入口：纯函数，同一条入参重复诊断结果一致，不保留宿主内部状态。 */
    fun diagnose(input: JacketwrapInput): JacketwrapResult {
        if (input.coverW < 0 || input.coverH < 0 || input.bookThick < 0) {
            return JacketwrapResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        if (input.coverW == 0) {
            return JacketwrapResult.Empty(
                reasonKey = KEY_WIDTH_ZERO,
                suggestionKey = SUG_ADD_WIDTH,
                nowMs = input.nowMs
            )
        }
        if (input.coverH == 0) {
            return JacketwrapResult.Empty(
                reasonKey = KEY_HEIGHT_ZERO,
                suggestionKey = SUG_ADD_HEIGHT,
                nowMs = input.nowMs
            )
        }

        val unfoldTotal = input.coverW * 2 + input.bookThick

        val topRaw = input.coverH - input.bookThick
        val topEdge = topRaw / DIV_SIDE
        val bottomEdge = topRaw - topEdge

        val leftRaw = input.coverW - input.bookThick
        val leftEdge = leftRaw / DIV_SIDE
        val rightEdge = leftRaw - leftEdge

        val edgeWrap = min(min(min(topEdge, bottomEdge), leftEdge), rightEdge)
        if (edgeWrap < MIN_WRAP_AT) {
            return JacketwrapResult.Degraded(
                unfoldTotal = unfoldTotal,
                edgeWrap = edgeWrap,
                suggestedSide = MIN_WRAP_AT,
                reasonKey = KEY_EDGE_SHORT,
                suggestionKey = SUG_LONGEN,
                nowMs = input.nowMs
            )
        }
        return JacketwrapResult.Ready(
            unfoldTotal = unfoldTotal,
            topEdge = topEdge,
            bottomEdge = bottomEdge,
            leftEdge = leftEdge,
            rightEdge = rightEdge,
            edgeWrap = edgeWrap,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底空串。 */
    fun reasonOf(result: JacketwrapResult): String = when (result) {
        is JacketwrapResult.Ready -> result.titleKey
        is JacketwrapResult.Degraded -> result.reasonKey
        is JacketwrapResult.Empty -> result.reasonKey
        is JacketwrapResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，Ready 无建议给 NONE。 */
    fun suggestionOf(result: JacketwrapResult): String = when (result) {
        is JacketwrapResult.Ready -> SUG_NONE
        is JacketwrapResult.Degraded -> result.suggestionKey
        is JacketwrapResult.Empty -> result.suggestionKey
        is JacketwrapResult.Failed -> result.suggestionKey
    }

    /** 是否挂可执行动作：Ready 无需动作，其余三态各有对应建议。 */
    fun hasAction(result: JacketwrapResult): Boolean = when (result) {
        is JacketwrapResult.Ready -> false
        is JacketwrapResult.Degraded -> true
        is JacketwrapResult.Empty -> true
        is JacketwrapResult.Failed -> true
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: JacketwrapResult): Long = when (result) {
        is JacketwrapResult.Ready -> result.nowMs
        is JacketwrapResult.Degraded -> result.nowMs
        is JacketwrapResult.Empty -> result.nowMs
        is JacketwrapResult.Failed -> result.nowMs
    }
}
