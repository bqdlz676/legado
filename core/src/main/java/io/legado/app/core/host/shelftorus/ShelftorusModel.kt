package io.legado.app.core.host.shelftorus

/**
 * 圆凸线脚（torus）纯数据模型（为什么这样做：把断面直径与分段数折算成体量节奏与是否
 * 错缝的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 线脚规格（不可变，外部只读）。
 *
 * @property diameterMm 断面直径（mm），钳到 [4, 80]（判据①）。
 * @property segmentCount 分段数，钳到 [3, 64]（判据②）。
 */
data class TorusSpec(
    val diameterMm: Float,
    val segmentCount: Int,
)

/**
 * 线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前线脚规格；未设直径时直径恒 0、分段 0（判据⑥ Empty 口径）。
 * @property rhythm 体量节奏归一值，钳到 [0, 1]（判据③）。
 * @property misaligned 分段数严格大于 40 时判为错缝（判据④）。
 */
data class TorusState(
    val spec: TorusSpec,
    val rhythm: Float,
    val misaligned: Boolean,
)

/** 事件封闭集合：圆凸线脚发动作，节奏规则收口在 [ShelftorusHost]。 */
sealed interface ShelftorusEvent {

    /** 设断面直径；越界钳到 [4, 80]，连续同直径同分段幂等（判据①⑤）。 */
    data class SetDiameter(val v: Float) : ShelftorusEvent

    /** 设分段数；越界钳到 [3, 64]，连续同分段同直径幂等（判据②⑤）。 */
    data class SetSegments(val n: Int) : ShelftorusEvent

    /** 复位到未设直径态；累计统计不清零。 */
    data object Reset : ShelftorusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 错缝 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelftorusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 直径或分段数越界被钳回。 */
    CLAMPED,

    /** 分段数超限，线脚判错缝。 */
    MISALIGNED,

    /** 连续同直径同分段，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / misaligned）/ Empty（未设直径）/ Failed。 */
enum class ShelftorusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
