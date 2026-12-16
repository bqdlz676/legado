package io.legado.app.core.text.layout.search

/**
 * 查询解析：切词、停用词剔除、异体归一与条数闸。
 *
 * 〔为什么独立成件〕检索链路最上游：切词口径一变，下游打分、片段、融合全部漂移；
 * 故把归一与切词收口在本件，返回纯数据结果，不持有状态。
 */

/** 异体归一表：仅表内 20 对异体字归并；表外繁简不转换，避免整张简繁表的维护成本。 */
private val VARIANT_NORMALIZE: Map<Char, Char> = mapOf(
    '裏' to '里', '裡' to '里', '麼' to '么', '為' to '为', '於' to '于',
    '併' to '并', '俻' to '备', '僉' to '佥', '兪' to '俞', '児' to '儿',
    '刪' to '删', '呑' to '吞', '啓' to '启', '帳' to '账', '徧' to '遍',
    '牀' to '床', '筍' to '笋', '脩' to '修', '歿' to '没', '髮' to '发',
)

/** 30 个常见虚词：检索无区分度，切词后直接剔除。 */
private val STOP_WORDS: Set<String> = setOf(
    "的", "了", "是", "在", "我", "你", "他", "她", "它", "们",
    "也", "都", "就", "还", "又", "把", "被", "让", "向", "从",
    "与", "和", "或", "而", "之", "其", "以", "及", "于", "这",
)

/** 词数上限：超出后命中面爆炸、排序失去区分度，只取前 8。 */
private const val MAX_TERMS = 8

private fun isCjk(ch: Char): Boolean = ch.code in 0x4E00..0x9FFF

/** 归一单字：先查异体表；表外原样返回，不做繁简转换。 */
private fun normalizeChar(ch: Char): Char = VARIANT_NORMALIZE[ch] ?: ch

/** 解析结果：归一后的词表 + 两条闸位标记。 */
data class QueryResult(
    val terms: List<String>,
    val emptyQuery: Boolean,
    val tooManyTerms: Boolean,
) {
    companion object {
        /** 空查询基线：词表为空，标 `emptyQuery`。 */
        val Empty = QueryResult(terms = emptyList(), emptyQuery = true, tooManyTerms = false)
    }
}

object Query {

    fun parse(text: String): QueryResult {
        val normalized = text.map(::normalizeChar).joinToString("")
        if (normalized.isBlank()) return QueryResult.Empty

        val kept = tokenize(normalized)
            .filter { it.isNotEmpty() && it !in STOP_WORDS }
        val distinct = LinkedHashSet(kept).toList()
        if (distinct.isEmpty()) return QueryResult.Empty

        val tooMany = distinct.size > MAX_TERMS
        val terms = if (tooMany) distinct.take(MAX_TERMS) else distinct
        return QueryResult(terms = terms, emptyQuery = false, tooManyTerms = tooMany)
    }

    private fun tokenize(text: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                isCjk(c) -> {
                    var j = i
                    while (j < n && isCjk(text[j])) j++
                    out += cjkBigrams(text.substring(i, j))
                    i = j
                }
                c.isLetterOrDigit() -> {
                    var j = i
                    while (j < n && text[j].isLetterOrDigit()) j++
                    out += text.substring(i, j).lowercase()
                    i = j
                }
                else -> i++ // 空白与标点为分隔符，直接跳过即完成去标点归一
            }
        }
        return out
    }

    /** 中文滑窗：长度 ≥2 出相邻二字词；单字无法配对，兜底出单字。 */
    private fun cjkBigrams(run: String): List<String> {
        if (run.length == 1) return listOf(run)
        val out = mutableListOf<String>()
        for (k in 0 until run.length - 1) out += run.substring(k, k + 2)
        return out
    }
}
