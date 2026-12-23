package io.legado.app.core.host.shelfankon

/**
 * 托角（ankon）纯数据模型（为什么这样做：把托臂长、承重折算成支撑效率与是否过载的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托角规格（不可变，外部只读）。
 *
 * @property armMm 托臂长（毫米），钳到 [40, 320]（判据①）。
 * @property loadG 承重（克），钳到 [0, 3000]（判据②）。
 */
data class AnkonSpec(
    val armMm: Int,
    val loadG: Int,
)

/**
 * 托角状态快照（不可变，外部只读）。
 *
 * @property spec 当前托角规格；未设臂长时臂长取下限哨兵、承重取 0，不做 null 兜底。
 * @property support 支撑效率归一值，按判据③折算并钳到 [0, 1]。
 * @property overloaded 承重严格大于 2400 克时判为过载（判据④）。
 */
data class AnkonState(
    val spec: AnkonSpec,
    val support: Float,
    val overloaded: Boolean,
)

/** 事件封闭集合：托角侧发动作，臂长 / 承重钳制与支撑效率规则收口在 [ShelfankonHost]。 */
sealed interface AnkonEvent {

    /** 设托臂长（毫米）；越界钳到 [40, 320]，连续同臂长同承重幂等（判据①⑤）。 */
    data class SetArm(val mm: Int) : AnkonEvent

    /** 设承重（克）；越界钳到 [0, 3000]，连续同承重同臂长幂等（判据②⑤）。 */
    data class SetLoad(val g: Int) : AnkonEvent

    /** 复位到未设臂长态；累计统计不清零。 */
    data object Reset : AnkonEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过载 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class AnkonMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 臂长 / 承重越界被钳回区间。 */
    CLAMPED,

    /** 承重 > 2400 克，判为过载。 */
    OVERLOADED,

    /** 连续同臂长同承重，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或过载；
 * [Empty] 未设臂长；[Failed] 输入非法。
 */
enum class AnkonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
