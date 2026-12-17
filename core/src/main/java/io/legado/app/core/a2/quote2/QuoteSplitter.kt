package io.legado.app.core.a2.quote2

/**
 * 摘句切分核心件：整段切句、超长摘句折行与空段兜底都在这里裁定。
 *
 * 为什么存在：摘句卡片按句读边界切段，切分口径必须由功能侧纯函数统一，避免各摘句
 * 入口按不同标点截断导致同一段落切出不同句长。本件不读排版状态、不持有视图引用，
 * 同一输入两次切分逐句一致。
 */
object QuoteSplitter {

    /** 切出的摘句（不可变纯数据）。 */
    data class QuoteSentence(
        val text: String,
        val index: Int,
        val wrapped: Boolean,
    )

    /** 切分回执三态。 */
    sealed interface SplitOutcome {

        /** 切分成功：句子表完整，未发生超长折行。 */
        data class Assumed(val sentences: List<QuoteSentence>) : SplitOutcome

        /** 有超长摘句被折行，回执带上折行片数与剩余句子表。 */
        data class Clamped(
            val sentences: List<QuoteSentence>,
            val wrappedCount: Int,
        ) : SplitOutcome

        /** 整段输入非法：返回空表兜底，不抛异常、不返 null。 */
        data class Invalid(
            val field: String,
            val rawValue: String,
            val fallback: List<QuoteSentence>,
        ) : SplitOutcome
    }

    /** 句读硬分隔符：遇它必断句；换行一并归入。 */
    private val SENTENCE_DELIMITERS = setOf('。', '！', '？', '!', '?', '；', ';', '\n')

    /**
     * 把整段文本切成摘句；超长句按字数上限折行，折行片标 wrapped。
     *
     * 纯函数：空白段落判 Invalid；maxChars 非正回落默认上限；发生折行时回执标 Clamped。
     */
    fun split(paragraph: String, maxChars: Int = DEFAULT_MAX_CHARS): SplitOutcome {
        if (paragraph.isBlank()) {
            return SplitOutcome.Invalid(
                field = "paragraph",
                rawValue = paragraph,
                fallback = emptyList(),
            )
        }
        val safeMax = if (maxChars <= 0) DEFAULT_MAX_CHARS else maxChars
        val clauses = mergeShortClauses(splitByClause(paragraph), safeMax)
        val sentences = mutableListOf<QuoteSentence>()
        var wrappedTotal = 0
        var index = 0
        for (clause in clauses) {
            if (clause.length <= safeMax) {
                sentences.add(QuoteSentence(text = clause, index = index++, wrapped = false))
                continue
            }
            val chunks = wrapLong(clause, safeMax)
            for (chunk in chunks) {
                sentences.add(QuoteSentence(text = chunk, index = index++, wrapped = true))
                wrappedTotal += 1
            }
        }
        return if (wrappedTotal > 0) {
            SplitOutcome.Clamped(sentences = sentences, wrappedCount = wrappedTotal)
        } else {
            SplitOutcome.Assumed(sentences = sentences)
        }
    }

    /**
     * 超长文本按字数上限折成若干片；上限非正时整段作为一片返回，不做除零。
     */
    fun wrapLong(text: String, maxChars: Int): List<String> {
        if (text.isEmpty()) return emptyList()
        if (maxChars <= 0) return listOf(text)
        val chunks = mutableListOf<String>()
        var rest = text
        while (rest.length > maxChars) {
            chunks.add(rest.substring(0, maxChars))
            rest = rest.substring(maxChars)
        }
        if (rest.isNotEmpty()) chunks.add(rest)
        return chunks
    }

    /** 摘句长度是否在上限内；上限非正按不可超长处理。 */
    fun fitsWithin(text: String, maxChars: Int): Boolean {
        if (maxChars <= 0) return false
        return text.length <= maxChars
    }

    /** 统计一批摘句中的折行片数；空表返回 0。 */
    fun countWrapped(sentences: List<QuoteSentence>): Int {
        if (sentences.isEmpty()) return 0
        return sentences.count { it.wrapped }
    }

    /** 默认摘句字数上限：超过它的长句进入折行口径。规格未给数字，按卡片起手兜底。 */
    const val DEFAULT_MAX_CHARS: Int = 40

    /** 极短句合并阈值：句长小于该值的相邻小句，合并后不超上限则并为一句。 */
    private const val SHORT_MERGE_THRESHOLD = 6

    /** 相邻极短句合并：当前小句短于阈值且与下一句合并后不超上限时并为一句；末句无后继原样保留。 */
    private fun mergeShortClauses(clauses: List<String>, safeMax: Int): List<String> {
        if (clauses.size <= 1) return clauses
        val merged = mutableListOf<String>()
        var i = 0
        while (i < clauses.size) {
            val current = clauses[i]
            val next = clauses.getOrNull(i + 1)
            if (next != null && current.length < SHORT_MERGE_THRESHOLD &&
                current.length + next.length <= safeMax
            ) {
                merged += current + next
                i += 2
            } else {
                merged += current
                i += 1
            }
        }
        return merged
    }

    /** 按句读硬分隔切成小句；分隔符留在前一小句尾，不另起空句。 */
    private fun splitByClause(text: String): List<String> {
        val clauses = mutableListOf<String>()
        val buffer = StringBuilder()
        for (ch in text) {
            buffer.append(ch)
            if (ch in SENTENCE_DELIMITERS) {
                clauses.add(buffer.toString())
                buffer.clear()
            }
        }
        if (buffer.isNotEmpty()) clauses.add(buffer.toString())
        return clauses
    }
}
