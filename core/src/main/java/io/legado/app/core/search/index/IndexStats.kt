package io.legado.app.core.search.index

/**
 * 索引计数只读快照：文档数 / 词项数 / postings 条数。
 *
 * @param docs 已索引文档数
 * @param terms 词典中不同词项数
 * @param postings 词项—文档挂接条目总数（同一词项挂多篇书计多条）
 */
data class IndexStats(
    val docs: Long,
    val terms: Long,
    val postings: Long,
) {
    companion object {
        /** 空基线：三项归零，下游拆字段时无需判 null。 */
        val Empty: IndexStats = IndexStats(0, 0, 0)
    }
}

/**
 * 索引计数累加器：bump 逐次上报增量，snapshot 冻结一帧只读快照，merge 与另一快照
 * 合并。
 *
 * 〔为什么是 monoid〕计数只做加法：[merge] 满足结合律——
 * `merge(a, merge(b, c)) == merge(merge(a, b), c)`，且 [IndexStats.Empty] 是单位元，
 * `merge(Empty, x) == x`。因此分片索引可以各自累加、最后任意顺序合并，不依赖合并顺序，
 * 也不会因分片先后影响总数。
 *
 * 〔边界〕增量按非负处理：负增量钳到 0，防止误报把计数打成负数；本件不读时钟、不记
 * 时间戳，只留三个计数。
 */
class IndexStatsRecorder {

    private var docs: Long = 0
    private var terms: Long = 0
    private var postings: Long = 0

    /** 上报一次增量；各分量缺省为 0，负值钳到 0。 */
    fun bump(deltaDocs: Long = 0, deltaTerms: Long = 0, deltaPostings: Long = 0) {
        docs += deltaDocs.coerceAtLeast(0)
        terms += deltaTerms.coerceAtLeast(0)
        postings += deltaPostings.coerceAtLeast(0)
    }

    /** 冻结当前计数为只读快照。 */
    fun snapshot(): IndexStats = IndexStats(docs, terms, postings)

    /** 与另一快照按分量相加合并；结合律见类 KDoc。 */
    fun merge(other: IndexStats): IndexStats = IndexStats(
        docs + other.docs,
        terms + other.terms,
        postings + other.postings,
    )
}
