package io.legado.app.core.host.crackfill

/**
 * 冰裂纹填釉模型（为什么这样做：把填釉量、裂纹总长、千分覆盖率、填满标记与建议量收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：覆盖率（千分比）= 填釉量 × 1000 / 裂纹总长，总长为 0 先判零再除；
 * 填满 = 覆盖率 > 980；溢釉 = 覆盖率 > 1000；建议量 = 补到 980 千分比所需的差额，不为负。
 * 全整数运算，不取浮点。
 */

/**
 * 填釉结果快照（不可变，外部只读）。
 *
 * @property glazeAmount 填釉量；@property crackLength 裂纹总长。
 * @property coveragePerMille 覆盖率（千分比）；@property filled 是否填满。
 * @property overfilled 是否溢釉；@property suggestedAmount 建议补釉量。
 */
data class CrackfillResult(
    val glazeAmount: Int,
    val crackLength: Int,
    val coveragePerMille: Int,
    val filled: Boolean,
    val overfilled: Boolean,
    val suggestedAmount: Int,
)

/** 事件封闭集合：携入填釉量、裂纹总长 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface CrackfillEvent {

    /** 携入填釉量 glazeAmount、裂纹总长 crackLength；nowMs 仅打点不参与填釉判定。 */
    data class FillSet(val glazeAmount: Int, val crackLength: Int, val nowMs: Long) : CrackfillEvent

    /** 复位到未取规格态；累计统计不清零。 */
    data object Reset : CrackfillEvent
}

/** 本包内收口标记：常规 / 溢釉 / 欠釉 / 空态 / 拒入 / 幂等 / 非法 / 复位。 */
enum class CrackfillMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 覆盖率越过 1000 千分比，釉溢过缝。 */
    OVER,

    /** 覆盖率低于 500 千分比，釉未吃满。 */
    UNDER,

    /** 裂纹总长为 0，动作落空态。 */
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

/** 宿主四态：Ready / Degraded（溢釉或欠釉）/ Empty（总长为 0）/ Failed（非法输入）。 */
enum class CrackfillStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
