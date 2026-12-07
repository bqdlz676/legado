package io.legado.app.core.host.sleevegrip

/**
 * 束带夹紧宿主。
 * 为什么要有这一层：夹紧力、压变形判定与建议张力集中在纯内存里算，壳层只翻译 key；
 * 不做 IO，不等异步，时间戳由入参带入。
 * 适用条件：张力限 0–1000，页数非负；除数为常量，页数为零已先判空。
 */
class SleevegripHost {

    fun diagnose(input: SleevegripInput): SleevegripResult {
        if (input.tension < TENSION_MIN || input.tension > TENSION_MAX) {
            return SleevegripResult.Failed(
                code = CODE_TENSION_RANGE,
                reasonKey = KEY_TENSION_RANGE,
                suggestionKey = SUG_PICK_TENSION,
                nowMs = input.nowMs
            )
        }
        if (input.pages < 0) {
            return SleevegripResult.Failed(
                code = CODE_PAGES_NEGATIVE,
                reasonKey = KEY_PAGES_NEGATIVE,
                suggestionKey = SUG_CHECK_PAGES,
                nowMs = input.nowMs
            )
        }
        if (input.pages == 0) {
            return SleevegripResult.Empty(
                reasonKey = KEY_PAGES_ZERO,
                suggestionKey = SUG_PAGES_ZERO,
                nowMs = input.nowMs
            )
        }
        val force = input.tension * input.pages / FORCE_DIVISOR
        val suggestedTension = if (input.pages > HEAVY_PAGES) HEAVY_TENSION else STANDARD_TENSION
        if (input.tension > DEFORM_THRESHOLD) {
            return SleevegripResult.Degraded(
                force = force,
                suggestedTension = suggestedTension,
                reasonKey = KEY_DEFORM,
                suggestionKey = SUG_LOOSEN,
                nowMs = input.nowMs
            )
        }
        return SleevegripResult.Ready(
            force = force,
            suggestedTension = suggestedTension,
            titleKey = KEY_OK_TITLE,
            bodyKey = KEY_OK_BODY,
            suggestionKey = SUG_NONE,
            nowMs = input.nowMs
        )
    }

    /** 结果对应的文案键：四态各取自己的 reason/title 键，非法兜底 NONE。 */
    fun reasonOf(result: SleevegripResult): String = when (result) {
        is SleevegripResult.Ready -> result.titleKey
        is SleevegripResult.Degraded -> result.reasonKey
        is SleevegripResult.Empty -> result.reasonKey
        is SleevegripResult.Failed -> result.reasonKey
    }

    /** 结果对应的建议键：壳层按此渲染动作按钮，无建议给 NONE。 */
    fun suggestionOf(result: SleevegripResult): String = when (result) {
        is SleevegripResult.Ready -> result.suggestionKey
        is SleevegripResult.Degraded -> result.suggestionKey
        is SleevegripResult.Empty -> result.suggestionKey
        is SleevegripResult.Failed -> result.suggestionKey
    }

    /** 诊断时间戳回传：口径与入参一致，宿主不另取时钟。 */
    fun snapshotMs(result: SleevegripResult): Long = when (result) {
        is SleevegripResult.Ready -> result.nowMs
        is SleevegripResult.Degraded -> result.nowMs
        is SleevegripResult.Empty -> result.nowMs
        is SleevegripResult.Failed -> result.nowMs
    }

    /** 是否需要引导动作：压变形与空态、非法必给建议，Ready 无动作。 */
    fun hasAction(result: SleevegripResult): Boolean = when (result) {
        is SleevegripResult.Ready -> false
        is SleevegripResult.Degraded -> true
        is SleevegripResult.Empty -> true
        is SleevegripResult.Failed -> true
    }

    companion object {
        const val CODE_TENSION_RANGE = 1
        const val CODE_PAGES_NEGATIVE = 2

        const val KEY_TENSION_RANGE = "sleeve.grip.tension_range"
        const val KEY_PAGES_NEGATIVE = "sleeve.grip.pages_negative"
        const val KEY_PAGES_ZERO = "sleeve.grip.pages_zero"
        const val KEY_DEFORM = "sleeve.grip.deform"
        const val KEY_OK_TITLE = "sleeve.grip.ok_title"
        const val KEY_OK_BODY = "sleeve.grip.ok_body"

        const val SUG_PICK_TENSION = "sleeve.grip.sug_pick_tension"
        const val SUG_CHECK_PAGES = "sleeve.grip.sug_check_pages"
        const val SUG_PAGES_ZERO = "sleeve.grip.sug_add_book"
        const val SUG_LOOSEN = "sleeve.grip.sug_loosen"
        const val SUG_NONE = "sleeve.grip.sug_none"

        private const val TENSION_MIN = 0
        private const val TENSION_MAX = 1000
        private const val DEFORM_THRESHOLD = 850
        private const val FORCE_DIVISOR = 100
        private const val HEAVY_PAGES = 600
        private const val STANDARD_TENSION = 800
        private const val HEAVY_TENSION = 650
    }
}
