package io.legado.app.core.host.mandashgap

/**
 * 书口描墨线：间隙与笔宽模型（纯 JVM 整数，不持有平台 / UI 类型，不读系统时钟）。
 *
 * 适用条件：视觉侧只发评估事件，本包只产出不可变快照；类型包内独立声明，
 * 不与其他 mandash 包互相 import。
 */

/**
 * 相邻两条墨线的评估参数：gap 为线间间隙，penWidth 为笔宽。
 * 负值在 Host 侧判 Failed；笔宽非正按非法口径处置。
 */
data class DashgapInput(
    val gap: Int,
    val penWidth: Int,
)

/**
 * 粘连结论快照：stuck 为相邻线是否粘连（间隙 ≤ 笔宽）；suggestedGap 为建议间隙；
 * margin 为建议附加边距；nowMs 由入参带入。
 */
data class DashgapState(
    val gap: Int,
    val penWidth: Int,
    val stuck: Boolean,
    val suggestedGap: Int,
    val margin: Int,
    val nowMs: Long,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface DashgapEvent {
    /** 按间隙与笔宽评估是否粘连，并给出建议隙宽。 */
    data class Assess(val gap: Int, val penWidth: Int, val nowMs: Long) : DashgapEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : DashgapEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 间隙充裕；[STUCK] 相邻线粘连；[REJECTED] Failed 状态下拒收；[FAILED] 参数非法。
 */
enum class DashgapMark {
    PLAIN,
    STUCK,
    REJECTED,
    FAILED,
}

/**
 * 宿主显式四态：[Ready] 间隙充裕；[Degraded] 相邻线粘连；
 * [Empty] 尚未评估；[Failed] 参数非法（负值 / 笔宽非正）。
 */
enum class DashgapStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
