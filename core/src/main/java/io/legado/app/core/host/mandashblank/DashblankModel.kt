package io.legado.app.core.host.mandashblank

/**
 * 书口描墨线：空态识别模型（纯 JVM 整数，不持有平台 / UI 类型，不读系统时钟）。
 *
 * 适用条件：视觉侧只发检查事件，本包只产出不可变快照；类型包内独立声明，
 * 不与其他 mandash 包互相 import。
 */

/**
 * 空态原因封闭集合：[Valid] 三项参数均合法；[LineLengthZero] 线长为零；
 * [PenWidthInvalid] 笔宽非正；[GapZero] 间隙为零。原因非空，不拿 null 兜底。
 */
sealed interface DashblankReason {
    /** 参数齐备且合法，无空态。 */
    data object Valid : DashblankReason

    /** 线长为零：无可描的墨线。 */
    data object LineLengthZero : DashblankReason

    /** 笔宽非法：非正整数无法落墨。 */
    data object PenWidthInvalid : DashblankReason

    /** 间隙为零：相邻墨线将粘连。 */
    data object GapZero : DashblankReason
}

/**
 * 空态结论快照：key 为文案键（Valid 时为空串）；suggestion 为给用户的修复建议；
 * reason 为封闭原因；nowMs 由入参带入。
 */
data class DashblankState(
    val key: String,
    val suggestion: String,
    val reason: DashblankReason,
    val nowMs: Long,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface DashblankEvent {
    /** 检查线长 / 笔宽 / 间隙三项参数落入哪一种空态。 */
    data class Inspect(
        val lineLength: Int,
        val penWidth: Int,
        val gap: Int,
        val nowMs: Long,
    ) : DashblankEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : DashblankEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 参数合法；[BLANK] 命中某一空态；[REJECTED] Failed 状态下拒收；[FAILED] 参数为负。
 */
enum class DashblankMark {
    PLAIN,
    BLANK,
    REJECTED,
    FAILED,
}

/**
 * 宿主显式四态：[Ready] 参数合法；[Degraded] 保留位（本包空态直落 Empty）；
 * [Empty] 尚未检查或命中空态；[Failed] 参数为负。
 */
enum class DashblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
