package io.legado.app.core.a2.inverted2

/** 一篇文档的分词结果。 */
data class DocTerms(val docId: String, val terms: List<String>)

/** 倒排表条目：文档标识 + 词频。 */
data class PostingEntry(val docId: String, val freq: Int)

/**
 * 倒排表构建结果快照。
 *
 * @param postings 词 → 文档条目列表；保留首次出现次序
 * @param dupCount 同词同文档重复出现被合并词频的次数
 * @param invalidCount 空词 / 空文档标识被判 invalid 跳过的次数
 * @param docCount 纳入构建的文档数
 */
data class BuildResult(
    val postings: Map<String, List<PostingEntry>>,
    val dupCount: Int,
    val invalidCount: Int,
    val docCount: Int,
)

/**
 * 倒排表构建器：词 → 文档列表，同词同文档重复出现合并词频。
 *
 * 为什么用 LinkedHashMap 保序：倒排表按首次出现次序排列，下游求交求并时指针
 * 归并不必额外排序，次序稳定也便于快照对账。
 */
object PostingBuilder {

    /**
     * 由一批文档分词结果构建倒排表。
     *
     * 空词（空白串）判 invalid 跳过；空文档标识整篇跳过并计入 invalid。
     */
    fun build(documents: List<DocTerms>): BuildResult {
        val postings = LinkedHashMap<String, MutableList<PostingEntry>>()
        var dupCount = 0
        var invalidCount = 0
        var docCount = 0
        for (doc in documents) {
            if (doc.docId.isBlank()) {
                invalidCount += 1
                continue
            }
            docCount += 1
            for (term in doc.terms) {
                if (term.isBlank()) {
                    invalidCount += 1
                    continue
                }
                val list = postings.getOrPut(term) { mutableListOf() }
                val existing = list.firstOrNull { it.docId == doc.docId }
                if (existing != null) {
                    val idx = list.indexOf(existing)
                    list[idx] = existing.copy(freq = existing.freq + 1)
                    dupCount += 1
                } else {
                    list.add(PostingEntry(docId = doc.docId, freq = 1))
                }
            }
        }
        return BuildResult(
            postings = postings,
            dupCount = dupCount,
            invalidCount = invalidCount,
            docCount = docCount,
        )
    }
}
