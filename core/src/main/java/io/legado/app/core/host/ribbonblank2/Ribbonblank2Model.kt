package io.legado.app.core.host.ribbonblank2

/**
 * 丝带空态纯数据模型（为什么这样做：把丝带长为零、带宽非法、相位缺失三种空态的文案键、建议与原因码
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/** 空态类别：正常 / 丝带长为零 / 带宽非法 / 相位缺失。 */
enum class Blank2Kind {
    /** 长度、带宽、相位均合法，非空态。 */
    None,

    /** 丝带长度为零，无可绘制的尾段。 */
    ZeroLength,

    /** 带宽非正，无法成带。 */
    IllegalWidth,

    /** 摆动相位未提供，无法落位尾摆。 */
    MissingPhase,
}

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kind 空态类别（判据①）。
 * @property copyKey 文案键，交壳层做本地化取值（判据①）。
 * @property suggestion 建议文案键，交壳层给出下一步引导（判据②）。
 * @property reasonCode 原因码：0 正常 / 1 长为零 / 2 带宽非法 / 3 相位缺失（判据③）。
 */
data class Blank2State(
    val kind: Blank2Kind,
    val copyKey: String,
    val suggestion: String,
    val reasonCode: Int,
)

/** 事件封闭集合：评估一次空态 / 复位；回落与幂等规则收口在 [Ribbonblank2Host]。 */
sealed interface Ribbonblank2Event {

    /** 评估当前空态：length 为丝带长，width 为带宽，phasePresent 为相位是否提供，nowMs 为注入时间戳。 */
    data class Assess(val length: Int, val width: Int, val phasePresent: Boolean, val nowMs: Long) : Ribbonblank2Event

    /** 复位到未评估态；累计统计不清零。 */
    data object Reset : Ribbonblank2Event
}

/** 本包内收口标记：常规接受 / 评估非法回落 / 连续相同幂等 / 拒入 / 失败输入。 */
enum class Ribbonblank2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 评估输入触发了回落分支。 */
    INVALID,

    /** 归一后评估结果完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 丝带长度为负等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（带宽非法或相位缺失）/ Empty（长为零）/ Failed。 */
enum class Ribbonblank2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
