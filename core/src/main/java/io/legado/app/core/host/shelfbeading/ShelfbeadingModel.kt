package io.legado.app.core.host.shelfbeading

/**
 * 书架串珠线脚纯数据模型（为什么这样做：把珠径与珠距折算成匀珠节奏与是否断线的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 串珠规格（不可变，外部只读）。
 *
 * @property beadDiameterMm 珠径（mm），钳到 [2, 20]（判据①）。
 * @property beadGapMm 珠距（mm），钳到 [1, 20]（判据②）。
 */
data class BeadingSpec(
    val beadDiameterMm: Float,
    val beadGapMm: Float,
)

/**
 * 串珠状态快照（不可变，外部只读）。
 *
 * @property spec 当前串珠规格；未设珠径时珠径恒 0、珠距 0（判据⑥ Empty 口径）。
 * @property cadence 匀珠节奏归一值，钳到 [0, 1]（判据③）。
 * @property broken 珠距严格大于 15mm 时判断线（判据④）。
 */
data class BeadingState(
    val spec: BeadingSpec,
    val cadence: Float,
    val broken: Boolean,
)

/** 事件封闭集合：书架串珠发动作，串珠规则收口在 [ShelfbeadingHost]。 */
sealed interface ShelfbeadingEvent {

    /** 设珠径；越界钳到 [2, 20]，连续同珠径同珠距幂等（判据①⑤）。 */
    data class SetDiameter(val d: Float) : ShelfbeadingEvent

    /** 设珠距；越界钳到 [1, 20]，连续同珠距同珠径幂等（判据②⑤）。 */
    data class SetGap(val g: Float) : ShelfbeadingEvent

    /** 复位到未设珠径态；累计统计不清零。 */
    data object Reset : ShelfbeadingEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断线 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfbeadingMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 珠径或珠距越界被钳回。 */
    CLAMPED,

    /** 珠距越过断线闸门，串珠判断线。 */
    BROKEN,

    /** 连续同珠径同珠距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / broken）/ Empty（未设珠径）/ Failed。 */
enum class ShelfbeadingStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
