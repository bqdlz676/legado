package io.legado.app.core.search.orchestra.view

/** 空结果封闭态原因；上层按态分支，不允许把空态读成「空列表裸奔」。 */
enum class EmptyReason {
    /** 查询串为空 / 纯空白，未切出可检索词。 */
    EMPTY_QUERY,

    /** 有候选但全部未命中。 */
    NO_MATCH,

    /** 召回源不可用（断网 / 源超时），结果暂缺。 */
    SOURCE_DOWN,
}

/**
 * 空结果封闭态（不可变）：原因 + 建议词 + 是否可重试。建议词恒非空——真没有可推荐词时
 * 给兜底建议，禁止只回一个空列表。
 *
 * @param query 原始查询串；空查询态为 ""
 * @param reason 封闭原因枚举
 * @param suggestions 建议词 / 建议操作；已去重、已剔除与原查询相同项，条数 ≤ 上限
 * @param retryable 该态是否允许上层重试（空查询不可重试，源暂缺可重试）
 */
data class EmptyState(
    val query: String,
    val reason: EmptyReason,
    val suggestions: List<String>,
    val retryable: Boolean,
)

/**
 * 空态构造与建议词编排（纯函数）。
 *
 * 〔建议词口径〕历史词优先，其次热门词；剔除空白项与和原查询完全相同的项；保序去重；
 * 超过上限截断；两路都空时给兜底建议词，保证 [EmptyState.suggestions] 永不裸奔。
 *
 * 〔边界〕纯函数同参同果；不读时钟 / IO / 网络 / 随机；不改写入参。
 */
object HitEmpty {

    /** 默认建议词条数上限。兜底：结果页一行可放下 3–5 个建议，取 5。 */
    const val DEFAULT_SUGGESTION_LIMIT: Int = 5

    /** 两路建议都为空时的兜底建议（操作型建议，不是具体词）。 */
    private val FALLBACK: List<String> = listOf("更换检索词", "减少关键字数", "核对书名用字")

    /** 有候选但未命中：可重试，建议词由历史 / 热门编排。 */
    fun noMatch(query: String, history: List<String>, popular: List<String>): EmptyState =
        EmptyState(
            query = query.trim(),
            reason = EmptyReason.NO_MATCH,
            suggestions = suggest(query, history, popular),
            retryable = true,
        )

    /** 空查询态：不可重试，给操作型兜底建议。 */
    fun emptyQuery(): EmptyState =
        EmptyState(
            query = "",
            reason = EmptyReason.EMPTY_QUERY,
            suggestions = FALLBACK,
            retryable = false,
        )

    /** 召回源暂缺：可重试，建议词沿用历史 / 热门。 */
    fun sourceDown(query: String, history: List<String>, popular: List<String>): EmptyState =
        EmptyState(
            query = query.trim(),
            reason = EmptyReason.SOURCE_DOWN,
            suggestions = suggest(query, history, popular),
            retryable = true,
        )

    /**
     * 编排建议词：历史优先 → 热门补位；去重保序；剔除与原查询相同项；超上限截断；
     * 全空时回 [FALLBACK]。
     */
    fun suggest(
        query: String,
        history: List<String>,
        popular: List<String>,
        limit: Int = DEFAULT_SUGGESTION_LIMIT,
    ): List<String> {
        val cap = if (limit <= 0) DEFAULT_SUGGESTION_LIMIT else limit
        val q = query.trim()
        val seen = LinkedHashSet<String>()
        for (term in history + popular) {
            val t = term.trim()
            if (t.isEmpty() || t == q) continue
            seen += t
            if (seen.size == cap) break
        }
        val out = seen.toList()
        return if (out.isEmpty()) FALLBACK.take(cap) else out
    }
}
