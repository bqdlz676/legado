package io.legado.app.core.lexicon.ref

/**
 * 检索门面：[RefIndex] 之上做分类浏览、按书翻页、锚定位与关键词包含匹配。
 *
 * 口径纪律：只做只读查询，不改索引、不合并条目；命中按索引首现序返回，不做相关性排序——
 * 先后裁决交上层（上下文 / 翻页窗口），本层不替上层取舍。关键词匹配同时扫标题与引文，
 * 任一字段包含即命中；英文双边小写归一，中文原样包含。
 */
class RefQuery private constructor(private val index: RefIndex) {

    /** 分类浏览：某域某门类 / 部类下的条目；未入账返空表。 */
    fun byCategory(domain: RefDomain, category: String): List<RefEntry> =
        index.byCategory(domain, category)

    /** 按书翻页：某域某书全部条目；未入账返空表。 */
    fun byBook(domain: RefDomain, book: String): List<RefEntry> =
        index.byBook(domain, book)

    /** 锚定位：某书某行的全部条目；行号 1-based，未命中返空表。 */
    fun at(domain: RefDomain, book: String, line: Int): List<RefEntry> =
        index.at(domain, book, line)

    /**
     * 关键词检索：标题或引文包含 [keyword] 即命中；[limit] 截断返回条数（<=0 返空表）。
     * 空白关键词返空表，不扫全表；命中按索引首现序，不做打分排序。
     */
    fun search(domain: RefDomain, keyword: String, limit: Int = DEFAULT_LIMIT): List<RefEntry> {
        val kw = keyword.trim()
        if (kw.isEmpty() || limit <= 0) return emptyList()
        val folded = kw.lowercase()
        return index.entries(domain).asSequence()
            .filter { entry ->
                entry.title.lowercase().contains(folded) ||
                    entry.quote?.lowercase()?.contains(folded) == true
            }
            .take(limit)
            .toList()
    }

    companion object {
        /** 默认命中上限：浏览页一屏余量；超限由调用方翻页，本层不打全量。 */
        const val DEFAULT_LIMIT = 20

        /** 装配：索引只读，门面可重复查询。 */
        fun build(index: RefIndex): RefQuery = RefQuery(index)
    }
}
