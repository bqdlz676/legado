package io.legado.app.ui2.shelfpage.state

/**
 * 书架分组键与排序纯函数。零 Compose 依赖，列表处理全程稳定排序。
 */
object ShelfGroup {

    /** 在读：有进度且仍有未读章。 */
    const val READING: String = "在读"

    /** 未读：进度为 0。 */
    const val UNREAD: String = "未读"

    /** 读完：进度到 1。 */
    const val FINISHED: String = "读完"

    /** 断更：读到一半、未读章已清零（源书停滞），由分组层兜底归类。 */
    const val STALLED: String = "断更"

    /** 四组展示顺序：在读 → 未读 → 读完 → 断更。 */
    val order: List<String> = listOf(READING, UNREAD, FINISHED, STALLED)
}

/** 书架排序口径。 */
enum class SortKey {
    /** 最近阅读顺序：输入顺序即先后顺序，稳定保留，不重排。 */
    Recent,

    /** 标题字典序（忽略大小写），同标题按 id 定序。 */
    Title,

    /** 进度从高到低，同进度按 id 定序，保持稳定。 */
    Progress,
}

/**
 * 按阅读状态分四组；空组不输出。分组顺序固定为 [ShelfGroup.order]。
 * 归类口径：
 *  - 进度 ≥ 1 → [ShelfGroup.FINISHED]
 *  - 进度 ≤ 0 → [ShelfGroup.UNREAD]
 *  - 中间进度且未读 ≤ 0 → [ShelfGroup.STALLED]
 *  - 其余中间进度 → [ShelfGroup.READING]
 *
 * 空列表返回空 Map，不抛异常。
 */
fun groupByReading(books: List<ShelfBook>): Map<String, List<ShelfBook>> {
    val buckets = LinkedHashMap<String, MutableList<ShelfBook>>()
    for (book in books) {
        val key = when {
            book.progress >= 1f -> ShelfGroup.FINISHED
            book.progress <= 0f -> ShelfGroup.UNREAD
            book.unread <= 0 -> ShelfGroup.STALLED
            else -> ShelfGroup.READING
        }
        buckets.getOrPut(key) { mutableListOf() }.add(book)
    }
    return ShelfGroup.order.mapNotNull { key ->
        buckets[key]?.let { key to it }
    }.toMap(LinkedHashMap())
}

/**
 * 按 [by] 排序，返回新列表；原列表不改。Kotlin 集合排序稳定，同键条目保持原相对顺序。
 */
fun sortForShelf(books: List<ShelfBook>, by: SortKey): List<ShelfBook> = when (by) {
    SortKey.Recent -> books.toList()

    SortKey.Title -> books.sortedWith(
        compareBy(
            { it.title.lowercase() },
            { it.id },
        ),
    )

    SortKey.Progress -> books.sortedWith(
        compareByDescending<ShelfBook> { it.progress }
            .thenBy { it.id },
    )
}
