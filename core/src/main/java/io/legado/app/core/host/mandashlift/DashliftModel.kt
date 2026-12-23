package io.legado.app.core.host.mandashlift

/**
 * 书口描墨线：抬笔分段模型（纯 JVM 整数，不持有平台 / UI 类型，不读系统时钟）。
 *
 * 适用条件：视觉侧只发规划事件，本包只产出不可变快照；类型包内独立声明，
 * 不与其他 mandash 包互相 import。
 */

/**
 * 分段规划参数：liftCount 为抬笔次数，totalLength 为线总长。
 * 负值在 Host 侧判 Failed；总长为零按空态处置。
 */
data class DashliftInput(
    val liftCount: Int,
    val totalLength: Int,
)

/**
 * 分段结论快照：segmentCount 为段数（抬笔数 + 1）；avgSegment 为平均段长（整数除法）；
 * fragmented 为是否过碎（平均段长低于目标下限）；suggestedLifts 为建议抬笔数；
 * nowMs 由入参带入。
 */
data class DashliftState(
    val liftCount: Int,
    val totalLength: Int,
    val segmentCount: Int,
    val avgSegment: Int,
    val fragmented: Boolean,
    val suggestedLifts: Int,
    val nowMs: Long,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface DashliftEvent {
    /** 按抬笔次数与总长评估平均段长，并给出建议抬笔数。 */
    data class Plan(val liftCount: Int, val totalLength: Int, val nowMs: Long) : DashliftEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : DashliftEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 段长充裕；[FRAGMENTED] 段路过碎；[REJECTED] Failed 状态下拒收；[FAILED] 参数非法。
 */
enum class DashliftMark {
    PLAIN,
    FRAGMENTED,
    REJECTED,
    FAILED,
}

/**
 * 宿主显式四态：[Ready] 段长充裕；[Degraded] 段路过碎；
 * [Empty] 尚未规划或总长为零；[Failed] 参数非法（负值）。
 */
enum class DashliftStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
