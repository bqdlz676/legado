package io.legado.app.core.search.index

/**
 * 纯内存倒排表：词项 → 命中文档 id 集合（纯 JVM，无 IO、无协程、无平台类型）。
 *
 * 〔内部结构〕`MutableMap<String, MutableSet<String>>`：键是归一化后的词项（见
 * [Tokenizer.normalize]），值是持有该词项的文档 id 集合。键归一化后才入表，查询侧
 * 用同一口径归一化，避免全半角、大小写不一致造成漏召回。
 *
 * 〔排序口径〕[postings] 返回的 docId 列表按字典序升序。召回层要的是确定结果：同一
 * 索引状态两次查询必须逐元素一致，交集 / 并集 / 补集再叠在有序列表上才不会随集合遍历
 * 顺序抖动。
 *
 * 〔变更口径〕[add] 重复索引同一 docId 幂等（集合去重）；[remove] 摘除文档后清空
 * 无词项残留的空 postings 集合，避免词典随删除无限膨胀。
 */
class InvertedIndex {

    /** 词项到文档 id 集合的倒排映射；键均为归一化词项。 */
    private val postings: MutableMap<String, MutableSet<String>> = mutableMapOf()

    /** 把一篇文档的全部词项挂进倒排表；重复调用同一 docId 幂等。 */
    fun add(doc: SearchDoc) {
        for (term in Tokenizer.tokenize(doc.text)) {
            postings.getOrPut(term) { mutableSetOf() }.add(doc.id)
        }
    }

    /** 摘除一篇文档：从全部 postings 集合移除其 id，并回收空集合。 */
    fun remove(docId: String) {
        for (set in postings.values) set.remove(docId)
        postings.entries.removeIf { it.value.isEmpty() }
    }

    /**
     * 返回持有 [term] 的文档 id 列表，按 docId 升序；词项先归一化再查表，未命中返回空表。
     */
    fun postings(term: String): List<String> {
        val key = Tokenizer.normalize(term)
        if (key.isEmpty()) return emptyList()
        return postings[key].orEmpty().sorted()
    }

    /** 当前词典全部词项（归一化后）；建议层 / 统计层复用，只读拷贝返回。 */
    fun vocabulary(): Set<String> = postings.keys.toSet()
}
