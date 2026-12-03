package io.legado.app.core.text.layout.cache

/**
 * 缓存运行统计：命中数、未命中数、逐出数、当前条目数、当前估算占行数。
 *
 * 为什么统计与缓存实现分离：命中与逐出的记账点散在缓存、守卫、预取三处，
 * 单一可变计数类集中收口，避免各模块自报口径漂移；计数由对应动作回写，
 * 对外只暴露只读快照，调试与回执不得就地改计数。
 */
class CacheStats {

    private var _hits = 0
    private var _misses = 0
    private var _evictions = 0
    private var _entries = 0
    private var _estimatedLines = 0

    /** 命中次数。 */
    val hits: Int get() = _hits

    /** 未命中次数。 */
    val misses: Int get() = _misses

    /** 逐出条目数（含容量逐出与预算逐出）。 */
    val evictions: Int get() = _evictions

    /** 当前条目数。 */
    val entries: Int get() = _entries

    /** 当前估算占行数。 */
    val estimatedLines: Int get() = _estimatedLines

    /** 记录一次命中。 */
    fun recordHit() {
        _hits += 1
    }

    /** 记录一次未命中。 */
    fun recordMiss() {
        _misses += 1
    }

    /** 记录单条逐出：逐出计数 +1，条目数与行数同步扣减。 */
    fun recordEvict(lines: Int) {
        _evictions += 1
        _entries -= 1
        _estimatedLines = (_estimatedLines - lines).coerceAtLeast(0)
    }

    /** 记录批量逐出：逐条回写，口径与单条逐出一致。 */
    fun recordEvictBatch(evicted: List<EvictedEntry>) {
        evicted.forEach { recordEvict(it.lines) }
    }

    /** 记录入库一条：条目数与行数同步增加。 */
    fun recordInsert(lines: Int) {
        _entries += 1
        _estimatedLines += lines.coerceAtLeast(0)
    }

    /** 整表失效后重灌时直接对账条目数 / 行数，不经过逐件记账；计数下限夹到 0。 */
    fun reset(entries: Int = 0, estimatedLines: Int = 0) {
        _entries = entries.coerceAtLeast(0)
        _estimatedLines = estimatedLines.coerceAtLeast(0)
    }

    /** 只读快照，供回执 / 调试导出。 */
    fun snapshot(): StatsSnapshot =
        StatsSnapshot(_hits, _misses, _evictions, _entries, _estimatedLines)
}

/** 只读统计快照：五个口径逐项对齐 [CacheStats]。 */
data class StatsSnapshot(
    val hits: Int,
    val misses: Int,
    val evictions: Int,
    val entries: Int,
    val estimatedLines: Int,
)
