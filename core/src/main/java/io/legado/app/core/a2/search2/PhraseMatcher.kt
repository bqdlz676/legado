package io.legado.app.core.a2.search2

/**
 * 短语命中摘要。
 *
 * @param found 任一字段文本包含完整短语
 * @param overlap 短语在字段文本中的命中字段数
 * @param bonus 计入总分的短语加成
 * @param verdict 摘要三态：短语空白按无加成 Assumed；其余回源打分口径
 */
data class PhraseDigest(
    val found: Boolean,
    val overlap: Int,
    val bonus: Double,
    val verdict: Search2Verdict,
)

/**
 * 短语加成支路：与单词命中分开折算，避免短语匹配被词次计数淹没。
 *
 * 为什么短语单独成件：单词命中看词次，短语看连续子串；两条口径的加成系数不同，拆件后
 * 调整短语权重不会牵动词次打分。
 */
object PhraseMatcher {

    /** 命中完整短语时的固定加成。 */
    private const val PHRASE_BONUS = 0.15

    /**
     * 计算短语加成分值；短语为空白时返 0，不参与打分。
     */
    fun bonus(texts: List<String>, phrase: String?): Double {
        if (phrase.isNullOrBlank()) {
            return 0.0
        }
        val overlap = texts.count { it.contains(phrase) }
        return if (overlap > 0) PHRASE_BONUS else 0.0
    }

    /**
     * 出短语命中摘要：命中字段数、加成与三态一并留痕，供统计层复核。
     */
    fun digest(texts: List<String>, phrase: String?): PhraseDigest {
        if (phrase.isNullOrBlank()) {
            return PhraseDigest(
                found = false,
                overlap = 0,
                bonus = 0.0,
                verdict = Search2Verdict.Assumed,
            )
        }
        val overlap = texts.count { it.contains(phrase) }
        val found = overlap > 0
        return PhraseDigest(
            found = found,
            overlap = overlap,
            bonus = if (found) PHRASE_BONUS else 0.0,
            verdict = Search2Verdict.Assumed,
        )
    }
}
