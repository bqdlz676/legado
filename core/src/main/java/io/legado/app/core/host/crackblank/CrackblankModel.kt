package io.legado.app.core.host.crackblank

/**
 * 冰裂纹空态模型（为什么这样做：把主裂为 0、分叉非法、线宽为 0 三种空态收口成文案键与建议快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：kind 0 = 主裂为 0；kind 1 = 分叉非法；kind 2 = 线宽为 0；
 * value 为伴随数值（长度 / 角度 / 线宽），仅回显入快照，不参与空态选择；文案键与建议只按 kind 取。
 * 全整数，不取浮点。
 */

/**
 * 空态结果快照（不可变，外部只读）。
 *
 * @property kind 空态编号 0/1/2；@property textKey 文案键。
 * @property suggestion 接线侧建议；@property hintValue 伴随数值回显。
 */
data class CrackblankResult(
    val kind: Int,
    val textKey: String,
    val suggestion: String,
    val hintValue: Int,
)

/** 事件封闭集合：携入空态编号、伴随值 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface CrackblankEvent {

    /** 携入空态编号 kind、伴随值 value；nowMs 仅打点不参与空态判定。 */
    data class ShowBlank(val kind: Int, val value: Int, val nowMs: Long) : CrackblankEvent

    /** 复位到未取空态；累计统计不清零。 */
    data object Reset : CrackblankEvent
}

/** 本包内收口标记：常规 / 伴随值越界降级 / 空态 / 拒入 / 幂等 / 非法 / 复位。 */
enum class CrackblankMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 伴随值为负，文案保留但标记降级。 */
    DEGRADED,

    /** 尚未携入空态，初始落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同空态，状态未改。 */
    IDEMPOTENT,

    /** 非法空态编号进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（伴随值越界）/ Empty（未携入）/ Failed（编号非法）。 */
enum class CrackblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
