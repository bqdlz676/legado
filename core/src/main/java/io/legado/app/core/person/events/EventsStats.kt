package io.legado.app.core.person.events

/** 单书事件统计：书名 + 事件条数 + 出场人物数。 */
data class BookEventStat(
    val book: String,
    val events: Int,
    val people: Int,
)

/**
 * 索引口径统计：只算元数据，不加载任何片正文。
 *
 * 为什么单列：榜单 / 概览页要的总数、按书排序、均值都能从索引元数据得出；若为这些统计
 * 去扫 775 片正文，内存与磁盘放大都不可接受。索引缺位时各口径落 0，不出猜测值。
 */
class EventsStats(private val index: EventsIndex) {

    /** 索引登记事件总数。 */
    val totalEvents: Int get() = index.totalEvents

    /** 索引登记人物总数。 */
    val totalPeople: Int get() = index.totalPeople

    /** 分片总数。 */
    val shardCount: Int get() = index.shardCount

    /** 平均每片事件数；无分片记 0。 */
    val avgEventsPerShard: Double
        get() = if (index.shardCount == 0) 0.0 else index.totalEvents.toDouble() / index.shardCount

    /** 平均每人出场事件数（事件数 / 人物数）；人物数为 0 记 0。 */
    val avgEventsPerPerson: Double
        get() = if (index.totalPeople == 0) 0.0 else index.totalEvents.toDouble() / index.totalPeople

    /** 按书事件条数降序取前 [limit]；limit ≤ 0 返空表。 */
    fun topBooks(limit: Int): List<BookEventStat> {
        if (limit <= 0) return emptyList()
        return index.shards
            .map { BookEventStat(it.book, it.events, it.people) }
            .sortedByDescending { it.events }
            .take(limit)
    }
}
