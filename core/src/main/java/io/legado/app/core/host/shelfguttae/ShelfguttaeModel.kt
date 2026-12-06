package io.legado.app.core.host.shelfguttae

/**
 * 檐底滴水纯数据模型（为什么这样做：把水滴数与垂距折算成檐口落水秩序与是否溅散的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 滴水规格（不可变，外部只读）。
 *
 * @property dropCount 水滴数，钳到 [1, 36]（判据①）。
 * @property dropDepthMm 垂距（毫米），钳到 [1, 25]（判据②）。
 */
data class GuttaeSpec(
    val dropCount: Int,
    val dropDepthMm: Float,
)

/**
 * 滴水状态快照（不可变，外部只读）。
 *
 * @property spec 当前滴水规格；未设水滴数时水滴数恒 1、垂距恒 1mm（判据⑥ Empty 口径）。
 * @property order 落水秩序归一值，钳到 [0, 1]（判据③）。
 * @property splashing 垂距严格小于 3mm 时判为溅散（判据④）。
 */
data class GuttaeState(
    val spec: GuttaeSpec,
    val order: Float,
    val splashing: Boolean,
)

/** 事件封闭集合：檐口侧发动作，落水规则收口在 [ShelfguttaeHost]。 */
sealed interface ShelfguttaeEvent {

    /** 设水滴数；越界钳到 [1, 36]，连续同数同距幂等（判据①⑤）。 */
    data class SetCount(val n: Int) : ShelfguttaeEvent

    /** 设垂距（毫米）；越界钳到 [1, 25]，连续同距同数幂等（判据②⑤）。 */
    data class SetDepth(val v: Float) : ShelfguttaeEvent

    /** 复位到未设水滴数态；累计统计不清零。 */
    data object Reset : ShelfguttaeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 溅散 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfguttaeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 水滴数或垂距越界被钳回。 */
    CLAMPED,

    /** 垂距落溅散闸门以内，檐口判溅散。 */
    SPLASHING,

    /** 连续同数同距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / splashing）/ Empty（未设水滴数）/ Failed。 */
enum class ShelfguttaeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
