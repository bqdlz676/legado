package io.legado.app.core.host.inkgranule

/**
 * 墨粒纯数据模型（为什么这样做：把研磨时长与胶重比折算成颗粒细腻度与是否需再研的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨粒规格（不可变，外部只读）。
 *
 * @property grindMin 研磨时长（分钟），钳到 [0, 60]，越界计 clamped（判据①）。
 * @property glueRatio 胶重比，钳到 [0, 0.5]，越界计 clamped（判据②）。
 */
data class GranuleSpec(
    val grindMin: Float,
    val glueRatio: Float,
)

/**
 * 墨粒状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨粒规格；未设时长时时长 0、胶重比 0（判据⑥ Empty 口径）。
 * @property fineness 细腻度 = min(1, 时长/45 × 0.7 + 胶重比 × 0.6)，钳到 [0, 1]（判据③）。
 * @property grindMore 细腻度 < 0.5 判为需再研（判据④）。
 */
data class GranuleState(
    val spec: GranuleSpec,
    val fineness: Float,
    val grindMore: Boolean,
)

/** 事件封闭集合：制墨侧发动作，细腻度与再研规则收口在 [InkgranuleHost]。 */
sealed interface InkgranuleEvent {

    /** 上报研磨时长（分钟）；越界钳到 [0, 60]，连续同时长同胶比幂等（判据①⑤）。 */
    data class SetGrind(val min: Float) : InkgranuleEvent

    /** 上报胶重比；越界钳到 [0, 0.5]，连续同胶比同时长幂等（判据②⑤）。 */
    data class SetGlue(val r: Float) : InkgranuleEvent

    /** 复位到未设时长态；累计统计不清零。 */
    data object Reset : InkgranuleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需再研 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkgranuleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 研磨时长或胶重比越界被钳回。 */
    CLAMPED,

    /** 细腻度不足，需再研置位。 */
    GRIND_MORE,

    /** 连续同时长同胶比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / grindMore）/ Empty（未设时长）/ Failed。 */
enum class InkgranuleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
