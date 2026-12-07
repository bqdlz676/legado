package io.legado.app.core.host.framecorner

/**
 * 角饰占比模型（为什么这样做：把角饰边长、框宽与千分比占比收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：占比（千分比）= 角饰边长 × 1000 / 框宽；框宽为除数，取参前先判零；
 * 占比超过阈值即判定挤线；建议边长按阈值千分比对框宽反推。
 */

/**
 * 角饰结果快照（不可变，外部只读）。
 *
 * @property cornerLen 角饰边长；@property frameW 框宽。
 * @property ratioPermille 千分比占比；@property crowded 是否挤线。
 * @property suggestedLen 建议角饰边长。
 */
data class CornerResult(
    val cornerLen: Int,
    val frameW: Int,
    val ratioPermille: Int,
    val crowded: Boolean,
    val suggestedLen: Int,
)

/** 事件封闭集合：携入角饰边长与框宽 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FrameCornerEvent {

    /** 携入角饰边长 cornerLen 与框宽 frameW；nowMs 为接线侧时间戳，仅打点不参与判定。 */
    data class SetCorner(val cornerLen: Int, val frameW: Int, val nowMs: Long) : FrameCornerEvent

    /** 复位到无角饰态；累计统计不清零。 */
    data object Reset : FrameCornerEvent
}

/** 本包内收口标记：常规 / 挤线 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FrameCornerMark {

    /** 常规接受，角饰不挤线。 */
    PLAIN,

    /** 占比过挤，转降级建议收短角饰。 */
    CROWDED,

    /** 尚无角饰信息，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同边长，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（角饰不挤线）/ Degraded（挤线）/ Empty（尚无角饰）/ Failed（非法输入）。 */
enum class FrameCornerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
