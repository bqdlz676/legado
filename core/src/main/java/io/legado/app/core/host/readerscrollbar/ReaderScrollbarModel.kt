package io.legado.app.core.host.readerscrollbar

/**
 * 阅读器滚动条状态机模型（长文滚动条的可见性、拖动与边界位置）。
 *
 * 边界：本包只产出状态快照与事件封闭集合，纯 JVM 纯数据，不持有任何平台 / Compose /
 * UI 类型；本包不读系统时钟，不引入 java.io / java.nio。三包互不 import，类型包内独立声明。
 */

/**
 * 滚动位置与拖动快照。
 *
 * @property contentHeight 内容总高度（像素）；未测量为 0。
 * @property viewportHeight 视口高度（像素）；未测量为 0。
 * @property offset 当前滚动偏移（像素），恒钳在 [0, contentHeight - viewportHeight]。
 * @property thumbVisible 滑块是否可见；内容不高于视口时为 false。
 * @property dragging 是否处于拖动中；拖动期间 [ScrollbarEvent.Scroll] 事件被忽略。
 */
data class ScrollbarState(
    val contentHeight: Int,
    val viewportHeight: Int,
    val offset: Int,
    val thumbVisible: Boolean,
    val dragging: Boolean,
)

/**
 * 事件封闭集合：视觉侧只发动作，Host 只认这一集合，外部不得就地改状态。
 */
sealed interface ScrollbarEvent {
    /** 布局测量完成：内容高度与视口高度（像素）。 */
    data class Measure(val content: Int, val viewport: Int) : ScrollbarEvent

    /** 编程式滚动到指定偏移（像素）；拖动中被忽略。 */
    data class Scroll(val offset: Int) : ScrollbarEvent

    /** 手指按住滑块，进入拖动。 */
    data object BeginDrag : ScrollbarEvent

    /** 拖动到指定偏移（像素）。 */
    data class DragTo(val offset: Int) : ScrollbarEvent

    /** 抬手结束拖动。 */
    data object EndDrag : ScrollbarEvent

    /** 复位到未测量初始快照；累计统计不清零。 */
    data object Reset : ScrollbarEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 拖动中滚动 / 未测量被驳回；[CLAMPED] 偏移越界被钳制；
 * [GUARD] 内容高度为 0，除零防护按 1 计；[HIDDEN] 内容不高于视口，滑块隐藏。
 */
enum class ScrollbarMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    GUARD,
    HIDDEN,
}

/**
 * 宿主四态：必须显式落态。
 * [Ready] 常规滚动；[Degraded] 曾有越界钳制或除零防护；[Empty] 未测量；
 * [Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class ScrollbarStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
