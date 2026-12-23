package io.legado.app.core.host.shelfrowlabel

/**
 * 书架行标模型：给书架网格每行左侧的分组标签算可见性与折叠态，纯 JVM 纯数据。
 *
 * 适用条件：视觉侧只发事件、本包只产出不可变快照；三包互不 import，类型包内独立声明，
 * 不持有任何平台 / Compose / UI 类型，也不读系统时钟。
 */

/**
 * 单行标签：row 为所在行号，text 为分组名（空白兜底为「其他」），collapsed 为折叠态。
 */
data class RowLabel(
    val row: Int,
    val text: String,
    val collapsed: Boolean,
)

/**
 * 行标快照：labels 按 row 升序排列，visibleRows 为当前可见行数（钳在 [1, 200]）。
 */
data class RowLabelState(
    val labels: List<RowLabel>,
    val visibleRows: Int,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface ShelfRowLabelEvent {
    /** 数据源就绪：传入整份标签列表，Host 重新归并排序。 */
    data class DataReady(val list: List<RowLabel>) : ShelfRowLabelEvent

    /** 切换指定行的折叠态；第 0 行不允许折叠。 */
    data class Toggle(val row: Int) : ShelfRowLabelEvent

    /** 设置当前可见行数。 */
    data class SetVisibleRows(val n: Int) : ShelfRowLabelEvent

    /** 复位：回到无标签快照；累计统计不清零。 */
    data object Reset : ShelfRowLabelEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[DROPPED] 负行号丢弃；[DEDUPED] 同行重复保留先到者；
 * [FILLED] 空白文本兜底；[FORCED_OPEN] 首行被强制展开；[CLAMPED] 可见行数越界被钳；
 * [REJECTED] Toggle 到不存在的行被拒。
 */
enum class LabelMark {
    PLAIN,
    DROPPED,
    DEDUPED,
    FILLED,
    FORCED_OPEN,
    CLAMPED,
    REJECTED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 曾有 dropped / deduped / filled / forcedOpen /
 * clamped；[Empty] 无标签；[Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class LabelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
