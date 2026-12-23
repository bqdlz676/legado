package io.legado.app.core.host.cornerwear

/**
 * 书角磨损诊断宿主。
 * 为什么要有这一层：磨损度口径集中在这里，壳层只翻译 key，
 * 避免每个阅读页各写一套磨损分级分支。
 * 适用条件：纯内存整数判定，不做 IO，不等异步，时间戳由入参带入。
 * 磨损口径：磨损度 = 翻动次数 × 纸质每转掉角速度，收口 0–1000；
 * 超过 800 判破角，超过 500 判偏重；次数先按上限收口，防止大数乘法溢出。
 */
class CornerwearHost {

    fun diagnose(input: CornerwearInput): CornerwearResult {
        if (input.turnCount < 0) {
            return CornerwearResult.Failed(
                code = CODE_NEGATIVE,
                reasonKey = KEY_NEGATIVE,
                suggestionKey = SUG_CHECK_INPUT,
                nowMs = input.nowMs
            )
        }
        if (input.paperGrade !in GRADE_MIN..GRADE_MAX) {
            return CornerwearResult.Failed(
                code = CODE_GRADE_ILLEGAL,
                reasonKey = KEY_GRADE_ILLEGAL,
                suggestionKey = SUG_CHECK_GRADE,
                nowMs = input.nowMs
            )
        }
        if (input.turnCount == 0) {
            return CornerwearResult.Empty(
                reasonKey = KEY_NO_TURN,
                suggestionKey = SUG_KEEP_RECORD,
                nowMs = input.nowMs
            )
        }
        val safeTurns = if (input.turnCount > WEAR_MAX) WEAR_MAX else input.turnCount
        val raw = safeTurns * wearPerTurn(input.paperGrade)
        val wear = if (raw >= WEAR_MAX) WEAR_MAX else raw
        val broken = wear > BROKEN_AT
        if (broken) {
            return CornerwearResult.Degraded(
                wear = wear,
                broken = true,
                reasonKey = KEY_BROKEN,
                suggestionKey = SUG_REPLACE_GUARD,
                nowMs = input.nowMs
            )
        }
        if (wear > WORN_AT) {
            return CornerwearResult.Degraded(
                wear = wear,
                broken = false,
                reasonKey = KEY_WORN,
                suggestionKey = SUG_REINFORCE,
                nowMs = input.nowMs
            )
        }
        return CornerwearResult.Ready(
            wear = wear,
            broken = false,
            suggestReplace = false,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: CornerwearResult): String = when (result) {
        is CornerwearResult.Ready -> result.titleKey
        is CornerwearResult.Degraded -> result.reasonKey
        is CornerwearResult.Empty -> result.reasonKey
        is CornerwearResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: CornerwearResult): String = when (result) {
        is CornerwearResult.Ready -> SUG_NONE
        is CornerwearResult.Degraded -> result.suggestionKey
        is CornerwearResult.Empty -> result.suggestionKey
        is CornerwearResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: CornerwearResult): Long = when (result) {
        is CornerwearResult.Ready -> result.nowMs
        is CornerwearResult.Degraded -> result.nowMs
        is CornerwearResult.Empty -> result.nowMs
        is CornerwearResult.Failed -> result.nowMs
    }

    /** 空态是否需要引导动作：Empty 与 Failed 必须有建议，Degraded 有建议，Ready 无。 */
    fun hasAction(result: CornerwearResult): Boolean = when (result) {
        is CornerwearResult.Ready -> false
        is CornerwearResult.Degraded -> true
        is CornerwearResult.Empty -> true
        is CornerwearResult.Failed -> true
    }

    /** 纸质每转掉角速度：等级越糙，每转磨损越大；仅在等级 1–5 内取值。 */
    private fun wearPerTurn(grade: Int): Int = when (grade) {
        1 -> FACTOR_GRADE_1
        2 -> FACTOR_GRADE_2
        3 -> FACTOR_GRADE_3
        4 -> FACTOR_GRADE_4
        5 -> FACTOR_GRADE_5
        else -> 0
    }

    companion object {
        const val CODE_NEGATIVE = 1
        const val CODE_GRADE_ILLEGAL = 2

        const val WEAR_MAX = 1000
        const val BROKEN_AT = 800
        const val WORN_AT = 500
        const val GRADE_MIN = 1
        const val GRADE_MAX = 5

        private const val FACTOR_GRADE_1 = 10
        private const val FACTOR_GRADE_2 = 8
        private const val FACTOR_GRADE_3 = 6
        private const val FACTOR_GRADE_4 = 4
        private const val FACTOR_GRADE_5 = 2

        const val KEY_NEGATIVE = "corner.wear.negative"
        const val KEY_GRADE_ILLEGAL = "corner.wear.grade_illegal"
        const val KEY_NO_TURN = "corner.wear.no_turn"
        const val KEY_BROKEN = "corner.wear.broken"
        const val KEY_WORN = "corner.wear.worn"
        const val KEY_OK_TITLE = "corner.wear.ok_title"
        const val KEY_OK_BODY = "corner.wear.ok_body"

        const val SUG_CHECK_INPUT = "corner.wear.sug_check_input"
        const val SUG_CHECK_GRADE = "corner.wear.sug_check_grade"
        const val SUG_KEEP_RECORD = "corner.wear.sug_keep_record"
        const val SUG_REPLACE_GUARD = "corner.wear.sug_replace_guard"
        const val SUG_REINFORCE = "corner.wear.sug_reinforce"
        const val SUG_NONE = "corner.wear.sug_none"
    }
}
