package io.legado.app.core.a2.search2

/**
 * 检索打分域三态判定。
 *
 * 为什么独立成 sealed：每条打分都要区分「原值采用」「得分夹取到区间」「非法输入兜底」，
 * 上层按分支处理而不是靠布尔标志拼三态；封成 sealed 后穷举编译期可查。
 */
sealed interface Search2Verdict {

    /** 命中计数与权重折算后原值采用。 */
    object Assumed : Search2Verdict

    /** 得分越界被夹到 [0, 上限] 边界。 */
    object Clamped : Search2Verdict

    /** 输入非法（空白词、负权重、空文档标识等），结果走兜底空集，口径不可信。 */
    object Invalid : Search2Verdict
}

/**
 * 可被检索的文档：字段名到字段文本。
 *
 * @param docId 文档标识，不得为空白
 * @param fields 字段表（标题、正文等），键与权重表对应
 */
data class ScoredDoc(
    val docId: String,
    val fields: Map<String, String>,
)

/**
 * 单条命中文档打分结果。
 *
 * @param docId 文档标识
 * @param score 折算后得分（夹到 [0, SCORE_CAP]）
 * @param matchedTerms 命中的去重查询词
 * @param fieldHits 各字段命中词次计数
 * @param verdict 本条三态判定
 */
data class ScoreHit(
    val docId: String,
    val score: Double,
    val matchedTerms: List<String>,
    val fieldHits: Map<String, Int>,
    val verdict: Search2Verdict,
)

/**
 * 一次查询的显式结果集。
 *
 * 为什么无命中返空表而不是 null：调用方对结果集做遍历时不必先判空；空集是一等结果态，
 * 与非法兜底（[Search2Verdict.Invalid]）分开标记。
 *
 * @param hits 命中文档（按得分降序）
 * @param totalDocs 参与查询的文档总数
 * @param hitCount 命中条数，与 hits 长度一致
 * @param verdict 整次查询三态判定
 */
data class SearchResult(
    val hits: List<ScoreHit>,
    val totalDocs: Int,
    val hitCount: Int,
    val verdict: Search2Verdict,
)

/**
 * 查询打分器：分词命中计数、字段权重折算、短语加成汇总。
 *
 * 为什么权重只乘命中字段：未命中字段不产生词次，乘权重只会把零抬成非零；分子按字段
 * 命中词次累加，缺省权重取 1.0，保证未登记字段仍有基础分。
 */
object QueryScorer {

    /** 得分上界：超出部分夹取，避免单文档词次堆叠把分数顶到不可比。 */
    private const val SCORE_CAP = 1.0

    /** 未登记字段的缺省权重。 */
    private const val DEFAULT_WEIGHT = 1.0

    /**
     * 对一批文档按查询词打分。
     *
     * @param queryTerms 查询分词序列；空白词判非法
     * @param docs 待检索文档
     * @param fieldWeights 字段权重表；负值或 NaN 判非法
     * @param phrase 可选短语；非空时对包含短语的文档给加成
     */
    fun score(
        queryTerms: List<String>,
        docs: List<ScoredDoc>,
        fieldWeights: Map<String, Double>,
        phrase: String?,
    ): SearchResult {
        val invalid = queryTerms.any { it.isBlank() } ||
            fieldWeights.values.any { it.isNaN() || it < 0.0 } ||
            docs.any { it.docId.isBlank() }

        if (invalid) {
            return SearchResult(
                hits = emptyList(),
                totalDocs = docs.size,
                hitCount = 0,
                verdict = Search2Verdict.Invalid,
            )
        }

        val terms = queryTerms.filter { it.isNotBlank() }
        if (terms.isEmpty()) {
            return SearchResult(
                hits = emptyList(),
                totalDocs = docs.size,
                hitCount = 0,
                verdict = Search2Verdict.Assumed,
            )
        }

        val hits = mutableListOf<ScoreHit>()
        for (doc in docs) {
            val fieldHits = mutableMapOf<String, Int>()
            val matched = mutableListOf<String>()
            var rawScore = 0.0

            for ((field, text) in doc.fields) {
                val weight = fieldWeights[field] ?: DEFAULT_WEIGHT
                var count = 0
                for (term in terms) {
                    val occ = occurrences(text, term)
                    if (occ > 0) {
                        count += occ
                        if (term !in matched) {
                            matched += term
                        }
                    }
                }
                if (count > 0) {
                    fieldHits[field] = count
                    rawScore += count * weight
                }
            }

            val phraseBonus = PhraseMatcher.bonus(doc.fields.values.toList(), phrase)
            rawScore += phraseBonus

            if (fieldHits.isEmpty() && phraseBonus <= 0.0) {
                continue
            }

            var clamped = false
            var score = rawScore
            if (score < 0.0) {
                score = 0.0
                clamped = true
            }
            if (score > SCORE_CAP) {
                score = SCORE_CAP
                clamped = true
            }
            val verdict = if (clamped) Search2Verdict.Clamped else Search2Verdict.Assumed
            hits += ScoreHit(
                docId = doc.docId,
                score = score,
                matchedTerms = matched,
                fieldHits = fieldHits,
                verdict = verdict,
            )
        }

        hits.sortByDescending { it.score }
        return SearchResult(
            hits = hits,
            totalDocs = docs.size,
            hitCount = hits.size,
            verdict = Search2Verdict.Assumed,
        )
    }

    /** 统计 [term] 在 [text] 中的非重叠出现次数；空词项返回 0。口径同 search/query/Scorer.occurrences。 */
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
