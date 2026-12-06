package io.legado.app.core.host.readingapron

/**
 * 阅读围裙台纯数据模型（为什么这样做：把台面深与台沿高折算的伏案支撑、屈背状态
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 围裙台规格（不可变，外部只读）。
 *
 * @property counterDepthMm 台面深（mm），钳到 [300, 900]，越界计 clamped（判据①）。
 * @property apronHeightMm 台沿高（mm），钳到 [0, 200]，越界计 clamped（判据②）。
 */
data class ApronSpec(
    val counterDepthMm: Float,
    val apronHeightMm: Float,
)

/**
 * 围裙台状态快照（不可变，外部只读）。
 *
 * @property spec 当前围裙台规格。
 * @property support 伏案支撑 = min(1, depth/900 × 0.6 + height/200 × 0.4)，钳到 [0, 1]（判据③）。
 * @property stooping 支撑 < 0.3 时为 true，计 stooping（判据④）。
 */
data class ApronState(
    val spec: ApronSpec,
    val support: Float,
    val stooping: Boolean,
)

/** 事件封闭集合：书案侧发动作，台深 / 台沿高钳制与屈背判定规则收口在 [ReadingapronHost]。 */
sealed interface ReadingapronEvent {

    /** 设台面深（mm）；钳到 [300, 900]，越界计 clamped（判据①⑤）。 */
    data class SetDepth(val d: Float) : ReadingapronEvent

    /** 设台沿高（mm）；钳到 [0, 200]，越界计 clamped（判据②⑤）。 */
    data class SetApron(val h: Float) : ReadingapronEvent

    /** 复位到未设台深态；累计统计不清零。 */
    data object Reset : ReadingapronEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 屈背 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ReadingapronMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 台深或台沿高越界被钳回区间。 */
    CLAMPED,

    /** 支撑低于阈值，伏案屈背。 */
    STOOPING,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / stooping）/ Empty（未设台深）/ Failed。 */
enum class ReadingapronStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
