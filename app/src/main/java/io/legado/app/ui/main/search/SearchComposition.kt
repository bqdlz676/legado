package io.legado.app.ui.main.search

/**
 * 落文 · 组词态与自动检索的闸门（N-067）
 *
 * 为什么需要它：输入即查走 300ms 去抖（[SearchDebounce]），但中文拼音 / 手写候选在**未上屏**时
 * `BasicTextField` 的 `onValueChange` 已经带着候选字母（`s` → `sh` → `shi`）回调；若只看时间去抖，
 * 用户每次停顿都会被当成一次真检索，把「shi」这种半成品词打进全源，白跑一轮网络、还写脏最近列表。
 *
 * 判据边界：
 * - 组词中（composing=true）一律不自动检索，但**不阻断**用户手动按 IME Search / 回车提交——手动是明确意图。
 * - 组词结束（composing 由 true 变 false）后必须重新起算去抖窗口：组词期间累计的时间不能算作「已经停手 300ms」，
 *   否则松开候选的一瞬间就发请求，等同于没去抖。
 * - 组词结束但文本为空（用户取消了候选）时同样不发，交给 [SearchDebounce] 的空词判定。
 */
object SearchComposition {

    /**
     * 是否允许这一次自动检索触发。
     *
     * @param composing 当前输入法是否处于组词 / 候选态（未上屏）。
     * @param typed 输入框当前全文（含候选字母）。
     * @param lastAutoQuery 上一次自动检索实际发出的归一化词（空串表示没有历史）。
     * @param elapsedMs 距上一次自动检索的毫秒数；组词刚结束时调用方应传 0 以强制重新起算。
     */
    fun shouldAutoSearch(
        composing: Boolean,
        typed: String,
        lastAutoQuery: String,
        elapsedMs: Long,
    ): Boolean {
        if (composing) return false
        return SearchDebounce.shouldFire(typed, lastAutoQuery, elapsedMs)
    }

    /**
     * 组词态切换后的计时基准：进入组词 → 记 -1 表示「窗口作废」，退出组词由调用方把 lastAutoAt 重置为当前时刻。
     *
     * 返回 true 表示调用方必须把 `lastAutoAt` 置为 now（重新起算），false 表示沿用原值。
     */
    fun restartWindowOnCompositionEnd(wasComposing: Boolean, nowComposing: Boolean): Boolean =
        wasComposing && !nowComposing
}
