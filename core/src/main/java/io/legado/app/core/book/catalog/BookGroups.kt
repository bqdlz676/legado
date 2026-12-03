package io.legado.app.core.book.catalog

/**
 * 目录页分组：按朝代 / 类别把书目分桶，出组内条目清单与组计数。
 *
 * 未题朝代 / 未题类别（字段缺省）统一落 [UNLABELED] 桶，不丢条目：
 * 这样各组计数之和恒等于目录总条数，对账时不必再补一个「其余」分支。
 * 桶序按组键首现序；组内条目按目录首现序，不另排序。
 */
class BookGroups(private val catalog: BookCatalog) {

    /** 朝代分组：组键 → 组内条目（首现序）。 */
    fun byDynasty(): Map<String, List<BookMeta>> = groupBy { it.dynasty }

    /** 类别分组：组键 → 组内条目（首现序）。 */
    fun byCategory(): Map<String, List<BookMeta>> = groupBy { it.category }

    /** 朝代组计数：组键 → 条数。 */
    fun dynastyCounts(): Map<String, Int> = byDynasty().mapValues { it.value.size }

    /** 类别组计数：组键 → 条数。 */
    fun categoryCounts(): Map<String, Int> = byCategory().mapValues { it.value.size }

    private fun groupBy(keyOf: (BookMeta) -> String?): Map<String, List<BookMeta>> {
        val grouped = LinkedHashMap<String, MutableList<BookMeta>>()
        catalog.all().forEach { meta ->
            val key = keyOf(meta)?.takeIf { it.isNotEmpty() } ?: UNLABELED
            grouped.getOrPut(key) { mutableListOf() }.add(meta)
        }
        return grouped.mapValues { it.value.toList() }
    }

    companion object {
        /** 缺省字段的归桶键：未题朝代 / 未题类别都进这里，保证分组合计不漏条。 */
        const val UNLABELED = "未题"
    }
}
