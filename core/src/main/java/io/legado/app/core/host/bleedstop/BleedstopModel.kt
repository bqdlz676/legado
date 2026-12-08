package io.legado.app.core.host.bleedstop

/**
 * 渗化定型纯数据模型（为什么这样做：吸收时间进度与外部传入 nowMs 折算当前半径、
 * 是否定型与剩余毫秒的不可变快照；适用条件：纯 JVM 调度层，不读系统时钟，只收整数与 Long，
 * 不持有平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 定型输入规格（不可变，外部只读）。
 *
 * @property startMs 吸收起始毫秒戳（外部传入，判据①）。
 * @property totalMs 吸收总时长毫秒，必须大于 0（判据②）。
 * @property maxRadius 完全定型时的最大半径（判据③）。
 */
data class StopSpec(
    val startMs: Long,
    val totalMs: Long,
    val maxRadius: Int,
)

/**
 * 定型结果快照（不可变，外部只读）。
 *
 * @property spec 当前输入规格；未开始时起始 0、总时长 0、最大半径 0（判据⑥ Empty 口径）。
 * @property nowMs 本次观测的外部毫秒戳（不读系统时钟，判据①）。
 * @property elapsedMs 已吸收时长，负数钳到 0（判据④）。
 * @property radius 当前半径 = 最大半径 × 进度 / 总时长（判据⑤）。
 * @property settled 是否定型：已过 800ms 阈或已达总时长（判据⑥）。
 * @property remainingMs 未定型时距定型的剩余毫秒；定型后恒 0（判据⑥）。
 */
data class StopState(
    val spec: StopSpec,
    val nowMs: Long,
    val elapsedMs: Long,
    val radius: Int,
    val settled: Boolean,
    val remainingMs: Long,
)

/** 事件封闭集合：定型发动作，进度折算与定型判定收口在 [BleedstopHost]。 */
sealed interface StopEvent {

    /** 开始一段吸收；总时长必须大于 0，否则进 Failed。 */
    data class Begin(val startMs: Long, val totalMs: Long, val maxRadius: Int) : StopEvent

    /** 观测当前进度；nowMs 由调用方传入，Host 不读系统时钟。 */
    data class Observe(val nowMs: Long) : StopEvent

    /** 主动置坏：上游给出无法收口的输入，进 Failed 态。 */
    data class Invalidate(val reason: String) : StopEvent

    /** 复位到未开始态；累计统计不清零。 */
    data object Reset : StopEvent
}

/** 本包内收口标记：常规接受 / 已定型 / 同戳幂等 / 空态拒入 / 时钟倒退 / 置坏进 Failed。 */
enum class StopMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 本次观测已达到定型条件。 */
    SETTLED,

    /** 连续同一毫秒戳，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 观测戳早于起始戳，时钟倒退。 */
    CLOCK_BACKWARD,

    /** 主动置坏进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（出现过时钟倒退）/ Empty（未开始）/ Failed。 */
enum class StopStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
