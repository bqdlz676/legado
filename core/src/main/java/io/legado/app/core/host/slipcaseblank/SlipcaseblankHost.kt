package io.legado.app.core.host.slipcaseblank

/**
 * 函套空态宿主。
 * 为什么单独算：三种空态的判定顺序与建议键必须集中收口，
 * 分散到绘制层会出现同一情形两套文案。
 * 适用条件：纯整数内存几何，不做 IO，不取系统时钟。
 */
class SlipcaseblankHost {

    fun resolve(input: SlipcaseblankInput): SlipcaseblankResult {
        if (input.totalThickness < 0 || input.drawnDistance < 0) {
            return SlipcaseblankResult.Failed(CODE_ILLEGAL_MEASURE, KEY_ILLEGAL_MEASURE)
        }
        if (input.cavityLength < 0 || input.cavityHeight < 0) {
            return SlipcaseblankResult.Failed(CODE_ILLEGAL_CAVITY, KEY_ILLEGAL_CAVITY)
        }
        if (input.cavityLength == 0 || input.cavityHeight == 0) {
            return SlipcaseblankResult.Empty(KEY_BAD_CAVITY, SUGGEST_CHECK_CAVITY)
        }
        if (input.totalThickness == 0) {
            return SlipcaseblankResult.Empty(KEY_EMPTY_SHELF, SUGGEST_ADD_BOOK)
        }
        if (input.drawnDistance == 0) {
            return SlipcaseblankResult.Empty(KEY_NO_DRAW, SUGGEST_PULL_OUT)
        }
        if (input.drawnDistance > input.totalThickness) {
            return SlipcaseblankResult.Degraded(KEY_OVERDRAWN, SUGGEST_PUSH_BACK)
        }
        return SlipcaseblankResult.Ready(KEY_ACTIVE, SUGGEST_NONE)
    }

    /** 是否内腔非法：任一轴不大于零；入参负数归非法。 */
    fun cavityIllegal(cavityLength: Int, cavityHeight: Int): Boolean {
        return cavityLength <= 0 || cavityHeight <= 0
    }

    /** 是否空套：总厚为零；负数归非法不计空套。 */
    fun shelfEmpty(totalThickness: Int): Boolean {
        return totalThickness == 0
    }

    /** 是否未抽出：距离为零；负数归非法不计未抽出。 */
    fun notDrawn(drawnDistance: Int): Boolean {
        return drawnDistance == 0
    }

    /** 空态文案键：按判定顺序返回首个命中键；齐备返回活动键。 */
    fun reasonKeyOf(input: SlipcaseblankInput): String {
        return when (resolve(input)) {
            is SlipcaseblankResult.Ready -> KEY_ACTIVE
            is SlipcaseblankResult.Degraded -> KEY_OVERDRAWN
            is SlipcaseblankResult.Empty -> (resolve(input) as SlipcaseblankResult.Empty).reasonKey
            is SlipcaseblankResult.Failed -> (resolve(input) as SlipcaseblankResult.Failed).reasonKey
        }
    }

    /** 建议键：与文案键配对返回；齐备返回无建议键。 */
    fun suggestionKeyOf(input: SlipcaseblankInput): String {
        return when (val r = resolve(input)) {
            is SlipcaseblankResult.Ready -> r.suggestionKey
            is SlipcaseblankResult.Degraded -> r.suggestionKey
            is SlipcaseblankResult.Empty -> r.suggestionKey
            is SlipcaseblankResult.Failed -> SUGGEST_CHECK_INPUT
        }
    }

    companion object {
        const val CODE_ILLEGAL_MEASURE = 1
        const val CODE_ILLEGAL_CAVITY = 2

        const val KEY_ILLEGAL_MEASURE = "slipcase.blank.illegal_measure"
        const val KEY_ILLEGAL_CAVITY = "slipcase.blank.illegal_cavity"
        const val KEY_BAD_CAVITY = "slipcase.blank.bad_cavity"
        const val KEY_EMPTY_SHELF = "slipcase.blank.empty_shelf"
        const val KEY_NO_DRAW = "slipcase.blank.no_draw"
        const val KEY_OVERDRAWN = "slipcase.blank.overdrawn"
        const val KEY_ACTIVE = "slipcase.blank.active"

        const val SUGGEST_CHECK_CAVITY = "slipcase.blank.suggest_check_cavity"
        const val SUGGEST_ADD_BOOK = "slipcase.blank.suggest_add_book"
        const val SUGGEST_PULL_OUT = "slipcase.blank.suggest_pull_out"
        const val SUGGEST_PUSH_BACK = "slipcase.blank.suggest_push_back"
        const val SUGGEST_NONE = "slipcase.blank.suggest_none"
        const val SUGGEST_CHECK_INPUT = "slipcase.blank.suggest_check_input"
    }
}
