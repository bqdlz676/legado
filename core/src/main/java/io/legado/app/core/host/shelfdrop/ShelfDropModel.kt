package io.legado.app.core.host.shelfdrop

/**
 * 下拉浮层条目。
 *
 * @param id 条目唯一标识
 * @param label 展示文案
 * @param enabled 是否可选；禁选项不进多选集合，点击不动作
 */
data class DropItem(
    val id: String,
    val label: String,
    val enabled: Boolean,
)

/**
 * 下拉浮层只读快照。
 *
 * @param expanded 是否展开；Close 只翻此标志，[selected] 保留
 * @param items 当前条目列表
 * @param selected 已勾选条目 id 集合
 * @param anchorY 浮层锚点纵坐标（px，由视觉层传参，状态机不取系统时间 / 坐标）
 */
data class DropState(
    val expanded: Boolean,
    val items: List<DropItem>,
    val selected: Set<String>,
    val anchorY: Int,
)

/**
 * 下拉浮层状态机输入事件封闭集合。
 */
sealed interface DropEvent {

    /** 打开浮层：记录锚点与条目；零条目直接进 Empty。 */
    data class Open(
        val anchorY: Int,
        val items: List<DropItem>,
    ) : DropEvent

    /** 关闭浮层：只清展开态，保留勾选。 */
    data object Close : DropEvent

    /** 勾选 / 取消勾选一条；命中禁用项不动作。 */
    data class ToggleItem(
        val id: String,
    ) : DropEvent

    /** 单选：只留指定一条。 */
    data class SelectSingle(
        val id: String,
    ) : DropEvent

    /** 全选：只选可选项，禁选项不进集合。 */
    data object SelectAll : DropEvent

    /** 清空勾选。 */
    data object Clear : DropEvent

    /** 数据缺失：进入 Failed 态，携带可读原因。 */
    data class DataMissing(
        val reason: String,
    ) : DropEvent
}
