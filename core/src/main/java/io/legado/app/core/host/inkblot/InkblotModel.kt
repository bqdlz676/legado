package io.legado.app.core.host.inkblot

/**
 * 墨点纯数据模型（为什么这样做：把点径与墨浓折算成点睛度与是否脏点的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨点规格（不可变，外部只读）。
 *
 * @property dotRadiusMm 点径（毫米），钳到 [0.2, 8]（判据①）。
 * @property inkConcentration 墨浓，钳到 [0, 1]（判据②）。
 */
data class BlotSpec(
    val dotRadiusMm: Float,
    val inkConcentration: Float,
)

/**
 * 墨点状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨点规格；未设点径时点径恒下限 0.2、墨浓恒 0（判据⑥ Empty 口径）。
 * @property accent 点睛度，按判据③折算并钳到 [0, 1]。
 * @property dirty 点径 > 5 且墨浓 > 0.8 判为脏点（判据④）。
 */
data class BlotState(
    val spec: BlotSpec,
    val accent: Float,
    val dirty: Boolean,
)

/** 事件封闭集合：墨点发动作，点径 / 墨浓规则收口在 [InkblotHost]。 */
sealed interface InkblotEvent {

    /** 设点径（毫米）；越界钳到 [0.2, 8]，连续同径同浓幂等（判据①⑤）。 */
    data class SetRadius(val r: Float) : InkblotEvent

    /** 设墨浓；越界钳到 [0, 1]，连续同浓同径幂等（判据②⑤）。 */
    data class SetConcentration(val c: Float) : InkblotEvent

    /** 复位到未设点径态；累计统计不清零。 */
    data object Reset : InkblotEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 脏点 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkblotMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 点径或墨浓越界被钳回区间。 */
    CLAMPED,

    /** 点径 > 5 且墨浓 > 0.8，判为脏点。 */
    DIRTY,

    /** 连续同径同浓，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dirty）/ Empty（未设点径）/ Failed。 */
enum class InkblotStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
