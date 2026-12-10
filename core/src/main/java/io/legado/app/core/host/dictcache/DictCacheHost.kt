package io.legado.app.core.host.dictcache

import io.legado.app.core.host.dictcache.CacheState
import io.legado.app.core.host.dictcache.DictCacheEntry
import io.legado.app.core.host.dictcache.DictCacheEvent
import io.legado.app.core.host.dictcache.DictCacheMark
import io.legado.app.core.host.dictcache.DictCacheStage
import io.legado.app.core.host.dictcache.DictCacheStats

/**
 * 词典缓存 LRU 状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：[DictCacheEvent.Get] 命中则 hits+1、刷新 lastUsedMs、hitCount+1；未命中 missCount+1 返回 null，不抛异常；
 * - 判据②：[DictCacheEvent.Put] 超容量按「命中少优先，再按最近使用早」逐出，被逐出计 evicted；
 * - 判据③：容量最小 8，小于 8 回落 8 计 invalid；
 * - 判据④：同词重复 [DictCacheEvent.Put] 覆盖 payload，不新增条目，计 overwrite；
 * - 判据⑤：entries 恒 ≤ capacity，每个事件后该不变量必须成立；
 * - 判据⑥：Ready / Degraded(有 invalid) / Empty(空缓存) / Failed。
 */
class DictCacheHost {

    /** 容量下限；判据③。 */
    private companion object {
        const val MIN_CAPACITY = 8
    }

    /** 内部条目表：键为词条。 */
    private val entries: MutableMap<String, DictCacheEntry> = LinkedHashMap()

    /** 当前容量。 */
    private var capacity: Int = MIN_CAPACITY

    /** 当前缓存快照（不可变，外部只读）。 */
    var state: CacheState = CacheState(emptyList(), MIN_CAPACITY, 0, 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: DictCacheStage = DictCacheStage.Empty
        private set

    /** 最近一次查询命中的条目；未命中为 null。 */
    var lastLookup: DictCacheEntry? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DictCacheMark = DictCacheMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DictCacheStats = DictCacheStats.Empty
        private set

    /** 降级标记：一旦出现非法容量入参，持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 是否已有被接受落定的事件；Empty 以「尚未交互」为口径，而非条目计数为零。 */
    private var interacted: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: DictCacheEvent): CacheState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DictCacheEvent.Get -> onGet(event.word, event.nowMs)
            is DictCacheEvent.Put -> onPut(event.word, event.payload, event.nowMs)
            is DictCacheEvent.Evict -> onEvict(event.nowMs)
            is DictCacheEvent.SetCapacity -> onSetCapacity(event.n)
            DictCacheEvent.Reset -> onReset()
        }
    }

    private fun onGet(word: String, nowMs: Long): CacheState {
        interacted = true
        val existing = entries[word]
        if (existing != null) {
            val updated = existing.copy(hits = existing.hits + 1, lastUsedMs = nowMs)
            entries[word] = updated
            state = state.copy(entries = snapshotList(), hitCount = state.hitCount + 1)
            lastLookup = updated
            lastMark = DictCacheMark.PLAIN
            lastHint = null
        } else {
            state = state.copy(entries = snapshotList(), missCount = state.missCount + 1)
            lastLookup = null
            lastMark = DictCacheMark.PLAIN
            lastHint = "miss"
        }
        refreshStage()
        return state
    }

    private fun onPut(word: String, payload: String, nowMs: Long): CacheState {
        interacted = true
        val existing = entries[word]
        if (existing != null) {
            // 判据④：同词覆盖 payload，条目数不增长，计 overwrite。
            entries[word] = existing.copy(payload = payload, lastUsedMs = nowMs)
            stats = stats.copy(overwriteCount = stats.overwriteCount + 1)
            lastMark = DictCacheMark.OVERWRITE
            lastHint = "overwrite"
        } else {
            if (entries.size >= capacity) {
                evictOne()
                stats = stats.copy(evictedCount = stats.evictedCount + 1)
            }
            entries[word] = DictCacheEntry(word = word, payload = payload, hits = 0, lastUsedMs = nowMs)
            lastMark = DictCacheMark.PLAIN
            lastHint = null
        }
        state = state.copy(entries = snapshotList())
        refreshStage()
        return state
    }

    private fun onEvict(nowMs: Long): CacheState {
        if (entries.isEmpty()) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = DictCacheMark.REJECTED
            lastHint = "evict-empty"
            return state
        }
        interacted = true
        evictOne()
        stats = stats.copy(evictedCount = stats.evictedCount + 1)
        state = state.copy(entries = snapshotList())
        lastMark = DictCacheMark.EVICTED
        lastHint = "evict-one"
        refreshStage()
        return state
    }

    private fun onSetCapacity(n: Int): CacheState {
        interacted = true
        val target = if (n < MIN_CAPACITY) MIN_CAPACITY else n
        if (n < MIN_CAPACITY) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            degradedSeen = true
            lastMark = DictCacheMark.INVALID
            lastHint = "capacity-below-min"
        } else {
            lastMark = DictCacheMark.PLAIN
            lastHint = null
        }
        capacity = target
        // 判据⑤：缩容后条目数必须回落至新容量以内。
        while (entries.size > capacity) {
            evictOne()
            stats = stats.copy(evictedCount = stats.evictedCount + 1)
        }
        state = state.copy(entries = snapshotList(), capacity = capacity)
        refreshStage()
        return state
    }

    private fun onReset(): CacheState {
        entries.clear()
        capacity = MIN_CAPACITY
        state = CacheState(emptyList(), MIN_CAPACITY, 0, 0)
        lastLookup = null
        lastMark = DictCacheMark.PLAIN
        lastHint = null
        interacted = false
        degradedSeen = false
        refreshStage()
        return state
    }

    /** 按命中少优先、再按最近使用早的口径挑出并移除一条条目。 */
    private fun evictOne() {
        val victim = entries.values.minWith(compareBy({ it.hits }, { it.lastUsedMs }))
        entries.remove(victim.word)
    }

    /** 快照列表：按最近使用升序，保证输出顺序稳定可测。 */
    private fun snapshotList(): List<DictCacheEntry> =
        entries.values.sortedWith(compareBy({ it.lastUsedMs }, { it.word }))

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == DictCacheStage.Failed) return
        stage = when {
            entries.isEmpty() -> DictCacheStage.Empty
            degradedSeen -> DictCacheStage.Degraded
            else -> DictCacheStage.Ready
        }
    }
}
