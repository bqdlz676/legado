package io.legado.app.core.bookidentity.match

import io.legado.app.core.bookidentity.norm.NormPair

/**
 * 批量候选打分：对目标与候选列表逐一评分，输出 topK 下标与分数。
 * 排序规则：分数降序，同分按下标升序，保证结果稳定可复现。
 */
object MatcherBatch {

    /**
     * topK 入口：k<=0 直接回空，避免无意义排序；返回原始下标，供上层回指记录。
     * others 元素为 (候选归一对象, 候选归一 ISBN?)，下标与入参列表一一对应。
     */
    fun topK(
        target: NormPair,
        targetIsbn: String?,
        others: List<Pair<NormPair, String?>>,
        k: Int
    ): List<Pair<Int, CandidateScore>> {
        if (k <= 0) return emptyList()
        val scored = others.mapIndexed { index, (pair, isbn) ->
            index to Matcher.score(target, pair, targetIsbn, isbn)
        }
        val comparator = compareByDescending<Pair<Int, CandidateScore>> { it.second.score }
            .thenBy { it.first }
        return scored.sortedWith(comparator).take(k)
    }
}
