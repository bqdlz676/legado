package io.legado.app.core.host.backupselect

/** 备份选择状态机模型：纯 JVM 纯数据，选择集合以条目 id 为键，不引平台类型。 */

/** 可选项；selectable 为 false 时不参与全选/反选/单项切换。 */
data class SelectItem(
    val id: String,
    val label: String,
    val selectable: Boolean,
)

/** 选择快照：选中 id 序、选中数、总条目数、可选项数、可否开始与不可开始原因。 */
data class SelectSnapshot(
    val selectedIds: List<String>,
    val selectedCount: Int,
    val totalCount: Int,
    val selectableCount: Int,
    val canStart: Boolean,
    val reason: String,
)

/** 宿主四态：Ready 选择就绪；Degraded 操作被忽略或无可选项；Empty 无源；Failed 装载非法。 */
sealed interface SelectStage {

    data object Ready : SelectStage

    data object Degraded : SelectStage

    data object Empty : SelectStage

    data object Failed : SelectStage
}

/** 判定标记：Ok 正常；Degraded 忽略非法操作；EmptySource 无源；NoSelectable 无可选项；NotFound id 未命中。 */
enum class SelectMark {

    Ok,
    Degraded,
    EmptySource,
    NoSelectable,
    NotFound,
}

/** 状态机输入事件封闭集合；不持有时钟，条目集由 Load 灌入。 */
sealed interface SelectEvent {

    /** 装载条目，清空既有选择。 */
    data class Load(
        val items: List<SelectItem>,
    ) : SelectEvent

    /** 全选：仅勾选可选项。 */
    data object SelectAll : SelectEvent

    /** 清空全部勾选。 */
    data object DeselectAll : SelectEvent

    /** 反选：可选项逐一翻转，不可选项保持未选。 */
    data object Invert : SelectEvent

    /** 单项切换；id 未命中记 NotFound，不可选项记 Degraded。 */
    data class Toggle(
        val id: String,
    ) : SelectEvent

    /** 复位：清空条目与选择。 */
    data object Reset : SelectEvent
}

/** 选择回执：当前快照 + 判定标记 + 可读原因；无原因给空串。 */
data class SelectResult(
    val snapshot: SelectSnapshot,
    val mark: SelectMark,
    val reason: String,
)
