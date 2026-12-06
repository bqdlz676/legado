package io.legado.app.core.host.inkpounce

/**
 * 墨扑粉纯数据模型（为什么这样做：把松烟粉量与筛目数折算成匀细覆盖度与是否结块的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 扑粉规格（不可变，外部只读）。
 *
 * @property sootPowderG 松烟粉量（克），钳到 [0, 40]（判据①）。
 * @property meshCount 筛目数，钳到 [40, 400]（判据②）。
 */
data class PounceSpec(
    val sootPowderG: Float,
    val meshCount: Int,
)

/**
 * 扑粉状态快照（不可变，外部只读）。
 *
 * @property spec 当前扑粉规格；未设粉量时粉量恒 0、目数 0（判据⑥ Empty 口径）。
 * @property evenness 匀细覆盖度归一值，钳到 [0, 1]（判据③）。
 * @property clumped 目数严格低于 80 时判为结块（判据④）。
 */
data class PounceState(
    val spec: PounceSpec,
    val evenness: Float,
    val clumped: Boolean,
)

/** 事件封闭集合：墨扑粉发动作，扑粉规则收口在 [InkpounceHost]。 */
sealed interface InkpounceEvent {

    /** 设松烟粉量；越界钳到 [0, 40]，连续同粉量同目数幂等（判据①⑤）。 */
    data class SetPowder(val g: Float) : InkpounceEvent

    /** 设筛目数；越界钳到 [40, 400]，连续同目数同粉量幂等（判据②⑤）。 */
    data class SetMesh(val m: Int) : InkpounceEvent

    /** 复位到未设粉量态；累计统计不清零。 */
    data object Reset : InkpounceEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 结块 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkpounceMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粉量或目数越界被钳回。 */
    CLAMPED,

    /** 目数低于结块闸门，扑粉判结块。 */
    CLUMPED,

    /** 连续同粉量同目数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / clumped）/ Empty（未设粉量）/ Failed。 */
enum class InkpounceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
