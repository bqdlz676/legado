package io.legado.app.core.host.cacheevict

/** 章节阅读状态；淘汰优先序：未读 > 已读 > 最近在读，序值越小越先淘汰。 */
enum class EvictReadState {
    UNREAD,
    READ,
    CURRENT,
}

/** 单条缓存章节（纯值对象，不触碰文件系统）。 */
data class EvictEntry(
    val chapterNo: Int,
    val readState: EvictReadState,
    val lastUsedMs: Long,
    val sizeBytes: Long,
)

/** 淘汰决策快照（不可变，外部只读）。 */
data class EvictState(
    val entries: List<EvictEntry>,
    val capacityBytes: Long,
    val evicted: List<Int>,
    val survivorBytes: Long,
    val decided: Boolean,
)

/** 淘汰事件封闭集合：规则收口在 [CacheevictHost]。 */
sealed interface EvictEvent {

    /** 清单与容量上限回报；nowMs 甄别未来时刻条目；空清单进 Empty 支路。 */
    data class Snapshot(
        val entries: List<EvictEntry>,
        val capacityBytes: Long,
        val nowMs: Long,
    ) : EvictEvent

    /** 触发一轮淘汰决策；nowMs 为决策时刻口径入参。 */
    data class Decide(val nowMs: Long) : EvictEvent

    /** 决策途中报错；已淘汰批次保留不回滚。 */
    data class Fail(val reason: String) : EvictEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : EvictEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class EvictMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
    EMPTY,
    FAILED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class EvictStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
