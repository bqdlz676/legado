package io.legado.app.core.bookidentity.match

import io.legado.app.core.bookidentity.norm.NormPair

/**
 * 同名书相似度打分：各命中项加权累加，总分夹紧到 [0f, 1f]。
 * 权重为业务经验值：ISBN 最硬，书名其次，作者再次。
 */
object Matcher {

    private const val ISBN_BONUS = 0.6f          // ISBN 完全相同可直接判同书
    private const val TITLE_EXACT_BONUS = 0.35f  // 书名规范串完全相同
    private const val TITLE_CONTAINS_BONUS = 0.2f // 书名互相包含（长短版/副标题差异）
    private const val AUTHOR_BONUS = 0.2f        // 作者规范串相同

    /** ISBN 比较：两端都非空且归一后相等才算命中；任一缺失不加分。 */
    private fun isbnHit(isbnA: String?, isbnB: String?): Boolean {
        if (isbnA.isNullOrBlank() || isbnB.isNullOrBlank()) return false
        return isbnA == isbnB
    }

    /** 标题命中：先判完全相等，否则判互相包含；空串不参与包含判定，避免空串兜底误判。 */
    private fun titleHits(a: NormPair, b: NormPair): Pair<Boolean, Boolean> {
        if (a.title.isEmpty() || b.title.isEmpty()) return false to false
        if (a.title == b.title) return true to false
        val contains = a.title.contains(b.title) || b.title.contains(a.title)
        return false to contains
    }

    /**
     * 打分入口：a/b 为归一后的书名作者对，isbnA/isbnB 为归一后 ISBN（可空）。
     * 返回总分与三项命中布尔位；总分超出 1f 时夹紧，防止多证据叠加越界。
     */
    fun score(a: NormPair, b: NormPair, isbnA: String?, isbnB: String?): CandidateScore {
        val isbnHit = isbnHit(isbnA, isbnB)
        val (exact, contains) = titleHits(a, b)
        val authorHit = a.author.isNotEmpty() && a.author == b.author

        var total = 0f
        if (isbnHit) total += ISBN_BONUS
        if (exact) total += TITLE_EXACT_BONUS
        if (contains) total += TITLE_CONTAINS_BONUS
        if (authorHit) total += AUTHOR_BONUS

        return CandidateScore(
            score = total.coerceIn(0f, 1f),
            titleHit = exact || contains,
            authorHit = authorHit,
            isbnHit = isbnHit
        )
    }
}
