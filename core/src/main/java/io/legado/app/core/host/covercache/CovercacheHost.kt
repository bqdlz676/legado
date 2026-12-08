package io.legado.app.core.host.covercache

/**
 * 封面缓存 LRU 状态机迁移器（纯 JVM，可单测；事件进结论出）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：[CovercacheEvent.Get] 命中则 hits+1、刷新 lastUsedMs、hitCount+1；未命中 missCount+1；
 * - 判据②：稳定键由书 id + 宽高经 FNV-1a 散列派生，同输入同键、异输入异键；
 * - 判据③：[CovercacheEvent.Put] 超容量按「命中少优先，再按最近使用早」逐出，被淘汰键入 evictedKeys；
 * - 判据④：同键重复 [CovercacheEvent.Put] 覆盖尺寸标签，条目数不增长，计 overwrite；
 * - 判据⑤：容量最小 [MIN_CAPACITY]，小于则钳位并计 invalid；entries 恒 ≤ capacity；
 * - 判据⑥：Ready / Degraded(出现过非法容量) / Empty(空缓存) / Failed(书 id 或尺寸非法)。
 *
 * 边界兜底：查询 / 逐出未知键不崩；重复写入覆盖；缩容后逐条逐出直到满足不变量。
 */
class CovercacheHost {

    private companion object {
        /** 容量下限；判据⑤。 */
        const val MIN_CAPACITY = 4
        const val DEFAULT_CAPACITY = 8
    }

    private val entries: MutableMap<String, CacheEntry> = LinkedHashMap()
    private val evictedKeys: MutableList<String> = mutableListOf()
    private var capacity: Int = DEFAULT_CAPACITY

    var state: CacheState = CacheState.empty(DEFAULT_CAPACITY)
        private set

    var stage: CovercacheStage = CovercacheStage.Empty
        private set

    /** 最近一次查询命中的条目；未命中为 null。 */
    var lastLookup: CacheEntry? = null
        private set

    var lastMark: CovercacheMark = CovercacheMark.PLAIN
        private set

    var reason: String = ""
        private set

    var stats: CovercacheStats = CovercacheStats.Empty
        private set

    private var degradedSeen: Boolean = false

    /** 是否已有被接受落定的事件；Empty 以「尚未交互」为口径，而非条目计数为零。 */
    private var interacted: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: CovercacheEvent): CacheState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CovercacheEvent.Put -> onPut(event.bookId, event.width, event.height, event.nowMs)
            is CovercacheEvent.Get -> onGet(event.key, event.nowMs)
            is CovercacheEvent.Evict -> onEvict(event.nowMs)
            is CovercacheEvent.SetCapacity -> onSetCapacity(event.n)
            CovercacheEvent.Reset -> onReset()
        }
    }

    private fun onPut(bookId: String, width: Int, height: Int, nowMs: Long): CacheState {
        if (bookId.isBlank() || width <= 0 || height <= 0) {
            fail("书 id 或尺寸非法：bookId=$bookId, size=${width}x${height}")
            return snapshot()
        }
        interacted = true
        val key = CoverKey(bookId, width, height).stableKey()
        val existing = entries[key]
        if (existing != null) {
            // 判据④：同键覆盖尺寸标签，条目数不增长，计 overwrite。
            entries[key] = existing.copy(width = width, height = height, lastUsedMs = nowMs)
            stats = stats.copy(overwriteCount = stats.overwriteCount + 1)
            lastMark = CovercacheMark.OVERWRITE
            return snapshot()
        }
        if (entries.size >= capacity) {
            evictOne()
            stats = stats.copy(evictedCount = stats.evictedCount + 1)
        }
        entries[key] = CacheEntry(
            key = key,
            bookId = bookId,
            width = width,
            height = height,
            hits = 0,
            lastUsedMs = nowMs,
        )
        lastMark = CovercacheMark.PLAIN
        refreshStage()
        return snapshot()
    }

    private fun onGet(key: String, nowMs: Long): CacheState {
        interacted = true
        val existing = entries[key]
        if (existing != null) {
            val updated = existing.copy(hits = existing.hits + 1, lastUsedMs = nowMs)
            entries[key] = updated
            lastLookup = updated
            lastMark = CovercacheMark.HIT
            stats = stats.copy(hitCount = stats.hitCount + 1)
        } else {
            lastLookup = null
            lastMark = CovercacheMark.MISS
            stats = stats.copy(missCount = stats.missCount + 1)
        }
        refreshStage()
        return snapshot()
    }

    private fun onEvict(nowMs: Long): CacheState {
        if (entries.isEmpty()) {
            lastMark = CovercacheMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        interacted = true
        evictOne()
        stats = stats.copy(evictedCount = stats.evictedCount + 1)
        lastMark = CovercacheMark.EVICTED
        refreshStage()
        return snapshot()
    }

    private fun onSetCapacity(n: Int): CacheState {
        interacted = true
        val target = if (n < MIN_CAPACITY) MIN_CAPACITY else n
        if (n < MIN_CAPACITY) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            degradedSeen = true
            lastMark = CovercacheMark.INVALID
            reason = "capacity below min: $n"
        } else {
            lastMark = CovercacheMark.PLAIN
            reason = ""
        }
        capacity = target
        // 判据⑤：缩容后条目数必须回落至新容量以内。
        while (entries.size > capacity) {
            evictOne()
            stats = stats.copy(evictedCount = stats.evictedCount + 1)
        }
        refreshStage()
        return snapshot()
    }

    private fun onReset(): CacheState {
        entries.clear()
        evictedKeys.clear()
        capacity = DEFAULT_CAPACITY
        lastLookup = null
        lastMark = CovercacheMark.PLAIN
        reason = ""
        interacted = false
        degradedSeen = false
        refreshStage()
        return snapshot()
    }

    /** 按命中少优先、再按最近使用早的口径挑出并移除一条条目，淘汰键登记入册。 */
    private fun evictOne() {
        val victim = entries.values.minWith(compareBy({ it.hits }, { it.lastUsedMs }))
        entries.remove(victim.key)
        evictedKeys.add(victim.key)
    }

    private fun snapshotList(): List<CacheEntry> =
        entries.values.sortedWith(compareBy({ it.lastUsedMs }, { it.key }))

    private fun snapshot(): CacheState {
        state = CacheState(
            entries = snapshotList(),
            capacity = capacity,
            evictedKeys = evictedKeys.toList(),
        )
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == CovercacheStage.Failed) return
        stage = when {
            !interacted -> CovercacheStage.Empty
            degradedSeen -> CovercacheStage.Degraded
            else -> CovercacheStage.Ready
        }
    }

    private fun fail(cause: String) {
        reason = cause
        stage = CovercacheStage.Failed
        lastMark = CovercacheMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
