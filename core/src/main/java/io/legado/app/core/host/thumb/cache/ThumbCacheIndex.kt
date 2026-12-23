package io.legado.app.core.host.thumb.cache

/**
 * 缩略图内存索引：缓存键 → 位图体积与最后使用时刻。
 *
 * 为什么只做索引不做位图：本件是纯 JVM 策略层，不持有解码后的图；体积与时刻供
 * [ThumbBudget] 分配磁盘、[ThumbEvict] 定淘汰序。容量到顶按 LRU 淘汰最久未用者。
 * 为什么 nowMs 必须入参：策略层不许碰系统时钟，时间由外部事件携带，单测才能复现淘汰序。
 *
 * @property capacity 容量上限（条目数）；≤0 构造期拒收。
 */
class ThumbCacheIndex(private val capacity: Int) {

    init {
        require(capacity > 0) { "capacity must be positive, got $capacity" }
    }

    /** 单条索引记录（不可变）。 */
    data class Entry(val sizeBytes: Long, val lastUsedMs: Long) {
        init {
            require(sizeBytes >= 0) { "sizeBytes must be non-negative, got $sizeBytes" }
            require(lastUsedMs >= 0) { "lastUsedMs must be non-negative, got $lastUsedMs" }
        }
    }

    // accessOrder = true：迭代序即最近使用序，队首最久未用，天然 LRU。
    private val map = LinkedHashMap<ThumbKey, Entry>(16, 0.75f, true)
    private var _totalBytes: Long = 0L

    /** 当前索引条目数。 */
    val entryCount: Int get() = map.size

    /** 当前索引记录的位图体积合计（字节）。 */
    val totalBytes: Long get() = _totalBytes

    /**
     * 登记一条缓存；已存在则刷新体积与时刻并视为最近使用。
     *
     * @return 本次因超容量被 LRU 淘汰的键序列（最久未用在前）；未淘汰返回空表。
     */
    fun record(key: ThumbKey, sizeBytes: Long, nowMs: Long): List<ThumbKey> {
        val previous = map.remove(key)
        if (previous != null) _totalBytes -= previous.sizeBytes
        map[key] = Entry(sizeBytes, nowMs)
        _totalBytes += sizeBytes
        return evictLru()
    }

    /** 刷新某键的使用时刻；键不存在返回 false，不补登记。 */
    fun touch(key: ThumbKey, nowMs: Long): Boolean {
        val entry = map[key] ?: return false
        map[key] = entry.copy(lastUsedMs = nowMs)
        return true
    }

    /** 取某键记录的体积；不存在返回 null。 */
    fun sizeBytes(key: ThumbKey): Long? = map[key]?.sizeBytes

    /** 取某键最后使用时刻；不存在返回 null。 */
    fun lastUsedMs(key: ThumbKey): Long? = map[key]?.lastUsedMs

    /** 只读快照：键 → 记录；外部改不动内部映射。 */
    fun snapshot(): Map<ThumbKey, Entry> = map.toMap()

    /** 清空索引；不抛位图清理职责，那是 android 层的事。 */
    fun clear() {
        map.clear()
        _totalBytes = 0L
    }

    private fun evictLru(): List<ThumbKey> {
        val evicted = mutableListOf<ThumbKey>()
        while (map.size > capacity) {
            val eldest = map.entries.iterator().next()
            _totalBytes -= eldest.value.sizeBytes
            map.remove(eldest.key)
            evicted.add(eldest.key)
        }
        return evicted
    }
}
