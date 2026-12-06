package io.legado.app.core.shelf.query

import io.legado.app.core.shelf.model.ShelfBook
import io.legado.app.core.shelf.model.ShelfGroup

/**
 * 书架统计快照：总数、四态分桶计数、总体积；纯函数聚合，不持有历史趋势。
 *
 * 〔边界〕本件只做当前批次的一次性合计；时间趋势、目标达成率属于外层统计层。
 * 不变量：reading + unread + finished + stalled == total；totalBytes 为各条目 sizeBytes 之和。
 */
data class ShelfStats(
    val total: Int,
    val reading: Int,
    val unread: Int,
    val finished: Int,
    val stalled: Int,
    val totalBytes: Long,
)

/** 聚合统计：按 group 字段分桶计数并累加体积；空批次返回全零快照。 */
fun statsOf(books: List<ShelfBook>): ShelfStats {
    var reading = 0
    var unread = 0
    var finished = 0
    var stalled = 0
    var totalBytes = 0L
    for (book in books) {
        when (book.group) {
            ShelfGroup.Reading -> reading++
            ShelfGroup.Unread -> unread++
            ShelfGroup.Finished -> finished++
            ShelfGroup.Stalled -> stalled++
        }
        totalBytes += book.sizeBytes
    }
    return ShelfStats(
        total = books.size,
        reading = reading,
        unread = unread,
        finished = finished,
        stalled = stalled,
        totalBytes = totalBytes,
    )
}
