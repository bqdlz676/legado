package io.legado.app.core.host.scrollbeat

/**
 * 滚动节奏状态机模型（阅读器翻页 / 长文滚动的速度与边界状态）。
 *
 * 边界：本包只产出状态快照与事件封闭集合，纯 JVM 纯数据，不持有任何平台 / Compose /
 * UI 类型；时间毫秒值由事件携带传入，本包不读系统时钟。三包互不 import，类型包内独立声明。
 */

/**
 * 滚动位置快照。
 *
 * @property offsetPx 当前滚动偏移（像素），钳在 [0, maxPx]。
 * @property velocityPx 当前速度（像素 / 毫秒）；到达边界立即清零，不回弹。
 * @property atTop 是否贴顶（offsetPx == 0）。
 * @property atBottom 是否贴底（offsetPx == maxPx）。
 */
data class BeatState(
    val offsetPx: Int,
    val velocityPx: Float,
    val atTop: Boolean,
    val atBottom: Boolean,
)

/**
 * 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
 */
sealed interface BeatEvent {
    /** 手指拖动：增量像素与本帧时长（毫秒）。 */
    data class Drag(val deltaPx: Int, val dtMs: Int) : BeatEvent

    /** 抬手结束拖动。 */
    data object Release : BeatEvent

    /** 甩动：进入惯性滚动，初速度像素 / 毫秒。 */
    data class Fling(val velocityPx: Float) : BeatEvent

    /** 帧节拍：当前时刻毫秒值（外部时钟传入）与本帧时长（毫秒）。 */
    data class Tick(val nowMs: Long, val dtMs: Int) : BeatEvent

    /** 布局完成：可滚范围上限像素。 */
    data class Clamp(val maxPx: Int) : BeatEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] dtMs=0 速度不更新；[CLAMPED] 偏移越界被钳制；
 * [OVERSCROLL] 越过边界回弹限位；[SETTLED] 惯性衰减到阈值内停止；
 * [STOPPED] 到达边界立即清速度；[INVALID] 落点非法。
 */
enum class BeatMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    OVERSCROLL,
    SETTLED,
    STOPPED,
    INVALID,
}

/**
 * 宿主四态：必须显式落态。
 * [Ready] 常规滚动；[Degraded] 曾有越界 overscroll；[Empty] 未布局（maxPx=0）；
 * [Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class BeatStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
