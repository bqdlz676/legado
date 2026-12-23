package io.legado.app.core.host.scrollshadow

/**
 * 滚动投影模型：阅读页滚动时在顶部 / 底部投出的渐隐阴影强度，纯 JVM 纯数据。
 *
 * 适用条件：视觉侧只发事件、本包只产出不可变快照；三包互不 import，类型包内独立声明，
 * 不持有任何平台 / Compose / UI 类型，也不读系统时钟。
 */

/**
 * 双边阴影强度：top 为顶部投影，bottom 为底部投影，取值均在 [0,1]。
 */
data class ShadowEdge(
    val top: Float,
    val bottom: Float,
)

/**
 * 滚动快照：offset 为当前偏移（钳在 [0, maxOffset]），maxOffset 为可滚范围上限，
 * edge 为按当前位置算出的双边阴影。
 */
data class ScrollState(
    val offset: Float,
    val maxOffset: Float,
    val edge: ShadowEdge,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface ScrollShadowEvent {
    /** 布局完成：设置可滚范围上限。 */
    data class SetMax(val max: Float) : ScrollShadowEvent

    /** 直接滚动到指定偏移。 */
    data class ScrollTo(val offset: Float) : ScrollShadowEvent

    /** 增量滚动：在当前偏移上累加 delta。 */
    data class Nudge(val delta: Float) : ScrollShadowEvent

    /** 复位：回到未设 max 快照；累计统计不清零。 */
    data object Reset : ScrollShadowEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 未设 max 时滚动被拒；[CLAMPED] 偏移越界被钳；
 * [REMAPPED] 上限变化后偏移按比例重映射。
 */
enum class ShadowMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    REMAPPED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 曾有 clamped / remapped；
 * [Empty] 未设 max；[Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class ShadowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
