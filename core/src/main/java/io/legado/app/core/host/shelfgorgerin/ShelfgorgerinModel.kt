package io.legado.app.core.host.shelfgorgerin

/**
 * 柱颈带（gorgerin）纯数据模型（为什么这样做：把带高与收颈比归一后的柱头承托稳度、
 * 压颈判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 柱颈带规格（不可变，外部只读）。
 *
 * @property bandHeightMm 带高（毫米），钳到 [1, 60]（判据①）。
 * @property neckRatio 收颈比，钳到 [0, 1]（判据②）。
 */
data class GorgerinSpec(
    val bandHeightMm: Float,
    val neckRatio: Float,
)

/**
 * 柱颈带状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设带高时带高取下限、收颈比取下限（判据⑥ Empty）。
 * @property support 柱头承托稳度归一值，钳到 [0, 1]（判据③）。
 * @property pinched 是否压颈；收颈比 > 0.85 为 true（判据④）。
 */
data class GorgerinState(
    val spec: GorgerinSpec,
    val support: Float,
    val pinched: Boolean,
)

/** 事件封闭集合：排版侧发动作，柱颈带规则收口在 [ShelfgorgerinHost]。 */
sealed interface ShelfgorgerinEvent {

    /** 设带高；越界钳到 [1, 60]，同带高同收颈比幂等（判据①⑤）。 */
    data class SetHeight(val v: Float) : ShelfgorgerinEvent

    /** 设收颈比；越界钳到 [0, 1]，同带高同收颈比幂等（判据②⑤）。 */
    data class SetNeck(val v: Float) : ShelfgorgerinEvent

    /** 复位到无带高态；累计统计不清零。 */
    data object Reset : ShelfgorgerinEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 压颈 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ShelfgorgerinMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 带高或收颈比越界被钳回。 */
    CLAMPED,

    /** 收颈比高于压颈闸门。 */
    PINCHED,

    /** 连续同带高同收颈比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pinched）/ Empty（未设带高）/ Failed。 */
enum class ShelfgorgerinStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
