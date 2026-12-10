package io.legado.app.core.host.doublank

/**
 * 句读空态装配宿主。
 * 为什么集中装配：句读页有三种"没东西可看"的情形，散在界面里写会各写一套文案键，
 * 文案改一次要改三处；这里一次判定、一次给键，界面只管翻译。
 * 适用条件：纯内存判断，不做 IO。
 */
class DoublankHost {

    /**
     * 装配入口：先拦三量为负，再按超上限 → 无原文 → 未标注的优先级收口，最后判非空。
     * 前序命中即返回，同一输入只落一类空态；文案键与动作键在此一次给定，界面不再就地拼键。
     */
    fun assemble(input: DoublankInput): DoublankResult {
        if (input.textLen < 0 || input.markCount < 0 || input.limit < 0) {
            return DoublankResult.Failed(CODE_NEGATIVE, KEY_NEGATIVE)
        }
        if (input.markCount > input.limit && input.limit > 0) {
            return DoublankResult.Ready(
                titleKey = KEY_OVER_TITLE,
                bodyKey = KEY_OVER_BODY,
                actionKey = KEY_ACTION_TRIM,
                kind = DoublankKind.OVER_LIMIT
            )
        }
        if (input.textLen == 0) {
            return DoublankResult.Ready(
                titleKey = KEY_NOTEXT_TITLE,
                bodyKey = KEY_NOTEXT_BODY,
                actionKey = KEY_ACTION_PASTE,
                kind = DoublankKind.NO_TEXT
            )
        }
        if (input.markCount == 0) {
            return DoublankResult.Ready(
                titleKey = KEY_NOMARK_TITLE,
                bodyKey = KEY_NOMARK_BODY,
                actionKey = KEY_ACTION_START,
                kind = DoublankKind.NO_MARK
            )
        }
        return DoublankResult.Empty(KEY_NOT_BLANK)
    }

    /** 插画不可用时的文字版：空态仍要显示，不允许白屏。 */
    fun textOnly(input: DoublankInput): DoublankResult {
        val full = assemble(input)
        return when (full) {
            is DoublankResult.Ready -> DoublankResult.Degraded(full.titleKey, full.bodyKey)
            else -> full
        }
    }

    /** 空态种类；非 Ready 一律 NONE，避免壳层误判。 */
    fun kindOf(result: DoublankResult): String = when (result) {
        is DoublankResult.Ready -> result.kind
        else -> DoublankKind.NONE
    }

    /** 建议动作键：按空态种类给下一步，界面上直接绑按钮。 */
    fun suggestion(input: DoublankInput): String = when {
        input.textLen <= 0 -> KEY_ACTION_PASTE
        input.limit > 0 && input.markCount > input.limit -> KEY_ACTION_TRIM
        input.markCount == 0 -> KEY_ACTION_START
        else -> KEY_ACTION_NONE
    }

    /** 距离上限还差几处标注，负数表示已超。 */
    fun remaining(input: DoublankInput): Int = input.limit - input.markCount

    companion object {
        const val CODE_NEGATIVE = 1
        const val KEY_NEGATIVE = "dou.blank.negative"
        const val KEY_NOT_BLANK = "dou.blank.not_blank"
        const val KEY_OVER_TITLE = "dou.blank.over_title"
        const val KEY_OVER_BODY = "dou.blank.over_body"
        const val KEY_NOTEXT_TITLE = "dou.blank.notext_title"
        const val KEY_NOTEXT_BODY = "dou.blank.notext_body"
        const val KEY_NOMARK_TITLE = "dou.blank.nomark_title"
        const val KEY_NOMARK_BODY = "dou.blank.nomark_body"
        const val KEY_ACTION_TRIM = "dou.blank.action_trim"
        const val KEY_ACTION_PASTE = "dou.blank.action_paste"
        const val KEY_ACTION_START = "dou.blank.action_start"
        const val KEY_ACTION_NONE = "dou.blank.action_none"
    }
}
