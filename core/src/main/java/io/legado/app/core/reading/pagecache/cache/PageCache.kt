package io.legado.app.core.reading.pagecache.cache

import io.legado.app.core.reading.pagecache.key.PageKey

/**
 * 按字节上限的 LRU 页缓存（纯内存纯数值，无 IO、无时钟、无协程）。
 *
 * 〔口径〕
 * - [put] 放入即按预算淘汰：超预算时按 [policy] 出受害者；单页本身超预算时保留该页、
 *   清空其余（保底 1 页，不把唯一一页淘汰成空缓存）。
 * - [get] 命中刷新最后访问时刻并记 hit；未命中记 miss。命中条目移到最近使用位尾部，
 *   下次淘汰时排在后面。
 * - [hitRate] 空样本（hit+miss=0）返 0.0，不除零。
 * - 时刻 `nowMs` 一律由入参注入；[current] 供邻页加权保护，非法时按无邻页处理。
 */
class PageCache(
    private val budgetBytes: Long,
    private val policy: PageCachePolicy = PageCachePolicy.PureLru,
    private val neighborRadius: Int = 1,
) {
    /** 插入序即使用序：尾端最近使用，首端最久未用。 */
    private val entries = LinkedHashMap<PageKey, PageEntry>()
    private var hits = 0
    private var misses = 0

    val totalBytes: Long get() = entries.values.sumOf { it.byteSize.toLong() }
    val size: Int get() = entries.size
    val hitCount: Int get() = hits
    val missCount: Int get() = misses

    /** 取条目；命中刷新时刻并移到最近使用位，未命中记 miss。 */
    fun get(key: PageKey, nowMs: Long): PageEntry? {
        val existing = entries[key] ?: run { misses++; return null }
        hits++
        val touched = existing.touch(nowMs)
        entries.remove(key)
        entries[key] = touched
        return touched
    }

    /**
     * 放入条目；返本次被淘汰的键表（按淘汰先后）。键非法不入缓存，返空表。
     * [current] 为当前阅读页，邻页策略下受保护。
     */
    fun put(
        key: PageKey,
        byteSize: Long,
        nowMs: Long,
        current: PageKey = PageKey.Invalid,
    ): List<PageKey> {
        val entry = PageEntry.of(key, byteSize, nowMs) ?: return emptyList()
        entries.remove(key)
        entries[key] = entry

        val evicted = ArrayList<PageKey>()
        while (totalBytes > budgetBytes && entries.size > 1) {
            val victim = policy.victimOrder(entries.values.toList(), current, neighborRadius).first()
            entries.remove(victim.key)
            evicted.add(victim.key)
        }
        return evicted
    }

    /** 命中率；空样本返 0.0。 */
    fun hitRate(): Double {
        val total = hits + misses
        return if (total == 0) 0.0 else hits.toDouble() / total
    }

    /** 清空条目与命中计数；不保留历史比率。 */
    fun clear() {
        entries.clear()
        hits = 0
        misses = 0
    }
}
