package io.legado.app.core.search.suggest.mix

/**
 * 多来源合并去重取前 N：同文本取分高者。
 *
 * 为什么同文本只留高分：历史、前缀、热词可能推出同一个词；上屏不能重复占行，高分代表
 * 更贴近当前输入，故压制低分同名项。同分保留先到者，再按分数降序 → 字典序升序出列，
 * 结果全序可复现。被压制条目数计入 deduped 留痕。limit ≤ 0 返回空表。
 */
object SuggestMix {

    /** 合并结果：裁剪后的建议项 + 去重压制条数。 */
    data class MixResult(
        val items: List<SuggestItem>,
        val deduped: Int,
    )

    /**
     * 合并多源候选并裁剪。
     *
     * @param items 各来源候选合集；顺序即先到先占的同分保留顺序
     * @param limit 最终条数上限；≤ 0 返回空表
     */
    fun mix(items: List<SuggestItem>, limit: Int): MixResult {
        if (limit <= 0) return MixResult(emptyList(), 0)

        val best = LinkedHashMap<String, SuggestItem>()
        var deduped = 0
        for (item in items) {
            val prev = best[item.text]
            if (prev == null) {
                best[item.text] = item
            } else {
                deduped++
                if (item.score > prev.score) best[item.text] = item
            }
        }

        val ordered = best.values
            .sortedWith(
                compareByDescending<SuggestItem> { it.score }
                    .thenBy { it.text },
            )
            .take(limit)
        return MixResult(ordered, deduped)
    }
}
