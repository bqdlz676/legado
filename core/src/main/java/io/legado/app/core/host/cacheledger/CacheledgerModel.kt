package io.legado.app.core.host.cacheledger

/** 账本快照（不可变，外部只读）。 */
data class LedgerState(
    val configured: Boolean,
    val hitCount: Int,
    val evictCount: Int,
    val hitRate: Int,
)

/** 账本事件封闭集合：记账规则收口在 [CacheledgerHost]。 */
sealed interface LedgerEvent {

    /** 单章命中回报；nowMs 口径入参。 */
    data class Hit(val chapterNo: Int, val nowMs: Long) : LedgerEvent

    /** 单章淘汰回报；nowMs 口径入参。 */
    data class Evict(val chapterNo: Int, val nowMs: Long) : LedgerEvent

    /** 批量记账回报；负数走非法支路。 */
    data class Record(val hits: Int, val evictions: Int, val nowMs: Long) : LedgerEvent

    /** 记账途中报错；已记账数保留不回滚。 */
    data class Fail(val reason: String) : LedgerEvent

    /** 复位当前窗口；累计统计不清零。 */
    data object Reset : LedgerEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class LedgerMark {
    PLAIN,
    REJECTED,
    INVALID,
    EMPTY,
    FAILED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class LedgerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
