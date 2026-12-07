package io.legado.app.core.host.errorcopy

/** 文案适用的错误类别；与分类包各自封闭，不跨包引用。 */
enum class CopyKind {
    NETWORK,
    SOURCE_RULE,
    PARSE,
    FILE,
    UNKNOWN,
}

/** 一条装配好的文案包（只读，供历史观测与对账）。 */
data class CopyBundle(
    val kind: CopyKind,
    val titleKey: String,
    val bodyKey: String,
    val switchSource: Boolean,
    val attempt: Int,
    val atMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ErrorcopyHostState {
    /** 最近文案已被人工忽略（Dismiss），历史保留。 */
    Ready,

    /** 最近一条仍属可继续重试的文案。 */
    Degraded,

    /** 尚未装配任何文案。 */
    Empty,

    /** 最近一条已给出换源建议，不再就地重试。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，文案键规则收口在 Host。 */
sealed interface ErrorcopyEvent {

    /** 按类别与重试次数装配文案；attempt 为当前已重试次数，时间由 nowMs 携带。 */
    data class Compose(
        val kind: CopyKind,
        val attempt: Int,
        val nowMs: Long,
    ) : ErrorcopyEvent

    /** 人工忽略当前文案；不抹除历史，宿主回到 Ready。 */
    data object Dismiss : ErrorcopyEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ErrorcopyEvent
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚无装配记录时 latest 取一条空串占位文案包，不做 null 兜底。
 */
data class ErrorcopyState(
    val latest: CopyBundle,
    val history: List<CopyBundle>,
)
