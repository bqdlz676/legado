package io.legado.app.core.host.layoutcache

/**
 * 分页缓存键状态机（纯 JVM，可单测；不读系统钟）。
 * 按章节号/字号/屏宽拼稳定键；队首最久未用，容量满或主动淘汰时移出并记录淘汰列表。
 */
class LayoutcacheHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: CacheState = CacheState(
        entries = emptyList(),
        entryCount = 0,
        capacity = 0,
        evictedKeys = emptyList(),
        hitCount = 0,
        missCount = 0,
        configured = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: CacheStage = CacheStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CacheMark = CacheMark.OFF
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LayoutcacheStats = LayoutcacheStats.Empty
        private set

    private var capacity: Int? = null
    private val entries: MutableList<CacheEntry> = mutableListOf()
    private val evictedKeys: MutableList<String> = mutableListOf()
    private var hitCount: Int = 0
    private var missCount: Int = 0
    private var evictCount: Int = 0

    /** 事件入口。 */
    fun dispatch(event: CacheEvent): CacheState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CacheEvent.Define -> onDefine(event.capacity)
            is CacheEvent.Touch -> onTouch(event.chapter, event.fontSize, event.screenWidth, event.nowMs)
            is CacheEvent.Evict -> onEvict()
            CacheEvent.Reset -> onReset()
        }
    }

    private fun onDefine(capacity: Int): CacheState {
        if (capacity <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CacheMark.INVALID
            lastHint = "non-positive-capacity"
            stage = CacheStage.Failed
            reason = "capacity must be positive"
            return state
        }
        this.capacity = capacity
        reason = null
        lastMark = CacheMark.PLAIN
        lastHint = null
        pushState()
        refreshStage()
        return state
    }

    private fun onTouch(chapter: Int, fontSize: Int, screenWidth: Int, nowMs: Long): CacheState {
        val cap = capacity
        if (cap == null) {
            lastMark = CacheMark.OFF
            lastHint = "no-capacity"
            return state
        }
        if (chapter < 0 || fontSize <= 0 || screenWidth <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CacheMark.INVALID
            lastHint = "invalid-key-params"
            stage = CacheStage.Failed
            reason = "chapter non-negative, fontSize and screenWidth positive"
            return state
        }
        val key = buildKey(chapter, fontSize, screenWidth)
        val existing = entries.indexOfFirst { it.key == key }
        if (existing >= 0) {
            entries.removeAt(existing)
            entries.add(CacheEntry(key, chapter, fontSize, screenWidth, nowMs))
            hitCount += 1
            lastMark = CacheMark.HIT
            lastHint = null
            stats = stats.copy(touchCount = stats.touchCount + 1, hitCount = hitCount)
        } else {
            entries.add(CacheEntry(key, chapter, fontSize, screenWidth, nowMs))
            missCount += 1
            lastMark = CacheMark.MISS
            lastHint = null
            while (entries.size > cap) {
                val oldest = entries.removeAt(0)
                evictedKeys.add(oldest.key)
                evictCount += 1
            }
            stats = stats.copy(
                touchCount = stats.touchCount + 1,
                missCount = missCount,
                evictCount = evictCount,
            )
        }
        pushState()
        refreshStage()
        return state
    }

    private fun onEvict(): CacheState {
        if (capacity == null) {
            lastMark = CacheMark.OFF
            lastHint = "no-capacity"
            return state
        }
        if (entries.isEmpty()) {
            lastMark = CacheMark.EMPTY
            lastHint = "no-entry"
            return state
        }
        val oldest = entries.removeAt(0)
        evictedKeys.add(oldest.key)
        evictCount += 1
        lastMark = CacheMark.EVICT
        lastHint = null
        stats = stats.copy(evictCount = evictCount)
        pushState()
        refreshStage()
        return state
    }

    private fun onReset(): CacheState {
        capacity = null
        entries.clear()
        evictedKeys.clear()
        hitCount = 0
        missCount = 0
        evictCount = 0
        state = CacheState(
            entries = emptyList(),
            entryCount = 0,
            capacity = 0,
            evictedKeys = emptyList(),
            hitCount = 0,
            missCount = 0,
            configured = false,
        )
        stage = CacheStage.Empty
        reason = null
        lastMark = CacheMark.OFF
        lastHint = null
        return state
    }

    private fun buildKey(chapter: Int, fontSize: Int, screenWidth: Int): String {
        return "c" + chapter + "-f" + fontSize + "-w" + screenWidth
    }

    private fun pushState() {
        state = CacheState(
            entries = entries.toList(),
            entryCount = entries.size,
            capacity = capacity ?: 0,
            evictedKeys = evictedKeys.toList(),
            hitCount = hitCount,
            missCount = missCount,
            configured = capacity != null,
        )
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == CacheStage.Failed) return
        stage = when {
            capacity == null -> CacheStage.Empty
            entries.isEmpty() -> CacheStage.Empty
            evictCount > 0 -> CacheStage.Degraded
            else -> CacheStage.Ready
        }
    }
}
