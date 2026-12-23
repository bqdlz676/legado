package io.legado.app.core.host.shelpinnacle

/**
 * 书架尖塔顶纯数据模型（为什么这样做：把塔级数与收分率归一后的塔势高耸、失衡判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 尖塔顶规格（不可变，外部只读）。
 *
 * @property tierCount 塔级数，钳到 [1, 8]，越界计 clamped（判据①）。
 * @property taperRatio 收分率，钳到 [0.1, 1]，越界计 clamped（判据②）。
 */
data class PinnacleSpec(
    val tierCount: Int,
    val taperRatio: Float,
)

/**
 * 尖塔顶状态快照（不可变，外部只读）。
 *
 * @property spec 当前塔级数与收分率；未设塔级时塔级取下限、收分率取下限（判据⑥ Empty）。
 * @property soaring 塔势高耸归一值 = min(1, 塔级/8×0.5 + 收分率×0.5)，钳到 [0, 1]（判据③）。
 * @property unstable 是否失衡；收分率 > 0.85 为 true（判据④）。
 */
data class PinnacleState(
    val spec: PinnacleSpec,
    val soaring: Float,
    val unstable: Boolean,
)

/** 事件封闭集合：排版侧发动作，尖塔顶规则收口在 [ShelpinnacleHost]。 */
sealed interface ShelpinnacleEvent {

    /** 设塔级数；越界钳到 [1, 8]，同塔级同收分率幂等（判据①⑤）。 */
    data class SetTiers(val n: Int) : ShelpinnacleEvent

    /** 设收分率；越界钳到 [0.1, 1]，同塔级同收分率幂等（判据②⑤）。 */
    data class SetTaper(val r: Float) : ShelpinnacleEvent

    /** 复位到未设塔级态；累计统计不清零。 */
    data object Reset : ShelpinnacleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失衡 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ShelpinnacleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 塔级或收分率越界被钳回。 */
    CLAMPED,

    /** 收分率越过失衡闸门，塔身失衡。 */
    UNSTABLE,

    /** 连续同塔级同收分率，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / unstable）/ Empty（未设塔级）/ Failed。 */
enum class ShelpinnacleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
