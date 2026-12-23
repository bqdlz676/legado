package io.legado.app.core.search.service

import io.legado.app.core.search.index.InvertedIndex
import io.legado.app.core.search.index.SearchDoc
import io.legado.app.core.search.query.Query
import io.legado.app.core.search.query.QueryEvaluator
import io.legado.app.core.search.query.QueryParser
import io.legado.app.core.search.query.Scorer
import io.legado.app.core.search.query.SearchHit
import io.legado.app.core.search.query.toHit

/**
 * 全库检索门面：索引挂接 + 查询求值 + 打分排名 + 结果出 [SearchHit]。
 *
 * 〔分工边界〕本件只串链路：解析语法树、求值召回、打分排序、切片段；分词在
 * [io.legado.app.core.search.index.Tokenizer]，倒排在 [InvertedIndex]，语法在
 * [QueryParser]，打分在 [Scorer]，片段在 [toHit]。本件不读 IO、不碰协程、不读时钟。
 *
 * 〔口径〕
 * - [index] / [unindex] 同步维护倒排表与文档表，两侧一致；
 * - [search] 的 [limit] ≤ 0 按 50 处理；结果按 docId 去重，同一文档只保留排名最前
 *   （分数最高）的一条；
 * - 文档表由构造方传入，服务直接持有引用增删，不做深拷贝。
 */
class SearchService(
    private val index: InvertedIndex,
    private val docs: MutableMap<String, SearchDoc>,
) {

    /** 默认返回条数；limit ≤ 0 时回落此值。 */
    private val defaultLimit: Int = 50

    /** 挂接一篇文档：进倒排表 + 进文档表；重复索引同一 docId 幂等覆盖。 */
    fun index(doc: SearchDoc) {
        index.add(doc)
        docs[doc.id] = doc
    }

    /** 摘除一篇文档：倒排表与文档表同步移除；docId 不存在时静默无操作。 */
    fun unindex(docId: String) {
        index.remove(docId)
        docs.remove(docId)
    }

    /**
     * 检索原始串，返回命中片段列表；[limit] ≤ 0 按 [defaultLimit]，结果已去重并截断。
     */
    fun search(raw: String, limit: Int = defaultLimit): List<SearchHit> {
        val effectiveLimit = if (limit <= 0) defaultLimit else limit
        val query = QueryParser.parse(raw)
        val evaluator = QueryEvaluator(index, docs)
        val docIds = evaluator.eval(query)
        val terms = extractTerms(query)

        val scored = docIds.mapNotNull { docs[it] }
            .map { it to Scorer.score(it, terms) }
        val ranked = Scorer.rank(scored)

        val seen = mutableSetOf<String>()
        val hits = mutableListOf<SearchHit>()
        for (doc in ranked) {
            if (!seen.add(doc.id)) continue
            hits += toHit(doc, terms)
            if (hits.size >= effectiveLimit) break
        }
        return hits
    }

    /** 抽出语法树里全部词项 / 短语值，供打分与高亮复用；去重，空值丢弃。 */
    private fun extractTerms(query: Query): List<String> {
        val out = mutableListOf<String>()
        walk(query, out)
        return out.distinct()
    }

    private fun walk(query: Query, out: MutableList<String>) {
        when (query) {
            is Query.Term -> if (query.value.isNotEmpty()) out += query.value
            is Query.Phrase -> if (query.value.isNotEmpty()) out += query.value
            is Query.And -> {
                walk(query.left, out)
                walk(query.right, out)
            }
            is Query.Or -> {
                walk(query.left, out)
                walk(query.right, out)
            }
            is Query.Not -> walk(query.inner, out)
        }
    }
}
