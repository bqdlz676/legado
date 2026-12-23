package io.legado.app.core.search.query

import io.legado.app.core.search.index.SearchDoc
import io.legado.app.core.search.index.Tokenizer

/**
 * 相关度打分纯函数：不读索引、不持有可变状态，同一文档同一词项两次打分一致。
 *
 * 〔打分构成〕
 * 1. **词频**：词项在正文中的出现次数 × [FREQ_WEIGHT]；出现越多越相关。
 * 2. **标题 / 元数据加权**：词项命中归属元数据（bookId、docId）× [META_WEIGHT]。
 *    当前 [SearchDoc] 没有独立标题字段，元数据位先承担「标题加权」语义；后续若引入
 *    title 字段，只改本件的元数据拼接，不改调用方。
 * 3. **短语命中加成**：词项作为连续子串在正文出现，额外加 [PHRASE_BONUS]。
 *
 * 〔为什么短语命中单独加权〕二字滑窗 + 单字兜底召回很宽，单字 / 散字命中噪声大；而
 * 用户给的词能在正文里连续相邻出现，说明真的碰上了固定说法，相关度应明显高于散字
 * 拼凑。因此短语命中不走词频线性叠加，单独给一档加成，把宽召回里的稳命中顶到前面。
 */
object Scorer {

    /** 词频基础权重：每次出现计一分。 */
    private const val FREQ_WEIGHT: Float = 1f

    /** 元数据（标题位）命中权重：命中即加，高于普通词频一次。 */
    private const val META_WEIGHT: Float = 2f

    /** 短语连续命中加成：每个连续出现的词项加一档。 */
    private const val PHRASE_BONUS: Float = 1.5f

    /**
     * 计算单篇文档对 [terms] 的相关度分数；词表为空返回 0f，不除零、不产生 NaN。
     */
    fun score(doc: SearchDoc, terms: List<String>): Float {
        if (terms.isEmpty()) return 0f
        val body = Tokenizer.normalize(doc.text)
        val meta = Tokenizer.normalize(doc.bookId + " " + doc.id)
        var score = 0f
        for (term in terms) {
            if (term.isEmpty()) continue
            score += FREQ_WEIGHT * occurrences(body, term)
            if (meta.contains(term)) score += META_WEIGHT
            if (body.contains(term)) score += PHRASE_BONUS
        }
        return score
    }

    /**
     * 排名：分数降序；同分按 docId 升序保证确定结果。只回文档本身，分数不外露给上层
     * 展示层。
     */
    fun rank(scored: List<Pair<SearchDoc, Float>>): List<SearchDoc> =
        scored.sortedWith(
            compareByDescending<Pair<SearchDoc, Float>> { it.second }
                .thenBy { it.first.id },
        ).map { it.first }

    /** 统计 [term] 在 [text] 中的非重叠出现次数；空词项返回 0。 */
    private fun occurrences(text: String, term: String): Int {
        if (term.isEmpty()) return 0
        var count = 0
        var idx = text.indexOf(term)
        while (idx >= 0) {
            count++
            idx = text.indexOf(term, idx + term.length)
        }
        return count
    }
}
