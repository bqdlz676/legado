package io.legado.app.core.notes.tag.filter

import io.legado.app.core.notes.tag.model.TagSet

/**
 * 一批笔记的折叠结果：命中集合与缺标记集合分账。
 *
 * @property hits 求值为真的笔记键；假态不进这里。
 * @property missing 求值为缺标记的笔记键；缺不当假，单列出来供上层补标签或放宽筛选。
 */
data class FoldResult(
    val hits: List<String>,
    val missing: List<String>,
) {

    /** 两条账都为空：输入空或全假。 */
    val isEmpty: Boolean get() = hits.isEmpty() && missing.isEmpty()
}

/**
 * 对一批笔记求值并折叠：逐条跑 [FilterEval]，真进命中、缺进缺标记，假两边都不进。
 *
 * 〔键口径〕笔记键由上层给稳定串（章:起:止:摘录），本层只透传，不拆键。
 */
object FilterFold {

    fun fold(records: List<Pair<String, TagSet>>, expr: FilterExpr): FoldResult {
        val hits = mutableListOf<String>()
        val missing = mutableListOf<String>()
        records.forEach { (key, tags) ->
            when (FilterEval.eval(expr, tags).state) {
                TriState.TRUE -> hits.add(key)
                TriState.UNKNOWN -> missing.add(key)
                TriState.FALSE -> Unit
            }
        }
        return FoldResult(hits = hits.toList(), missing = missing.toList())
    }
}
