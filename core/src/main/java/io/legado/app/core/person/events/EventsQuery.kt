package io.legado.app.core.person.events

import java.util.PriorityQueue

/** 按人查询命中：personId 命中的事件列表 + 命中来源分片数。 */
data class PersonHits(
    val personId: String,
    val events: List<EventRecord>,
    val shardHits: Int,
)

/**
 * 出场事件查询：按人 / 按书 / 热门榜单三条缝，索引定位 + 单片按需加载。
 *
 * 为什么查询层不碰全量：byBook 直取单片；byPerson 最坏扫全部分片，但命中片走 LRU 缓存，
 * 重复查询不重复落盘；top 用有界堆，内存占用与 limit 挂钩，不随全量事件数膨胀。
 */
class EventsQuery(
    private val index: EventsIndex,
    private val loader: EventsShardLoader,
) {

    /**
     * 按书直取单片：书名定位元数据 → 只加载这一片，返回该片全部事件。
     * 书名未登记 / 分片加载失败返空表，不抛穿透。
     */
    fun byBook(book: String): List<EventRecord> {
        val meta = index.shardOfBook(book) ?: return emptyList()
        return when (val result = loader.load(meta)) {
            is ShardLoadResult.Loaded -> result.shard.events
            else -> emptyList()
        }
    }

    /**
     * 按人查出场。带 [shardHint] 只扫提示片；无提示扫全部分片（最坏 775 片，命中片走缓存）。
     * personId 与 aliasOf 任一相等即命中；空白 personId 直接落空表。
     */
    fun byPerson(personId: String, shardHint: ShardMeta? = null): PersonHits {
        if (personId.isBlank()) return PersonHits(personId, emptyList(), 0)
        val targets = shardHint?.let { listOf(it) } ?: index.shards
        val out = ArrayList<EventRecord>()
        var shardHits = 0
        for (meta in targets) {
            val shard = when (val result = loader.load(meta)) {
                is ShardLoadResult.Loaded -> result.shard
                else -> continue
            }
            val matched = shard.events.filter {
                it.personId == personId || it.aliasOf == personId
            }
            if (matched.isNotEmpty()) shardHits++
            out += matched
        }
        return PersonHits(personId, out, shardHits)
    }

    /**
     * 有界堆取 hits 最高的前 [limit] 条事件。堆容量 = limit：逐条比较落堆，超出堆顶即出堆，
     * 内存占用与 limit 挂钩；返回按 hits 降序。[book] 非空时只在该书分片内取榜。
     */
    fun top(limit: Int, book: String? = null): List<EventRecord> {
        if (limit <= 0) return emptyList()
        val heap = PriorityQueue<EventRecord>(compareBy { it.hits })
        val shards = if (book != null) {
            index.shardOfBook(book)?.let { listOf(it) } ?: emptyList()
        } else {
            index.shards
        }
        for (meta in shards) {
            val shard = when (val result = loader.load(meta)) {
                is ShardLoadResult.Loaded -> result.shard
                else -> continue
            }
            for (event in shard.events) {
                when {
                    heap.size < limit -> heap.add(event)
                    (heap.peek()?.hits ?: 0) < event.hits -> {
                        heap.poll()
                        heap.add(event)
                    }
                }
            }
        }
        return heap.sortedByDescending { it.hits }
    }
}
