package io.legado.app.core.i18n.fallback

/**
 * 回退链逐级取值件：按 [LocaleFallbackChain.FallbackChain] 顺序在候选语言表里探测首个非空文案。
 *
 * 为什么独立成件：链生成与取值解耦，本件只负责「按链查表 + 记录命中级别」；
 * 纯 JVM 纯函数，候选表不可变入参，不抛异常。空文案视同未命中，继续下一级。
 *
 * 口径：语言键比对与链生成同口径（trim / 小写 / 下划线归一）；命中记录标签与链内级别；
 * 全链未中落 [LookupResult.Miss]，带回已尝试链路供上层留痕。
 */
object ChainLookup {

    /** 命中回执：[value] 非空文案；[matchedTag] 实际命中的候选语言标签；[level] 链内级别（0 起）。 */
    data class Hit(
        val value: String,
        val matchedTag: String,
        val level: Int,
    )

    /** 逐级取值结论：Resolved 命中；Miss 全链未中（含空表），不补默认文案。 */
    sealed interface LookupResult {

        /** 命中态：[hit] 携带命中级别与文案。 */
        data class Resolved(val hit: Hit) : LookupResult

        /** 未命中态：[attempted] 已按序尝试的标签；[reason] 未中留痕。 */
        data class Miss(val attempted: List<String>, val reason: String) : LookupResult
    }

    /** 候选语言键归一：与链生成同口径，避免大小写 / 分隔符差异误判未命中。 */
    private fun normalizeLanguageKey(language: String): String =
        language.trim().lowercase().replace('_', '-')

    /**
     * 取值入口：[chain] 有序回退链；[table] 候选语言 → 文案。
     * 表为空 / 全链均空文案落 [LookupResult.Miss]，键名兜底交 [MissingKeyFallback] 件。
     */
    fun lookup(chain: LocaleFallbackChain.FallbackChain, table: Map<String, String>): LookupResult {
        if (table.isEmpty()) {
            return LookupResult.Miss(chain.ordered, "候选语言表为空，无可选文案")
        }
        chain.ordered.forEachIndexed { index, tag ->
            val matched = table.entries.firstOrNull { normalizeLanguageKey(it.key) == tag }
            val value = matched?.value
            if (value != null && value.isNotEmpty()) {
                return LookupResult.Resolved(Hit(value = value, matchedTag = tag, level = index))
            }
        }
        return LookupResult.Miss(
            attempted = chain.ordered,
            reason = "链路 ${chain.ordered} 逐级均未命中非空文案",
        )
    }
}
