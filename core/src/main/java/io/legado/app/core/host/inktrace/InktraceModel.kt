package io.legado.app.core.host.inktrace

/**
 * 墨痕纯数据模型（为什么这样做：把痕线长度与墨淡折算成余韵与是否断续的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨痕规格（不可变，外部只读）。
 *
 * @property traceLengthMm 痕线长度（mm），钳到 [5, 200]（判据①）。
 * @property inkPale 墨淡程度，钳到 [0, 1]，0 为浓墨、1 为极淡（判据②）。
 */
data class TraceSpec(
    val traceLengthMm: Float,
    val inkPale: Float,
)

/**
 * 墨痕状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨痕规格；未设痕长时痕长恒 0、墨淡 0（判据⑥ Empty 口径）。
 * @property afterglow 余韵，按判据③折算并钳到 [0, 1]。
 * @property broken 余韵 < 0.2 判为断续（判据④）。
 */
data class TraceState(
    val spec: TraceSpec,
    val afterglow: Float,
    val broken: Boolean,
)

/** 事件封闭集合：墨痕发动作，痕长 / 墨淡规则收口在 [InktraceHost]。 */
sealed interface InktraceEvent {

    /** 设痕线长度；越界钳到 [5, 200]，连续同痕长同墨淡幂等（判据①⑤）。 */
    data class SetLength(val l: Float) : InktraceEvent

    /** 设墨淡；越界钳到 [0, 1]，连续同墨淡同痕长幂等（判据②⑤）。 */
    data class SetPale(val p: Float) : InktraceEvent

    /** 复位到未设痕长态；累计统计不清零。 */
    data object Reset : InktraceEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断续 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InktraceMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 痕长或墨淡越界被钳回。 */
    CLAMPED,

    /** 余韵低于阈值，判为断续。 */
    BROKEN,

    /** 连续同痕长同墨淡，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / broken）/ Empty（未设痕长）/ Failed。 */
enum class InktraceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
