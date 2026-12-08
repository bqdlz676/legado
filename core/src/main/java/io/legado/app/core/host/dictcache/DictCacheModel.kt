package io.legado.app.core.host.dictcache

/**
 * 词典缓存状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明事件与状态枚举，不引用其他 host 包。
 */

/**
 * 词典缓存条目（不可变）。
 *
 * @property word 词条键；同词重复 [DictCacheEvent.Put] 覆盖 payload，不新增条目。
 * @property payload 释义 / 词条内容。
 * @property hits 累计命中次数；LRU 逐出时命中少者优先。
 * @property lastUsedMs 最近使用毫秒值（由事件入参携带，Host 不取系统时钟）。
 */
data class DictCacheEntry(
    val word: String,
    val payload: String,
    val hits: Int,
    val lastUsedMs: Long,
)

/**
 * 缓存快照（不可变，外部只读）。
 *
 * @property entries 当前条目列表；恒满足 size ≤ capacity。
 * @property capacity 容量下限 8；SetCapacity 小于 8 回落 8。
 * @property hitCount 累计命中次数。
 * @property missCount 累计未命中次数。
 */
data class CacheState(
    val entries: List<DictCacheEntry>,
    val capacity: Int,
    val hitCount: Int,
    val missCount: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [DictCacheHost]。 */
sealed interface DictCacheEvent {
    /** 查询词条；命中则 hits+1、刷新 lastUsedMs 并 hitCount+1，未命中 missCount+1 返回 null。 */
    data class Get(val word: String, val nowMs: Long) : DictCacheEvent

    /** 写入词条；超容量按命中少优先、再按最近使用早逐出；同词重复写计 overwrite。 */
    data class Put(val word: String, val payload: String, val nowMs: Long) : DictCacheEvent

    /** 手动逐出一条最不活跃条目；空缓存计 rejected。 */
    data class Evict(val nowMs: Long) : DictCacheEvent

    /** 调整容量；小于 8 回落 8 计 invalid。 */
    data class SetCapacity(val n: Int) : DictCacheEvent

    /** 复位到空缓存（累计统计不清零）。 */
    data object Reset : DictCacheEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class DictCacheMark {
    PLAIN,
    REJECTED,
    INVALID,
    EVICTED,
    OVERWRITE,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 常规；
 * - [Degraded] 有非法容量入参；
 * - [Empty] 空缓存；
 * - [Failed] 状态不变量被破坏（预留，尚未接线：当前 Host 仅判 `== Failed` 守，未构造置位）。
 */
enum class DictCacheStage {
    Ready,
    Degraded,
    Empty,
    /** 预留，尚未接线。 */
    Failed,
}
