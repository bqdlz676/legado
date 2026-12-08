package io.legado.app.core.host.ribbonsway

/**
 * 丝带摆动阻尼纯几何数据模型（为什么这样做：把时间进度、阻尼与当前摆角、角速度、静止标记
 * 收口成不可变整数快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 摆动快照（不可变，外部只读）。
 *
 * @property amplitude 初始摆幅，整数度。
 * @property periodMs 单摆周期，整数毫秒。
 * @property elapsedMs 距起始时刻的已过时长，整数毫秒；未到起始时刻为负。
 * @property currentAngle 当前摆角，整数度，向左为负向右为正。
 * @property angularVelocity 角速度代理值，整数度，余弦半周方向带符号。
 * @property static 摆角与角速度都落在 2 度阈内即视为静止。
 */
data class SwaySnapshot(
    val amplitude: Int,
    val periodMs: Long,
    val elapsedMs: Long,
    val currentAngle: Int,
    val angularVelocity: Int,
    val static: Boolean,
)

/** 事件封闭集合：评估一次摆动 / 复位；回落与幂等规则收口在 [RibbonswayHost]。 */
sealed interface RibbonswayEvent {

    /** 评估当前摆动：startMs 为起始时间戳，nowMs 为注入时间戳，amplitude 为摆幅度，damping 为百分比阻尼 0–100，periodMs 为周期毫秒。 */
    data class Assess(
        val startMs: Long,
        val nowMs: Long,
        val amplitude: Int,
        val damping: Int,
        val periodMs: Long,
    ) : RibbonswayEvent

    /** 复位到未评估态；累计统计不清零。 */
    data object Reset : RibbonswayEvent
}

/** 本包内收口标记：常规接受 / 评估非法回落 / 连续相同幂等 / 拒入 / 失败输入。 */
enum class RibbonswayMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 评估输入触发了回落分支（未到起始时刻）。 */
    INVALID,

    /** 归一后几何结果完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 摆幅 / 阻尼 / 周期非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（未到起始时刻）/ Empty（摆幅为零）/ Failed。 */
enum class RibbonswayStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
