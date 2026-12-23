package io.legado.app.core.host.syncmark

/**
 * 书签 / 高亮 / 笔记同步状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明事件与状态枚举，不引用其他 host 包。
 */

/** 标记类型：书签 / 高亮 / 笔记。 */
enum class MarkKind {
    BOOKMARK,
    HIGHLIGHT,
    NOTE,
}

/**
 * 单条标记（不可变）。
 *
 * @property id 标记标识；与 [bookId] 复合构成条目键，同 id 不同书视为不同条目。
 * @property bookId 所属书籍标识。
 * @property kind 标记类型。
 * @property chapterIndex 章节序号（0 起）。
 * @property pos 章内位置。
 * @property createdAtMs 创建毫秒值（由事件入参携带，Host 不取系统时钟）。
 * @property dirty 本地未同步标志；true 表示待推送。
 */
data class MarkItem(
    val id: String,
    val bookId: String,
    val kind: MarkKind,
    val chapterIndex: Int,
    val pos: Int,
    val createdAtMs: Long,
    val dirty: Boolean,
)

/**
 * 同步快照（不可变，外部只读）。
 *
 * @property items 当前标记列表。
 * @property pendingPush 待推送条数（本地 dirty 未清）。
 * @property pendingPull 待拉取条数（远端较本地新且未清）。
 */
data class MarkState(
    val items: List<MarkItem>,
    val pendingPush: Int,
    val pendingPull: Int,
)

/** 事件封闭集合：同步壳层发动作，迁移规则收口在 [SyncMarkHost]。 */
sealed interface SyncMarkEvent {
    /** 本地标记全量载入；pendingPush 按载入项 dirty 口径重算。 */
    data class DataReady(val items: List<MarkItem>) : SyncMarkEvent

    /** 本地数据缺失，携带原因；落 Failed。 */
    data class DataMissing(val reason: String) : SyncMarkEvent

    /** 标记单条置 dirty 并 pendingPush+1；不存在的 id 计 rejected。 */
    data class Mark(val id: String) : SyncMarkEvent

    /** 只对列出的 id 清 dirty；不存在的 id 计 rejected。 */
    data class ClearDirty(val ids: List<String>) : SyncMarkEvent

    /** 合并远端列表：同 id 以 createdAtMs 新者胜，平局取远端。 */
    data class Merge(val remote: List<MarkItem>) : SyncMarkEvent

    /** 复位到空快照（累计统计不清零）。 */
    data object Reset : SyncMarkEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class SyncMarkTag {
    PLAIN,
    REJECTED,
    TIE_REMOTE,
    KEYED_BOOK,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 常规；
 * - [Degraded] 合并出现平局取远端；
 * - [Empty] 无标记；
 * - [Failed] 本地数据缺失落定。
 */
enum class SyncMarkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
