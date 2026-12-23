package io.legado.app.core.host.bmkblank

/**
 * 书签空态装配宿主。
 * 为什么要有这一层：空数据必须有兜底文案与可点的下一步，不允许出现白屏；
 * 把判定集中在这里，壳层只负责把 key 翻译成文字，避免每个页面各写一套判断。
 * 适用条件：纯内存判定，不做 IO，不等异步。
 */
class BmkblankHost {

    fun assemble(input: BmkblankInput): BmkblankResult {
        if (input.total < 0 || input.matched < 0) {
            return BmkblankResult.Failed(CODE_NEGATIVE, KEY_NEGATIVE)
        }
        if (input.matched > input.total) {
            return BmkblankResult.Failed(CODE_MATCH_OVER, KEY_MATCH_OVER)
        }
        if (input.total == 0 && input.loading) {
            return BmkblankResult.Ready(
                titleKey = KEY_LOADING_TITLE,
                bodyKey = KEY_LOADING_BODY,
                actionKey = KEY_ACTION_NONE,
                illustration = BmkblankKind.LOADING
            )
        }
        if (input.total == 0) {
            return BmkblankResult.Ready(
                titleKey = KEY_EMPTY_TITLE,
                bodyKey = KEY_EMPTY_BODY,
                actionKey = KEY_ACTION_ADD,
                illustration = BmkblankKind.NO_BOOKMARK
            )
        }
        if (input.matched == 0) {
            return BmkblankResult.Ready(
                titleKey = KEY_NOMATCH_TITLE,
                bodyKey = KEY_NOMATCH_BODY,
                actionKey = KEY_ACTION_CLEAR,
                illustration = BmkblankKind.NO_MATCH
            )
        }
        // 有内容可显示：不该显示空态，交给壳层正常渲染列表。
        return BmkblankResult.Empty(KEY_NOT_BLANK)
    }

    /**
     * 只有标题与正文、没有插画资源时的降级装配：
     * 空态仍要出现（不允许白屏），但去掉插画位，避免壳层去找不存在的图。
     */
    fun assembleTextOnly(input: BmkblankInput): BmkblankResult {
        val full = assemble(input)
        return when (full) {
            is BmkblankResult.Ready -> BmkblankResult.Degraded(
                titleKey = full.titleKey,
                bodyKey = full.bodyKey,
                reasonKey = KEY_NO_ILLUSTRATION
            )

            else -> full
        }
    }

    /** 空态种类，壳层选插画与埋点用，四态之外的输入一律给 NONE。 */
    fun kindOf(result: BmkblankResult): String = when (result) {
        is BmkblankResult.Ready -> result.illustration
        is BmkblankResult.Degraded -> BmkblankKind.NONE
        is BmkblankResult.Empty -> BmkblankKind.NONE
        is BmkblankResult.Failed -> BmkblankKind.NONE
    }

    companion object {
        const val CODE_NEGATIVE = 1
        const val CODE_MATCH_OVER = 2
        const val KEY_NEGATIVE = "bmk.blank.negative"
        const val KEY_MATCH_OVER = "bmk.blank.match_over"
        const val KEY_NOT_BLANK = "bmk.blank.not_blank"
        const val KEY_LOADING_TITLE = "bmk.blank.loading_title"
        const val KEY_LOADING_BODY = "bmk.blank.loading_body"
        const val KEY_EMPTY_TITLE = "bmk.blank.empty_title"
        const val KEY_EMPTY_BODY = "bmk.blank.empty_body"
        const val KEY_NOMATCH_TITLE = "bmk.blank.nomatch_title"
        const val KEY_NOMATCH_BODY = "bmk.blank.nomatch_body"
        const val KEY_ACTION_ADD = "bmk.blank.action_add"
        const val KEY_ACTION_CLEAR = "bmk.blank.action_clear"
        const val KEY_ACTION_NONE = "bmk.blank.action_none"
        const val KEY_NO_ILLUSTRATION = "bmk.blank.no_illustration"
    }
}
