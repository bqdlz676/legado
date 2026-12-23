package io.legado.app.core.host.importfail

/** 失败归因为封闭类目；未知码落到 [UNKNOWN]。 */
enum class FailCategory {
    /** 网络抖动 / 离线。 */
    NETWORK,

    /** 文件截断或损坏。 */
    FILE_CORRUPT,

    /** 编码识别失败。 */
    ENCODING,

    /** 存储读取权限不足。 */
    PERMISSION,

    /** 内容结构与解析规则不符。 */
    SCHEMA,

    /** 设备容量不足。 */
    CAPACITY,

    /** 未登记错误码，兜底归因。 */
    UNKNOWN,
}

/** 一条失败归因记录（只读，供历史观测与对账）。 */
data class FailRecord(
    val code: String,
    val category: FailCategory,
    val reasonKey: String,
    val retryable: Boolean,
    val action: String,
    val detail: String,
    val atMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ImportfailHostState {
    /** 最近错误已被人工忽略（Dismiss），历史保留。 */
    Ready,

    /** 最近一条为可重试错误。 */
    Degraded,

    /** 尚未归因任何错误。 */
    Empty,

    /** 最近一条为不可重试或未知错误。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，归因规则收口在 Host。 */
sealed interface ImportfailEvent {

    /** 归因一条错误码；detail 为上下文附注，时间由 nowMs 携带。 */
    data class Attribute(
        val code: String,
        val detail: String,
        val nowMs: Long,
    ) : ImportfailEvent

    /** 人工忽略当前错误；不抹除历史，宿主回到 Ready。 */
    data object Dismiss : ImportfailEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ImportfailEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚无归因记录时 latest 取一条空串占位记录，不做 null 兜底。
 */
data class ImportfailState(
    val latest: FailRecord,
    val history: List<FailRecord>,
)
