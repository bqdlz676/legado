package io.legado.app.core.host.layoutcache

/** 分页缓存键模型：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 缓存条目：[key] 稳定分页键；[chapter] 章节号；[fontSize] 字号；
 * [screenWidth] 屏宽；[lastTouchMs] 最近触碰时刻（入参毫秒，不读系统钟）。
 */
data class CacheEntry(
    val key: String,
    val chapter: Int,
    val fontSize: Int,
    val screenWidth: Int,
    val lastTouchMs: Long,
)

/**
 * 缓存快照：[entries] 当前条目（旧→新，队首最久未用）；[entryCount] 条目数；
 * [capacity] 容量；[evictedKeys] 累计被淘汰键序列；[hitCount]/[missCount] 命中与未命中计数；
 * [configured] 容量已定义。
 */
data class CacheState(
    val entries: List<CacheEntry>,
    val entryCount: Int,
    val capacity: Int,
    val evictedKeys: List<String>,
    val hitCount: Int,
    val missCount: Int,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [LayoutcacheHost]。 */
sealed interface CacheEvent {
    /** 定义缓存容量 [capacity]；非正落 Failed。 */
    data class Define(val capacity: Int, val nowMs: Long) : CacheEvent

    /** 触碰一页：按章节号/字号/屏宽生成稳定键；命中刷新次序，未命中入队。nowMs 仅作入参。 */
    data class Touch(val chapter: Int, val fontSize: Int, val screenWidth: Int, val nowMs: Long) : CacheEvent

    /** 主动淘汰当前最久未用条目；无条目保持 Empty。 */
    data class Evict(val nowMs: Long) : CacheEvent

    /** 复位：清空条目与淘汰记录（统计计数不清零）。 */
    data object Reset : CacheEvent
}

/** 本包内收口标记：PLAIN 常规；HIT 命中；MISS 未命中入队；EVICT 淘汰；EMPTY 尚无条目；INVALID 参数非法；OFF 容量未定义。 */
enum class CacheMark {
    PLAIN,
    HIT,
    MISS,
    EVICT,
    EMPTY,
    INVALID,
    OFF,
}

/** 宿主显式四态：Ready 常规；Degraded 发生过淘汰；Empty 容量未定义或尚无条目；Failed 参数非法。 */
sealed interface CacheStage {

    data object Ready : CacheStage

    data object Degraded : CacheStage

    data object Empty : CacheStage

    data object Failed : CacheStage
}
