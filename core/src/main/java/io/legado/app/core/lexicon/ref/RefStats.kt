package io.legado.app.core.lexicon.ref

/**
 * 典章 / 类书统计快照：两域条目数、有分类条数、有引文条数、按书分布 Top N。
 *
 * 为什么统计独立成件：索引与检索门面不承担对账口径；上层（概览 / 数据自检）只读本快照，
 * 不反扫倒排表。计数在装配时一次性凝固，后续查询不改本快照。
 */
object RefStats {

    /** 单域统计快照。 */
    data class DomainStats(
        val entryCount: Int,
        /** 分类列非空条目数。 */
        val withCategory: Int,
        /** 引文片段非空条目数。 */
        val withQuote: Int,
        /** 按书分布 Top N：书名 → 条目数，计数降序、平手按书名字典序。 */
        val byBook: List<Pair<String, Int>>,
    )

    /**
     * 由索引装配两域统计；空索引全 0，不抛。[topN] 控制按书分布返回条数（<=0 返空表）。
     */
    fun build(index: RefIndex, topN: Int = DEFAULT_TOP_N): Map<RefDomain, DomainStats> {
        val result = LinkedHashMap<RefDomain, DomainStats>()
        RefDomain.values().forEach { domain ->
            val entries = index.entries(domain)
            val bookCounts = LinkedHashMap<String, Int>()
            entries.forEach { entry ->
                bookCounts[entry.book] = (bookCounts[entry.book] ?: 0) + 1
            }
            val ranked = bookCounts.entries
                .sortedWith(compareBy({ -it.value }, { it.key }))
                .take(if (topN > 0) topN else 0)
                .map { it.key to it.value }
            result[domain] = DomainStats(
                entryCount = entries.size,
                withCategory = entries.count { it.category != null },
                withQuote = entries.count { it.quote != null },
                byBook = ranked,
            )
        }
        return result
    }

    /** 默认按书分布条数：概览一屏排行余量。 */
    const val DEFAULT_TOP_N = 10
}
