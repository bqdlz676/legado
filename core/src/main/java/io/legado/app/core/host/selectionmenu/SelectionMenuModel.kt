package io.legado.app.core.host.selectionmenu

/**
 * 长按选中文本菜单状态机模型（阅读器选词菜单）。
 *
 * 边界：本包只产出状态快照与事件封闭集合，纯 JVM 纯数据，不持有任何平台 / Compose /
 * UI 类型；视觉侧只消费 [MenuState] 并把点击翻译成 [SelectionEvent]，迁移规则收口在
 * [SelectionMenuHost]。三包互不 import，本包的 [MenuAction] / [SelectionStage] 均在
 * 包内独立声明，不跨包引用。
 */

/** 菜单动作项：复制 / 高亮 / 批注 / 分享 / 搜索。 */
enum class MenuAction {
    COPY,
    HIGHLIGHT,
    NOTE,
    SHARE,
    SEARCH,
}

/**
 * 选中片段快照。
 *
 * @property text 原始选中文本；Host 入库前首尾 trim，trim 后为空则不弹菜单。
 * @property start 起点字符下标；大于 [end] 时 Host 自动交换。
 * @property end 终点字符下标。
 * @property rectBottomPx 选中矩形底边距视口顶的像素距离；小于 Host 翻转阈值时菜单朝下弹出。
 */
data class Selection(
    val text: String,
    val start: Int,
    val end: Int,
    val rectBottomPx: Int,
)

/**
 * 菜单状态快照：当前选中片段（无选中为 null）/ 菜单是否可见 / 当前可用动作有序列表。
 */
data class MenuState(
    val selection: Selection?,
    val visible: Boolean,
    val actions: List<MenuAction>,
)

/**
 * 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
 */
sealed interface SelectionEvent {
    /** 新的选中文段。 */
    data class Select(val sel: Selection) : SelectionEvent

    /** 清除当前选中并收起菜单。 */
    data object Clear : SelectionEvent

    /** 点击菜单上的某个动作项。 */
    data class TapAction(val action: MenuAction) : SelectionEvent

    /** 收窄可用动作集合；只能收窄，不能把已移除的动作再扩回来。 */
    data class SetAvailable(val actions: List<MenuAction>) : SelectionEvent

    /** 回到初始空选状态，可用动作集合复位为全集。 */
    data object Reset : SelectionEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 空文本 / 不可用动作被拒；[DEDUP] 同文本同区间重复选中；
 * [SWAPPED] 端点 start>end 已自动交换；[FLIPPED] 上方空间不足菜单朝下弹出；[INVALID] 落点非法。
 */
enum class Mark {
    PLAIN,
    REJECTED,
    DEDUP,
    SWAPPED,
    FLIPPED,
    INVALID,
}

/**
 * 宿主四态：必须显式落态，禁止用 null 代替状态。
 * [Ready] 常规选中；[Degraded] 本次选中伴随端点交换或菜单翻转；
 * [Empty] 无选中；[Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class SelectionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
