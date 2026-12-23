package io.legado.app.core.host.ribbontail

/**
 * 丝带尾摆纯几何数据模型（为什么这样做：把丝带长度、摆动相位与末端偏移、折点数、最大偏移量
 * 收口成不可变整数快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 尾摆几何快照（不可变，外部只读）。
 *
 * @property length 丝带长度，整数像素。
 * @property phaseDeg 归一后的摆动相位，0–359 整数度。
 * @property endOffsetX 末端水平偏移，整数像素，向右为正。
 * @property endOffsetY 末端竖直偏移，整数像素，向下为正。
 * @property foldCount 丝带上的折点数，0–12。
 * @property maxOffset 末端可达的最大偏移量，等于丝带长度。
 */
data class TailSnapshot(
    val length: Int,
    val phaseDeg: Int,
    val endOffsetX: Int,
    val endOffsetY: Int,
    val foldCount: Int,
    val maxOffset: Int,
)

/** 事件封闭集合：评估一次尾摆几何 / 复位；回落与幂等规则收口在 [RibbontailHost]。 */
sealed interface RibbontailEvent {

    /** 评估当前尾摆：length 为丝带长度，phaseDeg 为摆动相位度，nowMs 为注入时间戳。 */
    data class Assess(val length: Int, val phaseDeg: Int, val nowMs: Long) : RibbontailEvent

    /** 复位到未评估态；累计统计不清零。 */
    data object Reset : RibbontailEvent
}

/** 本包内收口标记：常规接受 / 评估非法回落 / 连续相同幂等 / 拒入 / 失败输入。 */
enum class RibbontailMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 评估输入触发了回落分支（过短或相位越界已归一）。 */
    INVALID,

    /** 归一后几何结果完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 丝带长度为负等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（过短或相位越界）/ Empty（长度为零）/ Failed。 */
enum class RibbontailStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
