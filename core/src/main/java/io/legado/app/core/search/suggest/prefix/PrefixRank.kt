package io.legado.app.core.search.suggest.prefix

/**
 * 前缀命中候选取前 N：先按历史次数，再按字典序。
 *
 * 为什么次数优先：同前缀下用户更可能补全自己常搜的词；次数相同（新词 / 无历史词）用字典序
 * 补全序，避免并列结果随树遍历顺序漂移。limit ≤ 0 返回空表，不抛异常。
 */
object PrefixRank {

    /**
     * 带历史次数的前缀候选。
     *
     * @param text 命中词面
     * @param hits 历史命中次数；无历史记录记 0
     */
    data class WordHit(
        val text: String,
        val hits: Int,
    )

    /**
     * 候选排序裁剪：次数降序 → 字典序升序，取前 limit 条。
     */
    fun rank(candidates: List<WordHit>, limit: Int): List<WordHit> {
        if (limit <= 0) return emptyList()
        return candidates
            .sortedWith(
                compareByDescending<WordHit> { it.hits }
                    .thenBy { it.text },
            )
            .take(limit)
    }

    /**
     * 从树取前缀命中，挂历史次数后排序裁剪；历史表缺记次数按 0。
     */
    fun suggest(
        tree: PrefixTree,
        prefix: String,
        history: Map<String, Int>,
        limit: Int,
    ): List<WordHit> {
        val hits = tree.startsWith(prefix).map { WordHit(it, history[it] ?: 0) }
        return rank(hits, limit)
    }
}
