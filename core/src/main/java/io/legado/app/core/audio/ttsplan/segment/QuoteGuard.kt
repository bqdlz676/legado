package io.legado.app.core.audio.ttsplan.segment

/**
 * 引号配对状态机（纯 JVM）：判断当前扫描位置是否落在成对引号内部。
 *
 * 为什么存在：句末标点在引号内（人物对话、引语）不能断句，否则把一句话劈成两截
 * 播报；分段器每扫一个字符先问本件「现在在不在引号里」，在引号内则忽略断句机会。
 *
 * 〔划界〕本件只维护开闭深度与当前开引号类型，不做文本切分；不依赖任何平台类型。
 */
object QuoteGuard {

    /** 开引号字符表；右值为配对的闭引号。 */
    private val OPENERS: Map<Char, Char> = mapOf(
        '「' to '」',
        '『' to '』',
        '“' to '”',
        '"' to '"',
    )

    /** 闭引号反查表：闭引号 → 应配对的开引号。 */
    private val CLOSERS: Map<Char, Char> =
        OPENERS.entries.associate { (open, close) -> close to open }

    /** 扫描态：depth 为嵌套层数；openChar 为当前最外层开引号（depth=0 时为 null）。 */
    data class State(
        val depth: Int = 0,
        val openChar: Char? = null,
    ) {
        /** 是否处于引号内部；depth>0 即内部，断句机会一律忽略。 */
        val inside: Boolean get() = depth > 0
    }

    /** 喂入下一个字符，返回更新后的状态；纯函数，不改动入参状态。 */
    fun apply(state: State, ch: Char): State {
        OPENERS[ch]?.let { _ ->
            // 为什么：直双引号 " 自开自闭，遇到时在开 / 合之间翻转，不叠加深度。
            if (ch == '"') {
                return if (state.inside) State() else State(depth = 1, openChar = ch)
            }
            return State(depth = state.depth + 1, openChar = ch)
        }
        if (CLOSERS[ch] != null) {
            // 为什么：闭引号必须与当前开引号配对才收口；错配（先闭后开）忽略，防止深度倒挂成负。
            val expected = OPENERS[state.openChar]
            if (state.inside && expected == ch) {
                val nextDepth = state.depth - 1
                return if (nextDepth <= 0) State() else State(nextDepth, state.openChar)
            }
        }
        return state
    }
}
