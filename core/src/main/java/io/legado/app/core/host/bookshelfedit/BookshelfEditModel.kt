package io.legado.app.core.host.bookshelfedit

/**
 * 书架批量编辑状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 事件、标记与状态枚举，不引用同批另外两包（pageturneffect / notepanel）。
 *
 * 主线：选择与搬组迁移收口在
 * [io.legado.app.core.host.bookshelfedit.BookshelfEditHost]，外部只消费不可变 [EditState]。
 */

/** 编辑模式：NONE 浏览 / SELECT 点选 / MOVE 待搬组。 */
enum class EditMode {
    /** 浏览态，不接收选择操作。 */
    NONE,

    /** 点选态，可逐条勾选或全选。 */
    SELECT,

    /** 搬组态，目标组已确定，可提交搬组。 */
    MOVE,
}

/**
 * 书架行。
 *
 * @property id 行唯一标识。
 * @property title 书名，不参与判定。
 * @property groupId 所在分组；未分组为 null。
 */
data class ShelfRow(
    val id: String,
    val title: String,
    val groupId: String?,
)

/**
 * 编辑面板快照（不可变）。
 *
 * @property mode 当前编辑模式。
 * @property selected 已勾选行 id 集合。
 * @property targetGroup 搬组目标分组；非搬组态为 null。
 * @property moveOps 最近一次成功提交产出的搬组操作（id → targetGroup）。
 */
data class EditState(
    val mode: EditMode,
    val selected: Set<String>,
    val targetGroup: String?,
    val moveOps: List<Pair<String, String>>,
)

/** 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [EditState]。 */
sealed interface ShelfEditEvent {
    /** 从浏览态进入点选态。 */
    data object EnterSelect : ShelfEditEvent

    /** 勾选 / 取消勾选一行；NONE 态拒绝。 */
    data class ToggleSelect(val id: String) : ShelfEditEvent

    /** 全选；上限 [BookshelfEditHost.SELECT_ALL_LIMIT]，超出部分不选。 */
    data object SelectAll : ShelfEditEvent

    /** 清空选择，模式不变。 */
    data object ClearSelect : ShelfEditEvent

    /** 确定搬组目标分组；要求选择非空，进入 MOVE 态。 */
    data class BeginMove(val groupId: String) : ShelfEditEvent

    /** 提交搬组；要求 MOVE 态、选择非空、目标组非空。 */
    data object CommitMove : ShelfEditEvent

    /** 退出编辑：清空选择并回 NONE。 */
    data object ExitEdit : ShelfEditEvent
}

/** 事件处置标记：最近一次事件被 Host 如何收口。 */
enum class EditMark {
    /** 常规落账。 */
    PLAIN,

    /** 事件被拒绝（NONE 态勾选 / 条件不足提交等）。 */
    REJECTED,

    /** 全选超出上限，超出部分未选。 */
    CLAMPED,

    /** 入参非法，已落 Failed。 */
    INVALID,
}

/** 宿主显式状态：Ready / Degraded（全选有截断）/ Empty（无可编辑项）/ Failed（不可解释的坏状态）。 */
enum class EditStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
