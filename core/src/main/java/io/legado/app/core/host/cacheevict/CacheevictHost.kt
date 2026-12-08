package io.legado.app.core.host.cacheevict

/** 缓存淘汰决策状态机（纯 JVM，可单测）；优先序 未读>已读>最近在读，同序内最久未用先淘汰。 */
class CacheevictHost {

    var state: EvictState = EvictState(emptyList(), 0L, emptyList(), 0L, false)
        private set
    var stage: EvictStage = EvictStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: EvictMark = EvictMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: EvictStats = EvictStats.Empty
        private set

    private var configured: Boolean = false
    private var hasInvalid: Boolean = false
    private var hasClamped: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改淘汰清单，优先序与容量口径只此一处。 */
    fun dispatch(event: EvictEvent): EvictState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EvictEvent.Snapshot -> onSnapshot(event.entries, event.capacityBytes, event.nowMs)
            is EvictEvent.Decide -> onDecide(event.nowMs)
            is EvictEvent.Fail -> onFail(event.reason)
            EvictEvent.Reset -> onReset()
        }
    }

    private fun onSnapshot(raw: List<EvictEntry>, capacity: Long, nowMs: Long): EvictState {
        if (capacity < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = EvictMark.INVALID
            lastHint = "negative-capacity"
            return state
        }
        val valid = mutableListOf<EvictEntry>()
        val seen = mutableSetOf<Int>()
        var invalid = 0
        for (entry in raw) {
            val legal = entry.chapterNo >= 1 &&
                entry.sizeBytes >= 0L &&
                entry.lastUsedMs <= nowMs &&
                seen.add(entry.chapterNo)
            if (!legal) {
                invalid += 1
                continue
            }
            valid.add(entry)
        }
        if (invalid > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
            hasInvalid = true
        }
        val total = valid.sumOf { it.sizeBytes }
        configured = true
        state = EvictState(valid, capacity, emptyList(), total, false)
        lastMark = if (valid.isEmpty()) EvictMark.EMPTY else EvictMark.PLAIN
        lastHint = if (valid.isEmpty()) "empty-snapshot" else ""
        refreshStage()
        return state
    }

    private fun onDecide(nowMs: Long): EvictState {
        if (!configured) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = EvictMark.REJECTED
            lastHint = "no-snapshot"
            return state
        }
        val capacity = state.capacityBytes
        var survivor = state.entries.sumOf { it.sizeBytes }
        if (state.entries.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            state = state.copy(evicted = emptyList(), survivorBytes = 0L, decided = true)
            lastMark = EvictMark.EMPTY
            lastHint = "empty-snapshot"
            refreshStage()
            return state
        }
        if (survivor <= capacity) {
            state = state.copy(evicted = emptyList(), survivorBytes = survivor, decided = true)
            lastMark = EvictMark.PLAIN
            lastHint = ""
            refreshStage()
            return state
        }
        val order = state.entries.sortedWith(
            compareBy({ it.readState.ordinal }, { it.lastUsedMs })
        )
        val kept = LinkedHashMap<Int, EvictEntry>()
        for (entry in state.entries) {
            kept[entry.chapterNo] = entry
        }
        val evicted = mutableListOf<Int>()
        for (candidate in order) {
            if (survivor <= capacity) break
            kept.remove(candidate.chapterNo)
            evicted.add(candidate.chapterNo)
            survivor -= candidate.sizeBytes
        }
        if (survivor > capacity) {
            hasClamped = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "survivor-over-capacity"
        }
        stats = stats.copy(evictedCount = stats.evictedCount + evicted.size)
        state = state.copy(evicted = evicted, survivorBytes = survivor, decided = true)
        lastMark = if (hasClamped) EvictMark.CLAMPED else EvictMark.PLAIN
        refreshStage()
        return state
    }

    private fun onFail(reason: String): EvictState {
        stage = EvictStage.Failed
        this.reason = reason
        lastMark = EvictMark.FAILED
        lastHint = "evict-failed"
        return state
    }

    private fun onReset(): EvictState {
        state = EvictState(emptyList(), 0L, emptyList(), 0L, false)
        configured = false
        hasInvalid = false
        hasClamped = false
        reason = ""
        lastMark = EvictMark.PLAIN
        lastHint = ""
        stage = EvictStage.Empty
        return state
    }

    private fun refreshStage() {
        if (stage == EvictStage.Failed) return
        stage = when {
            state.entries.isEmpty() -> EvictStage.Empty
            hasInvalid || hasClamped -> EvictStage.Degraded
            else -> EvictStage.Ready
        }
    }
}
