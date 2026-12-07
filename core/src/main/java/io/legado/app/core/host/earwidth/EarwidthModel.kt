package io.legado.app.core.host.earwidth

/**
 * 书耳容字模型（为什么这样做：把可写行数、字高、行宽、每行字数与总容字收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：方块字按字高取单字占位宽；每行字数 = 行宽 / 字高，总容字 = 每行字数 × 行数。
 * 全整数运算，字高为 0 先判零再除，不取浮点。
 */

/**
 * 容字结果快照（不可变，外部只读）。
 *
 * @property lines 可写行数；@property charH 字高 px；@property lineW 行宽 px。
 * @property charsPerLine 每行字数；@property totalCapacity 总容字数。
 * @property needShrink 单字占位是否宽过行宽，需缩字。
 */
data class EarwidthResult(
    val lines: Int,
    val charH: Int,
    val lineW: Int,
    val charsPerLine: Int,
    val totalCapacity: Int,
    val needShrink: Boolean,
)

/** 事件封闭集合：携入行数、字高、行宽 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface EarwidthEvent {

    /** 携入可写行数 lines、字高 charH、行宽 lineW；nowMs 仅打点不参与容字判定。 */
    data class SetWidth(val lines: Int, val charH: Int, val lineW: Int, val nowMs: Long) : EarwidthEvent

    /** 复位到未取规格态；累计统计不清零。 */
    data object Reset : EarwidthEvent
}

/** 本包内收口标记：常规 / 需缩字降级 / 空态拒入 / 非法输入 / 幂等 / 复位。 */
enum class EarwidthMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 单字宽过行宽，需缩字。 */
    SHRINK,

    /** 行数 / 字高 / 行宽为 0，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同规格，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（需缩字降级）/ Empty（规格为 0）/ Failed（非法输入）。 */
enum class EarwidthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
