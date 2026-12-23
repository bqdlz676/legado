package io.legado.app.core.host.ribbonplace

/**
 * 书签拖放落点纯数据模型（为什么这样做：把拖拽点到目标百分比、章节吸附的折算收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，只做整数比例与最近邻比较，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 一次落点结果（不可变，外部只读）。
 *
 * @property permille 目标位置百分比（千分比 0–1000）= dragY × 1000 / pageH（判据③）。
 * @property anchorIndex 吸附到的章节锚点序号；未吸附为 -1（判据④）。
 * @property snapped 是否落在吸附半径内（判据④）。
 * @property rawY 钳位后的拖拽点纵向位置。
 * @property snappedY 吸附落点；未吸附时等于 rawY。
 */
data class PlaceResult(
    val permille: Int,
    val anchorIndex: Int,
    val snapped: Boolean,
    val rawY: Int,
    val snappedY: Int,
)

/**
 * 落点快照（不可变，外部只读）。
 *
 * @property pageH 当前绑定页高；未绑定为 0。
 * @property hasResult 是否已有过落点；未有过为 Empty（判据⑥）。
 * @property result 最近一次落点结果；[hasResult] 为 false 时各项为零值哨兵。
 */
data class PlaceState(
    val pageH: Int,
    val hasResult: Boolean,
    val result: PlaceResult,
)

/** 事件封闭集合：绑页高 / 落下拖拽点 / 设章节锚点 / 复位；钳位、过滤与拒入规则收口在 [RibbonplaceHost]。 */
sealed interface RibbonplaceEvent {

    /** 绑定当前页高；pageH <= 0 判非法输入进 Failed（判据①）。 */
    data class Bind(val pageH: Int, val nowMs: Long) : RibbonplaceEvent

    /** 落下拖拽点；dragY 钳到 [0, pageH]，再折算百分比并就近吸附（判据②③④）。 */
    data class Drop(val dragY: Int, val nowMs: Long) : RibbonplaceEvent

    /** 设章节锚点表；超出 [0, pageH] 的锚点被过滤并计 invalid（判据⑤）。 */
    data class SetAnchors(val anchors: List<Int>, val nowMs: Long) : RibbonplaceEvent

    /** 复位到未绑页、无落点态；累计统计不清零。 */
    data object Reset : RibbonplaceEvent
}

/** 本包内收口标记：常规接受 / 位置钳制 / 锚点非法过滤 / 连续相同幂等 / 拒入 / 失败输入。 */
enum class RibbonplaceMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 拖拽点越界被钳回。 */
    CLAMPED,

    /** 锚点超出页范围被过滤。 */
    INVALID,

    /** 归一后落点完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 页高非正等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / invalid）/ Empty（未有落点）/ Failed。 */
enum class RibbonplaceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
