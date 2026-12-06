package io.legado.app.core.host.readingpulpit

/**
 * 阅读讲经台纯数据模型（为什么这样做：把台面倾角与扶手高折算成诵读舒适度与是否压腕的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 讲经台规格（不可变，外部只读）。
 *
 * @property topTiltDeg 台面倾角（度），钳到 [0, 45]（判据①）。
 * @property railHeightMm 扶手高（毫米），钳到 [600, 1200]（判据②）。
 */
data class PulpitSpec(
    val topTiltDeg: Float,
    val railHeightMm: Float,
)

/**
 * 讲经台状态快照（不可变，外部只读）。
 *
 * @property spec 当前讲经台规格；未设倾角时倾角恒下限 0、扶手高恒下限 600（判据⑥ Empty 口径）。
 * @property recitalComfort 诵读舒适度，按判据③折算并钳到 [0, 1]。
 * @property wristPressed 扶手高 < 750mm 判为压腕（判据④）。
 */
data class PulpitState(
    val spec: PulpitSpec,
    val recitalComfort: Float,
    val wristPressed: Boolean,
)

/** 事件封闭集合：讲经台发动作，倾角 / 扶手规则收口在 [ReadingpulpitHost]。 */
sealed interface ReadingpulpitEvent {

    /** 设台面倾角（度）；越界钳到 [0, 45]，连续同角同扶幂等（判据①⑤）。 */
    data class SetTilt(val a: Float) : ReadingpulpitEvent

    /** 设扶手高（毫米）；越界钳到 [600, 1200]，连续同扶同角幂等（判据②⑤）。 */
    data class SetRail(val h: Float) : ReadingpulpitEvent

    /** 复位到未设倾角态；累计统计不清零。 */
    data object Reset : ReadingpulpitEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 压腕 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingpulpitMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 倾角或扶手高越界被钳回区间。 */
    CLAMPED,

    /** 扶手高 < 750mm，判为压腕。 */
    WRIST_PRESSED,

    /** 连续同角同扶，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / wristPressed）/ Empty（未设倾角）/ Failed。 */
enum class ReadingpulpitStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
