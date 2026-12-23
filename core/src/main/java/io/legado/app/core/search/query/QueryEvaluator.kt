package io.legado.app.core.search.query

import io.legado.app.core.search.index.InvertedIndex
import io.legado.app.core.search.index.SearchDoc
import io.legado.app.core.search.index.Tokenizer

/**
 * 查询求值器：语法树 → 命中文档 id 列表（纯内存，无 IO、无协程）。
 *
 * 〔为什么排序必须确定〕所有分支返回的 docId 都按字典序升序。交集、并集、补集叠在
 * 有序列表上，同一索引状态两次求值逐元素一致；否则集合遍历顺序抖动会让翻页结果漂移，
 * 单测也无法回源断言。排序是求值口径的一部分，不是展示层的事。
 *
 * 〔召回口径〕
 * - [Query.Term]：查倒排表 postings；
 * - [Query.Phrase]：在文档归一化正文里做连续子串匹配；
 * - [Query.And]：两侧结果有序交集；
 * - [Query.Or]：两侧结果有序并集；
 * - [Query.Not]：在已入库文档范围内取补集，不外扩。
 */
class QueryEvaluator(
    private val index: InvertedIndex,
    private val docs: Map<String, SearchDoc>,
) {

    /** 求值语法树，返回升序 docId 列表。 */
    fun eval(q: Query): List<String> = when (q) {
        is Query.Term -> index.postings(q.value)
        is Query.Phrase -> evalPhrase(q.value)
        is Query.And -> intersect(eval(q.left), eval(q.right))
        is Query.Or -> union(eval(q.left), eval(q.right))
        is Query.Not -> complement(eval(q.inner))
    }

    /** 短语命中：归一化正文包含连续短语；空短语不命中任何文档。 */
    private fun evalPhrase(phrase: String): List<String> {
        if (phrase.isEmpty()) return emptyList()
        return docs.filterValues { Tokenizer.normalize(it.text).contains(phrase) }
            .keys
            .sorted()
    }

    /** 有序交集：两列表均升序，双指针归并，结果仍升序。 */
    private fun intersect(left: List<String>, right: List<String>): List<String> {
        var i = 0
        var j = 0
        val out = mutableListOf<String>()
        while (i < left.size && j < right.size) {
            when {
                left[i] == right[j] -> {
                    out += left[i]
                    i++
                    j++
                }
                left[i] < right[j] -> i++
                else -> j++
            }
        }
        return out
    }

    /** 有序并集：双指针归并，去重，结果升序。 */
    private fun union(left: List<String>, right: List<String>): List<String> {
        var i = 0
        var j = 0
        val out = mutableListOf<String>()
        while (i < left.size || j < right.size) {
            when {
                j >= right.size -> out += left[i++]
                i >= left.size -> out += right[j++]
                left[i] == right[j] -> {
                    out += left[i]
                    i++
                    j++
                }
                left[i] < right[j] -> out += left[i++]
                else -> out += right[j++]
            }
        }
        return out
    }

    /** 补集：已入库文档 id 中去掉 [innerHits]；结果升序。 */
    private fun complement(innerHits: List<String>): List<String> {
        val excluded = innerHits.toSet()
        return docs.keys.sorted().filterNot { it in excluded }
    }
}
