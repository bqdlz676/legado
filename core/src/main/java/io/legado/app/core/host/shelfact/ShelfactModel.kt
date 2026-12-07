package io.legado.app.core.host.shelfact

/**
 * 书架操作可用性模型：按选中数量与书状态（读过 / 未读 / 已缓存）算各动作可用与禁用原因。
 * 纯 JVM 纯数据，不接 Compose / 平台类型，不读系统时钟。
 */

/**
 * 单本选中书：read 为是否读过，cached 为是否已缓存到本地。
 */
data class ShelfActBook(
    val read: Boolean,
    val cached: Boolean,
)

/**
 * 可被批量触发的书架动作。
 */
enum class ShelfAction {
    DELETE,
    MOVE,
    CACHE,
    UNCACHE,
    MARK_READ,
}

/**
 * 单动作闸口：enabled 为是否可用，reason 为禁用原因文案键（可用时为空串）。
 */
data class ActionGate(
    val action: ShelfAction,
    val enabled: Boolean,
    val reason: String,
)

/**
 * 操作可用性快照：selectedCount 为选中数量，books 为选中书目，gates 为各动作闸口。
 */
data class ShelfactState(
    val selectedCount: Int,
    val books: List<ShelfActBook>,
    val gates: List<ActionGate>,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface ShelfactEvent {
    /** 选中就绪：传入选中书目与选中数量。 */
    data class SelectionReady(val books: List<ShelfActBook>, val selectedCount: Int) : ShelfactEvent

    /** 复位：回到空选快照；累计统计不清零。 */
    data object Reset : ShelfactEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[EMPTY_SELECTION] 空选禁用；[ALL_CACHED] 全部已缓存无需再缓存；
 * [NONE_CACHED] 没有已缓存书无需摘缓存；[ALL_READ] 全部已读无需标记；[INVALID] 数量非法。
 */
enum class ActMark {
    PLAIN,
    EMPTY_SELECTION,
    ALL_CACHED,
    NONE_CACHED,
    ALL_READ,
    INVALID,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 存在数据条件导致的禁用；[Empty] 空选；
 * [Failed] 选中数量非法。
 */
enum class ActStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
