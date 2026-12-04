package io.legado.app.core.a2.searchidx2

/**
 * 单字倒排表项：一个字（term）在文档中的出现位置序列。
 *
 * @param term 字键；单字索引不做分词，键即字符本身
 * @param positions 字符下标序列，按出现先后递增；截断后只保留前 [maxPosting] 个
 * @param truncated 该字位置数超过上限被截断；true 时 positions 非完整出现集合
 */
data class TermPosting(
    val term: String,
    val positions: List<Int>,
    val truncated: Boolean,
)

/** 单文档建表结论：有内容与空文本互斥；空文本显式标 EmptyInput，不出空壳倒排表。 */
sealed interface DocBuildResult {

    /**
     * 非空文档建表结果。
     *
     * @param postings 各字倒排列表；已按字键归并
     * @param truncated 是否存在任一字的位置列表被上限截断
     * @param emptyInput 是否输入为空白；Built 口径下恒为 false，供统计统一取字段
     */
    data class Built(
        val postings: List<TermPosting>,
        val truncated: Boolean,
        val emptyInput: Boolean,
    ) : DocBuildResult

    /** 输入空白：没有可索引字符，整文档标 emptyInput 跳过。 */
    data object EmptyInput : DocBuildResult
}

/**
 * 单字倒排索引构建器：字 → 位置列表。
 *
 * 字符口径：空白字符（空格、制表、换行等）不入索引——它们没有检索区分度，入表只会
 * 膨胀位置列表；其余字符（含标点）原样入表，是否剔除标点归上层词法策略，本层不猜。
 *
 * 截断口径：某字位置数超过上限时只保留先出现的 [maxPosting] 个并标 truncated。
 * 为什么保先出现而不是采样打散：先出现位置在阅读顺序上最稳定，回源锚点可复现；
 * 采样会让同一文档两次建表位置不同，对账无法复现。
 */
object InvertedIndex {

    /**
     * 构建单文档倒排表。
     *
     * @param text 原文；空白（含纯空白）判 emptyInput
     * @param maxPosting 单字位置上限；小于 1 视为未设上限，避免合法索引被上限清空
     */
    fun buildDocument(text: String, maxPosting: Int): DocBuildResult {
        if (text.isBlank()) {
            return DocBuildResult.EmptyInput
        }
        val limit = if (maxPosting < 1) Int.MAX_VALUE else maxPosting
        val byTerm: MutableMap<String, MutableList<Int>> = linkedMapOf()

        text.forEachIndexed { index, ch ->
            if (ch.isWhitespace()) return@forEachIndexed
            val key = ch.toString()
            byTerm.getOrPut(key) { mutableListOf() }.add(index)
        }

        var anyTruncated = false
        val postings = byTerm.map { (term, raw) ->
            val truncated = raw.size > limit
            val kept = if (truncated) raw.take(limit) else raw
            if (truncated) anyTruncated = true
            TermPosting(term = term, positions = kept, truncated = truncated)
        }

        return DocBuildResult.Built(
            postings = postings,
            truncated = anyTruncated,
            emptyInput = false,
        )
    }

    /**
     * 批量建表：逐文档独立构建，文档之间不合并位置（位置下标只在单文档内有意义）。
     */
    fun buildAll(documents: List<String>, maxPosting: Int): List<DocBuildResult> =
        documents.map { buildDocument(it, maxPosting) }
}
